package sectoratlas;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.impl.campaign.GateEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Items;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.InteractionDialogImageVisual;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SectorEntityToken.VisibilityLevel;
import com.fs.starfarer.api.campaign.ai.ModularFleetAIAPI;
import com.fs.starfarer.api.campaign.ai.TacticalModulePlugin;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Abilities;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.misc.DistressCallIntel;
import com.fs.starfarer.api.impl.campaign.rulecmd.missions.BarCMD;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

/** Writes where the player is to saves/common/sector_atlas_live.data about once a second. Reads only. */
public class LinkScript implements EveryFrameScript {
    public static final String VERSION = "1.39"; // keep in step with mod_info.json
    public static final String FILE = "sector_atlas_live";
    private static final Logger LOG = Global.getLogger(LinkScript.class);
    private long last = 0;
    private int fails = 0;
    private boolean inBar = false;
    private boolean hasBar = false;
    private String dockedAt = "";
    private final Arms arms = new Arms();
    private final Bag bag = new Bag();
    private final Trade trade = new Trade();
    private final Held held = new Held();
    private boolean fleetOpen = false;
    private boolean holding = false; // a ship is on your mouse
    private long fleetAt = 0;
    private String fleetSum = "";
    private final Navigator navigator = new Navigator();
    private final Supplies supplies = new Supplies();
    private Screens screens = null;
    private boolean mapOpen = false;
    private boolean quick = false;
    private static boolean storm = false; // rocks move fast, so say where they are more often
    private boolean shopOpen = false;
    private long second = 0;
    private String lastBody = "";
    private long lastWrite = 0;
    private int frames = 0;
    private int fps = 0;
    private int worstFps = 999;
    private double cost = 0;
    private double worstCost = 0;

    @Override
    public boolean isDone() {
        return fails >= 5;
    }

    @Override
    public boolean runWhilePaused() {
        return true;
    }

    @Override
    public void advance(float amount) {
        long now = System.currentTimeMillis();
        frames++;
        ping(now);
        try {
            trade.step(); // a couple of thousandths of a second per frame at most
        } catch (Throwable t) {
            trade.stop();
            LOG.warn("Sector Atlas Link could not read trade prices, and has stopped trying", t);
        }
        // four times a second while the map or the fleet screen is open, ten while you trade, so the Navigator keeps up with the mouse
        if (now - last < (shopOpen ? 100 : quick ? 250 : 1000)) return;
        if (now - second >= 1000) {
            fps = second == 0 ? 0 : (int) Math.round(frames * 1000.0 / (now - second));
            if (fps > 0) worstFps = Math.min(worstFps, fps);
            frames = 0;
            second = now;
        }
        last = now;
        try {
            long t0 = System.nanoTime();
            String open = screen();
            boolean shop = open.contains("cargo\"");
            try {
                trade.watch(shop);
            } catch (RuntimeException e) {
                trade.watch(false); // a shop this mod does not understand: no item on the mouse then
            }
            quick = mapOpen || fleetOpen || storm || talking();
            shopOpen = shop;
            String s = describe(dock() + trade.json(dockedAt) + open + arms.json(shop, bare && talking()) + bag.json(shop) + stores() + crew() + Wreck.json() + gates() + calls() + (Kills.won > 0 ? ",\"won\":" + Kills.won : "") + (burst > 0 ? ",\"burst\":" + burst + track : ""));
            // nothing moved (paused, reading a screen): a sign of life every few seconds is enough
            if (s != null && (!s.equals(lastBody) || now - lastWrite > 3000)) {
                Global.getSettings().writeTextFileToCommon(FILE, "{\"v\":4,\"hv\":\"" + VERSION + "\",\"t\":" + now + ",\"fps\":[" + fps + "," + worstFps + "],\"ms\":[" + Math.round(cost * 100) / 100.0 + "," + Math.round(worstCost * 100) / 100.0 + "]" + s);
                lastBody = s;
                lastWrite = now;
                fails = 0;
            }
            cost = (System.nanoTime() - t0) / 1e6;
            worstCost = Math.max(worstCost, cost);
        } catch (Throwable t) {
            fails++;
            LOG.warn("Sector Atlas Link could not write the position (" + fails + " of 5)", t);
        }
    }

    /** Any of the game's dialogs is up: a port, a derelict, the end of a battle, loot. */
    private static boolean talking() {
        return Global.getSector() != null && Global.getSector().getCampaignUI() != null && Global.getSector().getCampaignUI().getCurrentInteractionDialog() != null;
    }

    /** Distress calls you have received and not looked into yet. The game names the system in its own message. */
    private static String calls() {
        try {
            SectorAPI sector = Global.getSector();
            if (sector == null || sector.getIntelManager() == null) return "";
            StringBuilder b = new StringBuilder();
            for (IntelInfoPlugin i : sector.getIntelManager().getIntel(DistressCallIntel.class)) {
                if (i == null || i.isEnding() || i.isEnded()) continue;
                SectorEntityToken t = i.getMapLocation(null);
                if (t == null || t.getContainingLocation() == null || t.getLocationInHyperspace() == null) continue;
                b.append(b.length() == 0 ? ",\"sos\":[" : ",").append("{\"n\":").append(q(t.getContainingLocation().getName()));
                xy(b, "h", t.getLocationInHyperspace());
                if (i.getPlayerVisibleTimestamp() != null) b.append(",\"d\":").append(Math.round(sector.getClock().getElapsedDaysSince(i.getPlayerVisibleTimestamp())));
                b.append('}');
            }
            return b.length() == 0 ? "" : b.append(']').toString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private boolean bare = true; // none of the big screens is up
    private boolean pinging = false;
    private String track = ""; // the enemy fleets your Intel was following at that moment
    private long burst = 0; // when you last fired an Active Sensor Burst, on your computer's clock

    /** Notices the game's own Active Sensor Burst. It is over in a moment, so this looks every frame. */
    private void ping(long now) {
        try {
            CampaignFleetAPI me = Global.getSector() == null ? null : Global.getSector().getPlayerFleet();
            AbilityPlugin a = me == null ? null : me.getAbility(Abilities.SENSOR_BURST);
            boolean on = a != null && a.isActiveOrInProgress();
            if (on && !pinging) {
                burst = now;
                track = "";
                try {
                    track = Track.json(now);
                } catch (Throwable t) {
                    LOG.warn("Sector Atlas Link could not look up the fleets in your Intel", t);
                }
                last = 0; // tell the app right away
            }
            pinging = on;
        } catch (RuntimeException e) {
            pinging = false;
        }
    }

    /** The big screen in front of the player, if it is the cargo or the map. */
    private String screen() {
        mapOpen = fleetOpen = holding = false;
        try {
            if (screens == null) screens = new Screens();
            CoreUITabId tab = screens.tab(Global.getSector());
            bare = tab == null; // the refit screen has a hand of its own, and what lies in it is not your cargo
            if (tab == CoreUITabId.CARGO) return ",\"tab\":\"cargo\"";
            if (tab == CoreUITabId.REFIT || tab == CoreUITabId.FLEET) {
                fleetOpen = true;
                long now = System.currentTimeMillis();
                FleetMemberAPI ship = tab == CoreUITabId.FLEET ? held.look(Global.getSector()) : null;
                holding = ship != null;
                try {
                    if (now - fleetAt >= 1000 && (!holding || fleetSum.isEmpty())) { // the summary once a second, the ship on your mouse right away
                        fleetAt = now;
                        fleetSum = Fleet.json(Global.getSector().getPlayerFleet());
                    }
                } catch (RuntimeException e) {
                    LOG.warn("Sector Atlas Link could not sum up the fleet", e);
                }
                String f = fleetSum + held.json(Global.getSector(), ship);
                return ",\"tab\":\"refit\"" + f;
            }
            if (tab != CoreUITabId.MAP) return "";
            mapOpen = true;
            return ",\"tab\":\"map\"" + screens.map(Global.getSector());
        } catch (Throwable t) {
            return "";
        }
    }

    private String stores() {
        try {
            SectorAPI sector = Global.getSector();
            CampaignFleetAPI fleet = sector == null ? null : sector.getPlayerFleet();
            return fleet == null ? "" : supplies.json(fleet, sector.getCampaignUI() != null && sector.getCampaignUI().isShowingDialog());
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** Warden Protocol has a line of its own playing, or waiting for its moment. Two voices at once would be one too many. */
    private static String voice() {
        for (Object s : Global.getSector().getTransientScripts()) if (s != null && s.getClass().getName().equals("data.scripts.claudecores.names.Voice")) return ",\"talk\":1";
        return "";
    }

    private String crew() {
        try {
            return navigator.json(holding) + voice();
        } catch (RuntimeException e) {
            return ""; // no navigator then
        }
    }

    /** Where the player is docked or what they are looking at, only from what the open dialog already shows. */
    private String dock() {
        try {
            SectorAPI sector = Global.getSector();
            InteractionDialogAPI d = sector.getCampaignUI() == null ? null : sector.getCampaignUI().getCurrentInteractionDialog();
            SectorEntityToken t = d == null ? null : d.getInteractionTarget();
            if (t == null || t instanceof CampaignFleetAPI) {
                inBar = hasBar = false;
                Bar.forget();
                dockedAt = "";
                return "";
            }
            if (!t.getId().equals(dockedAt)) {
                inBar = hasBar = false;
                dockedAt = t.getId();
            }
            OptionPanelAPI o = d.getOptionPanel();
            if (o != null) {
                if (o.hasOption("marketVisitBar")) {
                    hasBar = true;
                    inBar = false;
                } else if (o.hasOption("marketCommDir")) inBar = false;
                else if (o.hasOption("barLeave") || o.hasOption("barContinue") || sector.hasTransientScript(BarCMD.BarAmbiencePlayer.class)) inBar = true; // someone can stop you at the door, before the usual options
            }
            StringBuilder b = new StringBuilder(",\"dock\":{\"id\":").append(q(t.getId()));
            MarketAPI m = t.getMarket();
            boolean town = m != null && !m.isPlanetConditionMarketOnly() && m.getFaction() != null;
            b.append(",\"name\":").append(q(town ? m.getName() : t.getName()));
            if (town) {
                FactionAPI f = m.getFaction();
                java.awt.Color c = f.getBaseUIColor();
                b.append(",\"size\":").append(m.getSize()).append(",\"fid\":").append(q(f.getId())).append(",\"fac\":").append(q(f.getDisplayName()));
                if (c != null) b.append(",\"col\":[").append(c.getRed()).append(',').append(c.getGreen()).append(',').append(c.getBlue()).append(']');
                if (f.getRelToPlayer() != null) b.append(",\"rel\":").append(Math.round(f.getRelToPlayer().getRel() * 100));
                if (m.isPlayerOwned()) b.append(",\"mine\":1");
                if (hasBar || inBar) b.append(",\"bar\":").append(m.getMemoryWithoutUpdate().contains("$BarCMD_shownEvents") ? 2 : 1);
                if (inBar) b.append(",\"in\":1").append(Bar.json(o, m)).append(Bar.pick(d));
            }
            InteractionDialogImageVisual v = t.getCustomInteractionDialogImageVisual();
            if (v != null) {
                String p = v.getSpriteName();
                if ((p == null || !p.contains("/")) && v.getSpriteId() != null) p = Global.getSettings().getSpriteName(v.getSpriteId().getCategory(), v.getSpriteId().getKey());
                if (p != null) b.append(",\"img\":").append(q(p));
            } else if (t instanceof JumpPointAPI) { // the same picture the game shows at a jump point
                String key = t.getContainingLocation() != null && t.getContainingLocation().isHyperspace() ? "jump_point_hyper" : "jump_point_normal";
                String p = Global.getSettings().getSpriteName("illustrations", key);
                if (p != null) b.append(",\"img\":").append(q(p));
            }
            return b.append('}').toString();
        } catch (RuntimeException e) {
            return ""; // a dialog this mod does not understand is simply not shown
        }
    }

    static String describe(String dock) {
        SectorAPI sector = Global.getSector();
        CampaignFleetAPI fleet = sector == null ? null : sector.getPlayerFleet();
        LocationAPI loc = fleet == null ? null : fleet.getContainingLocation();
        if (loc == null) return null;
        StringBuilder b = new StringBuilder(4096);
        b.append(",\"seed\":").append(q(sector.getSeedString()));
        b.append(",\"char\":").append(q(sector.getPlayerPerson() == null ? "" : sector.getPlayerPerson().getNameString()));
        b.append(",\"pid\":").append(q(sector.getPlayerPerson() == null ? "" : sector.getPlayerPerson().getId()));
        b.append(",\"clock\":").append(sector.getClock().getTimestamp());
        b.append(",\"paused\":").append(sector.isPaused());
        b.append(",\"hyper\":").append(loc.isHyperspace());
        b.append(",\"loc\":").append(q(loc.getName()));
        // the game marks these systems for the warning beacon that stands outside them
        if (loc.hasTag("beacon_low") || loc.hasTag("beacon_medium") || loc.hasTag("beacon_high")) b.append(",\"beacon\":1");
        xy(b, "h", fleet.getLocationInHyperspace());
        xy(b, "p", fleet.getLocation());
        try {
            SectorEntityToken to = sector.getCampaignUI() == null ? null : sector.getCampaignUI().getUltimateCourseTarget();
            if (to != null && to.getLocationInHyperspace() != null) {
                String name = to.getName();
                if (to.getContainingLocation() != null && !to.getContainingLocation().isHyperspace()) name = to.getContainingLocation().getName();
                b.append(",\"to\":{\"name\":").append(q(name));
                xy(b, "h", to.getLocationInHyperspace());
                b.append('}');
            }
        } catch (RuntimeException ignored) {
            // no course laid in
        }
        going(b, sector, fleet, loc);
        if (fleet.getCargo() != null && fleet.getLogistics() != null) {
            b.append(",\"fuel\":[").append(Math.round(fleet.getCargo().getFuel())).append(',').append(Math.round(fleet.getCargo().getMaxFuel()));
            b.append(',').append(Math.round(fleet.getLogistics().getFuelCostPerLightYear() * 100) / 100.0).append(']');
        }
        foes(b, loc, fleet);
        fleets(b, loc, fleet);
        rocks(b, loc);
        b.append(dock);
        b.append(",\"here\":[");
        if (!loc.isHyperspace()) {
            boolean[] first = {true};
            for (SectorEntityToken e : loc.getPlanets()) thing(b, e, "p", first);
            for (SectorEntityToken e : loc.getJumpPoints()) thing(b, e, "j", first);
            // loose rocks and scenery you cannot visit are left out: some systems have hundreds
            for (SectorEntityToken e : loc.getCustomEntities()) {
                if (e != null && (e.getRadius() >= 15 || e.hasTag("has_interaction_dialog") || e.hasTag("salvageable"))) thing(b, e, "c", first);
            }
        }
        return b.append("]}").toString();
    }

    /** What the fleet is flying to right here: what you clicked on, or the next step of the course you laid in. */
    private static void going(StringBuilder b, SectorAPI sector, CampaignFleetAPI fleet, LocationAPI loc) {
        try {
            SectorEntityToken g = fleet.getInteractionTarget();
            if (!here(g, loc)) {
                SectorEntityToken end = sector.getCampaignUI() == null ? null : sector.getCampaignUI().getUltimateCourseTarget();
                g = end == null ? null : here(end, loc) ? end : sector.getCampaignUI().getNextStepForCourse(end);
            }
            if (!here(g, loc)) return;
            b.append(",\"go\":{\"id\":").append(q(g.getId())).append(",\"n\":").append(q(g.getName()));
            xy(b, "p", g.getLocation());
            b.append('}');
        } catch (RuntimeException ignored) {
            // not flying anywhere in particular
        }
    }

    private static boolean here(SectorEntityToken e, LocationAPI loc) {
        return e != null && !e.isExpired() && e.getContainingLocation() == loc && e.getLocation() != null;
    }

    /** Only fleets the player's own sensors have already identified, with only what the game itself shows. */
    private static void foes(StringBuilder b, LocationAPI loc, CampaignFleetAPI me) {
        b.append(",\"foes\":[");
        float mine = Math.max(1f, me.getEffectiveStrength());
        int n = 0;
        for (CampaignFleetAPI f : loc.getFleets()) {
            if (f == null || f == me || f.isExpired() || f.isHidden() || f.getLocation() == null) continue;
            if (f.getVisibilityLevelToPlayerFleet() != VisibilityLevel.COMPOSITION_AND_FACTION_DETAILS || !f.isHostileTo(me)) continue;
            if (n++ >= 40) break;
            if (n > 1) b.append(',');
            boolean chase = false;
            if (f.getAI() instanceof ModularFleetAIAPI) {
                TacticalModulePlugin t = ((ModularFleetAIAPI) f.getAI()).getTacticalModule();
                chase = t != null && t.getTarget() == me;
            }
            b.append("{\"id\":").append(q(f.getId())).append(",\"n\":").append(q(f.getNameWithFactionKeepCase()));
            b.append(",\"r\":").append(Math.round(f.getEffectiveStrength() / mine * 100) / 100.0);
            if (chase) b.append(",\"c\":1");
            // sent after you by someone, and it keeps coming even when you cannot see it
            if (chase && f.getMemoryWithoutUpdate() != null && f.getMemoryWithoutUpdate().getBoolean(MemFlags.MEMORY_KEY_ALLOW_LONG_PURSUIT)) b.append(",\"h\":1");
            if (f.isStationMode()) b.append(",\"s\":1");
            b.append(",\"x\":").append(Math.round(f.getLocation().x)).append(",\"y\":").append(Math.round(f.getLocation().y)).append('}');
        }
        b.append(']');
    }

    /** How far the player is with gates: 0 nothing, 1 can scan, 2 carries the Janus Device but has not used it, 3 can travel. */
    private static String gates() {
        MemoryAPI m = Global.getSector().getMemoryWithoutUpdate();
        CampaignFleetAPI f = Global.getSector().getPlayerFleet();
        if (m == null || f == null || f.getCargo() == null) return "";
        // the game also counts carrying the device as being able to travel, so look in the cargo first
        boolean held = f.getCargo().getQuantity(CargoAPI.CargoItemType.SPECIAL, new SpecialItemData(Items.JANUS, null)) > 0;
        return ",\"gs\":" + (held ? 2 : m.getBoolean(GateEntityPlugin.PLAYER_CAN_USE_GATES) ? 3 : m.getBoolean(GateEntityPlugin.CAN_SCAN_GATES) ? 1 : 0);
    }

    /** A meteor storm crossing this system: where its rocks are right now, x, y and size. */
    private static void rocks(StringBuilder b, LocationAPI loc) {
        storm = false;
        if (loc == null || loc.isHyperspace()) return;
        int n = 0;
        StringBuilder ids = new StringBuilder();
        for (SectorEntityToken e : loc.getEntitiesWithTag("IndEvo_MeteorSwarm")) {
            if (e == null || e.isExpired() || e.hasTag(Tags.FADING_OUT_AND_EXPIRING) || e.getLocation() == null) continue;
            if (n == 150) break;
            b.append(n++ == 0 ? ",\"mt\":[" : ",").append(Math.round(e.getLocation().x)).append(',').append(Math.round(e.getLocation().y)).append(',').append(Math.round(e.getRadius()));
            ids.append(n == 1 ? "" : ",").append(String.valueOf(e.getId()).hashCode()); // a name for each rock, so the app can follow it
        }
        storm = n > 0;
        if (n > 0) b.append("],\"mi\":[").append(ids).append(']');
    }

    /** Everyone else your sensors have picked up. A contact stays nameless until the game itself tells you whose fleet it is. */
    private static void fleets(StringBuilder b, LocationAPI loc, CampaignFleetAPI me) {
        b.append(",\"fl\":[");
        float mine = Math.max(1f, me.getEffectiveStrength());
        int n = 0;
        for (CampaignFleetAPI f : loc.getFleets()) {
            if (f == null || f == me || f.isExpired() || f.isHidden() || f.getLocation() == null || f.isStationMode()) continue;
            VisibilityLevel v = f.getVisibilityLevelToPlayerFleet();
            if (v == null || v == VisibilityLevel.NONE) continue;
            boolean known = v == VisibilityLevel.COMPOSITION_AND_FACTION_DETAILS;
            if (known && f.isHostileTo(me)) continue; // already in the list above
            if (n++ >= 40) break;
            if (n > 1) b.append(',');
            b.append("{\"id\":").append(q(f.getId()));
            if (f.getMemoryWithoutUpdate() != null && f.getMemoryWithoutUpdate().contains("$distress")) b.append(",\"sos\":1");
            if (known) {
                b.append(",\"n\":").append(q(f.getNameWithFactionKeepCase())).append(",\"r\":").append(Math.round(f.getEffectiveStrength() / mine * 100) / 100.0);
                java.awt.Color c = f.getFaction() == null ? null : f.getFaction().getBaseUIColor();
                if (c != null) b.append(",\"col\":[").append(c.getRed()).append(',').append(c.getGreen()).append(',').append(c.getBlue()).append(']');
            }
            b.append(",\"x\":").append(Math.round(f.getLocation().x)).append(",\"y\":").append(Math.round(f.getLocation().y)).append('}');
        }
        b.append(']');
    }

    private static void thing(StringBuilder b, SectorEntityToken e, String kind, boolean[] first) {
        if (e == null || e.isExpired() || e.hasTag(Tags.FADING_OUT_AND_EXPIRING) || e.getLocation() == null) return;
        if (!first[0]) b.append(',');
        first[0] = false;
        if ("p".equals(kind) && e.isStar()) kind = "s";
        b.append("{\"id\":").append(q(e.getId())).append(",\"k\":\"").append(kind).append('"');
        MarketAPI port = e.getMarket();
        boolean town = "c".equals(kind) && port != null && !port.isPlanetConditionMarketOnly() && !port.isHidden() && port.getFaction() != null;
        boolean unseen = Boolean.TRUE.equals(e.isDiscoverable()); // not found yet, so not named
        if (unseen) town = false;
        if (!"c".equals(kind) || e.hasTag("gate") && !unseen || town) b.append(",\"n\":").append(q(e.getName()));
        if (e.hasTag("gate") && !unseen) b.append(",\"gt\":1");
        if (town) b.append(",\"mk\":1");
        if (unseen) b.append(",\"u\":1");
        // salvage, named for the app to show once you have scanned for it
        // so are the things you can take over that are not the usual relays, such as watchtowers from a mod
        boolean post = e.hasTag(Tags.OBJECTIVE) && !e.hasTag(Tags.COMM_RELAY) && !e.hasTag(Tags.NAV_BUOY) && !e.hasTag(Tags.SENSOR_ARRAY) && !e.hasTag(Tags.STABLE_LOCATION);
        if ("c".equals(kind) && !town && (post || e.hasTag("salvageable"))) {
            String w = e.getName();
            if ((w == null || w.isEmpty()) && e.getCustomEntitySpec() != null) w = e.getCustomEntitySpec().getDefaultName();
            if (w != null && !w.isEmpty()) b.append(",\"w\":").append(q(w));
            // the game never marks a derelict ship as undiscovered, so the app goes by what your sensors have made out
            if (e instanceof CustomCampaignEntityAPI && ((CustomCampaignEntityAPI) e).getCustomPlugin() instanceof DerelictShipEntityPlugin) b.append(",\"q\":1").append(Wreck.name(e));
        }
        // 1: a nameless contact on the radar, 2 and up: the game shows you what it is
        if ("c".equals(kind) && !town && (unseen || post || e.hasTag("salvageable"))) {
            SectorEntityToken.VisibilityLevel v = e.getVisibilityLevelToPlayerFleet();
            if (v != null && v != SectorEntityToken.VisibilityLevel.NONE) b.append(",\"v\":").append(v == SectorEntityToken.VisibilityLevel.SENSOR_CONTACT ? 1 : 2);
        }
        b.append(",\"r\":").append(Math.round(e.getRadius()));
        b.append(",\"x\":").append(Math.round(e.getLocation().x)).append(",\"y\":").append(Math.round(e.getLocation().y));
        if ("p".equals(kind) && e.getMarket() != null && e.getMarket().getSurveyLevel() == MarketAPI.SurveyLevel.FULL) b.append(",\"sv\":1");
        MemoryAPI m = e.getMemoryWithoutUpdate();
        if (m != null) {
            if (m.contains("$gateScanned")) b.append(",\"g\":1");
            // the notes the game and its missions keep on a place, by name only. One that is gone means that part is done
            if ("p".equals(kind) || "c".equals(kind) && !town) {
                b.append(",\"ky\":[");
                int n = 0;
                for (String k : m.getKeys()) {
                    if (k == null || k.length() > 60 || !("p".equals(kind) || k.startsWith("$missionImportant"))) continue;
                    if (n == 30) break;
                    b.append(n++ == 0 ? "" : ",").append(q(k));
                }
                b.append(']');
                if ("p".equals(kind) && port != null && port.getMemoryWithoutUpdate() != null && port.getMemoryWithoutUpdate().contains("$ruinsExplored")) b.append(",\"rx\":1");
            }
            if (m.contains("$defenderFleetDefeated")) b.append(",\"d\":1");
        }
        b.append('}');
    }

    private static void xy(StringBuilder b, String key, Vector2f v) {
        if (v == null) return;
        b.append(",\"").append(key).append("\":[").append(Math.round(v.x)).append(',').append(Math.round(v.y)).append(']');
    }

    static String q(String s) {
        if (s == null) return "\"\"";
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32 || c > 126) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }
}

package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SectorEntityToken.VisibilityLevel;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial.PerShipData;
import com.fs.starfarer.api.util.Misc;

import java.util.List;

/** The derelict ship you clicked on or flew up to: which ship it is, and how it would fit your fleet. */
class Wreck {
    private static String id = "";
    private static FleetMemberAPI ship = null;
    private static boolean told = false;

    static PerShipData data(SectorEntityToken e) {
        if (!(e instanceof CustomCampaignEntityAPI) || !(((CustomCampaignEntityAPI) e).getCustomPlugin() instanceof DerelictShipEntityPlugin)) return null;
        DerelictShipEntityPlugin p = (DerelictShipEntityPlugin) ((CustomCampaignEntityAPI) e).getCustomPlugin();
        return p.getData() == null ? null : p.getData().ship;
    }

    /** Which ship a wreck is, for lists. */
    static String name(SectorEntityToken e) {
        PerShipData d = data(e);
        ShipVariantAPI v = d == null ? null : variant(d);
        ShipHullSpecAPI h = v == null ? null : v.getHullSpec();
        return h == null || h.getHullName() == null ? "" : ",\"hn\":" + LinkScript.q(h.getHullName()) + ",\"hd\":" + LinkScript.q(h.getDesignation());
    }

    static String json() {
        try {
            SectorAPI sector = Global.getSector();
            CampaignFleetAPI me = sector == null ? null : sector.getPlayerFleet();
            if (me == null || sector.getCampaignUI() == null) return "";
            InteractionDialogAPI dialog = sector.getCampaignUI().getCurrentInteractionDialog();
            Ui.ships(sector);
            if (Ui.pool != null) return list(Ui.pool) + (Ui.pointed == null ? "" : one(Ui.pointed, Ui.pointed.getId(), "", me, true));
            SectorEntityToken t = dialog != null ? dialog.getInteractionTarget() : me.getInteractionTarget();
            PerShipData d = data(t);
            if (d == null || t.getContainingLocation() != me.getContainingLocation()) return forget();
            // clicked from far away, it stays a nameless contact here too
            VisibilityLevel see = t.getVisibilityLevelToPlayerFleet();
            if (dialog == null && (see == null || see == VisibilityLevel.NONE || see == VisibilityLevel.SENSOR_CONTACT)) return forget();
            if (ship == null || !t.getId().equals(id)) {
                ShipVariantAPI v = variant(d);
                if (v == null) return forget();
                ship = Global.getFactory().createFleetMember(FleetMemberType.SHIP, v.clone());
                if (d.shipName != null) ship.setShipName(d.shipName);
                id = t.getId();
            }
            return one(ship, id, d.condition == null ? "" : d.condition.name(), me, dialog != null);
        } catch (RuntimeException e) {
            if (!told) Global.getLogger(Wreck.class).warn("Sector Atlas Link could not describe a derelict ship", e);
            told = true;
            return forget();
        }
    }

    /** A few derelicts only name the loadout they came from. */
    private static ShipVariantAPI variant(PerShipData d) {
        ShipVariantAPI v = d.getVariant();
        return v == null && d.variantId != null ? Global.getSettings().getVariant(d.variantId) : v;
    }

    /** ,"pool":[["id","hull","picture",size,deploy points,"name"],...]: every ship in the recovery window. */
    private static String list(List<FleetMemberAPI> ships) {
        StringBuilder b = new StringBuilder(",\"pool\":[");
        boolean any = false;
        for (FleetMemberAPI m : ships) {
            ShipHullSpecAPI h = m.getHullSpec();
            if (h == null) continue;
            b.append(any ? ",[" : "[").append(LinkScript.q(m.getId())).append(',').append(LinkScript.q(h.getHullName())).append(',').append(LinkScript.q(h.getSpriteName())).append(',')
                    .append(size(h)).append(',').append(Math.round(h.getSuppliesToRecover())).append(',').append(LinkScript.q(m.getShipName())).append(']');
            any = true;
        }
        return b.append(']').toString();
    }

    private static int size(ShipHullSpecAPI h) {
        switch (h.getHullSize()) {
            case FRIGATE: return 1;
            case DESTROYER: return 2;
            case CRUISER: return 3;
            default: return 4;
        }
    }

    private static String one(FleetMemberAPI ship, String id, String state, CampaignFleetAPI me, boolean open) {
            String s = Held.describe(ship, me, false);
            if (s.isEmpty()) return "";
            float power = Misc.getMemberStrength(ship);
            int better = 0;
            int all = 0;
            int same = 0;
            for (FleetMemberAPI m : me.getFleetData().getMembersListCopy()) {
                if (m == null || m.isFighterWing() || m.getHullSpec() == null) continue;
                if (m.getHullSpec().getBaseHullId().equals(ship.getHullSpec().getBaseHullId())) same++;
                if (m.isCivilian()) continue;
                all++;
                if (Misc.getMemberStrength(m) > power) better++;
            }
            StringBuilder b = new StringBuilder(",\"wreck\":{\"id\":").append(LinkScript.q(id)).append(",\"q\":\"").append(state).append(open ? "\",\"open\":1" : "\"");
            b.append(",\"val\":").append(Math.round(ship.getHullSpec().getBaseValue())).append(",\"rank\":[").append(better + 1).append(',').append(all).append("],\"same\":").append(same).append(',');
            return s.replaceFirst(",\"ship\":\\{", java.util.regex.Matcher.quoteReplacement(b.toString()));
    }

    private static String forget() {
        id = "";
        ship = null;
        return "";
    }
}

package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.loading.Description;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.util.Misc;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** The ship on your mouse in the fleet screen, and what it brings to the fleet. Reads only. */
class Held {
    private boolean off = false;
    private boolean told = false;
    private MethodHandle find = null;
    private MethodHandle run = null;
    private final Map<String, Object> known = new HashMap<>();

    private final Set<String> own = new HashSet<>(); // your ships as they were before you picked one up

    /** The ship on your mouse, or null. The game takes it out of the fleet for as long as you hold it. */
    FleetMemberAPI look(SectorAPI sector) {
        FleetMemberAPI m = picked(sector);
        if (m == null && sector.getPlayerFleet() != null && sector.getPlayerFleet().getFleetData() != null) {
            own.clear();
            for (FleetMemberAPI x : sector.getPlayerFleet().getFleetData().getMembersListCopy()) if (x != null) own.add(x.getId());
        }
        return m;
    }

    /** ,"ship":{...} for the ship you hold, or nothing. */
    String json(SectorAPI sector, FleetMemberAPI m) {
        try {
            return m == null ? "" : describe(m, sector.getPlayerFleet(), own.contains(m.getId()));
        } catch (RuntimeException e) {
            if (!told) Global.getLogger(Held.class).warn("Sector Atlas Link could not describe the ship you are holding", e);
            told = true;
            return "";
        }
    }

    private FleetMemberAPI picked(SectorAPI sector) {
        if (off) return null;
        try {
            // the game's own names for these: the screen in front, its list of ships, and what its click handler picked up
            Object d = sector.getCampaignUI().getCurrentInteractionDialog();
            Object core = d != null ? call(d, "getCoreUI") : call(sector.getCampaignUI(), "getCore");
            Object m = call(call(call(call(core, "getCurrentTab"), "getFleetPanel"), "getHandler"), "getPickedUpMember");
            return m instanceof FleetMemberAPI ? (FleetMemberAPI) m : null;
        } catch (Throwable t) {
            off = true;
            Global.getLogger(Held.class).warn("Sector Atlas Link cannot see which ship you are holding", t);
            return null;
        }
    }

    /** Calls a method without arguments by its name. Nothing comes back if this kind of screen has no such method. */
    private Object call(Object on, String name) throws Throwable {
        if (on == null) return null;
        String key = on.getClass().getName() + "." + name;
        Object method = known.get(key);
        if (method == null) {
            if (known.containsKey(key)) return null;
            if (find == null) {
                MethodHandles.Lookup l = MethodHandles.lookup();
                Class<?> c = Class.forName("java.lang.reflect.Method", false, Class.class.getClassLoader());
                run = l.findVirtual(c, "invoke", MethodType.methodType(Object.class, Object.class, Object[].class)).asFixedArity();
                find = l.findVirtual(Class.class, "getMethod", MethodType.methodType(c, String.class, Class[].class)).asFixedArity();
            }
            try {
                method = find.invoke(on.getClass(), name, new Class<?>[0]);
            } catch (NoSuchMethodException e) {
                method = null;
            }
            known.put(key, method);
            if (method == null) return null;
        }
        return run.invoke(method, on, new Object[0]);
    }

    /** What a ship system does, in the game's own short words. */
    private static String does(String id) {
        try {
            Description d = Global.getSettings().getDescription(id, Description.Type.SHIP_SYSTEM);
            if (d == null) return "";
            String t = d.hasText3() ? d.getText3() : d.hasText1() ? d.getText1FirstPara() : "";
            t = t == null ? "" : t.trim();
            int stop = t.indexOf(". ");
            if (stop > 0 && t.length() > 110) t = t.substring(0, stop + 1); // one sentence is enough at a glance
            return t.isEmpty() || t.length() > 260 || t.contains("{{") || t.startsWith("No description") ? "" : ",\"does\":" + LinkScript.q(t);
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** ,"live":[...]: shield, shield arc, flux, turning and fighter bays, first as the hull comes and then with all that is built into it. */
    private static String live(FleetMemberAPI m, ShipHullSpecAPI h) {
        try {
            MutableShipStatsAPI s = m.getStats();
            double e = h.getBaseShieldFluxPerDamageAbsorbed();
            double arc = h.getShieldSpec() == null ? 0 : h.getShieldSpec().getArc();
            double flux = h.getFluxCapacity();
            double turn = h.getEngineSpec() == null ? 0 : h.getEngineSpec().getMaxTurnRate();
            // these take the shield away or bring one, which only shows once the ship is in a battle
            for (String id : m.getVariant().getHullMods()) if (id.equals("shield_shunt") || id.equals("frontshield")) return "";
            return ",\"live\":[" + n(e) + "," + n(arc) + "," + n(flux) + "," + n(turn) + "," + h.getFighterBays() + ","
                    + n(e * s.getShieldDamageTakenMult().getModifiedValue() * s.getShieldAbsorptionMult().getModifiedValue()) + "," + n(s.getShieldArcBonus().computeEffective((float) arc)) + "," + n(s.getFluxCapacity().getModifiedValue()) + "," + n(s.getMaxTurnRate().getModifiedValue()) + "," + s.getNumFighterBays().getModifiedInt() + "]";
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** ,"slots":[["M","BALLISTIC","weapon id"],...]: every mount and what is in it, a fourth entry if it is built in. Then what the ship vents, and the weapons in your hold. */
    private static String guns(FleetMemberAPI m, ShipHullSpecAPI h, CampaignFleetAPI fleet) {
        try {
            StringBuilder b = new StringBuilder(",\"slots\":[");
            boolean any = false;
            for (WeaponSlotAPI s : h.getAllWeaponSlotsCopy()) {
                if (s == null || s.isDecorative() || s.isSystemSlot() || s.isStationModule() || s.getWeaponType() == WeaponAPI.WeaponType.LAUNCH_BAY || s.getSlotSize() == null) continue;
                String id = m.getVariant().getWeaponId(s.getId());
                b.append(any ? "," : "").append("[\"").append(s.getSlotSize().name().charAt(0)).append("\",").append(LinkScript.q(s.getWeaponType().name())).append(',').append(LinkScript.q(id == null ? "" : id)).append(s.isBuiltIn() ? ",1]" : "]");
                any = true;
            }
            b.append("],\"vent\":").append(Math.round(m.getStats().getFluxDissipation().getModifiedValue()));
            if (m.getVariant().getModuleSlots() != null && !m.getVariant().getModuleSlots().isEmpty()) b.append(",\"parts\":1");
            if (m.getVariant().hasHullMod("pointdefenseai")) b.append(",\"pdai\":1");
            b.append(",\"spare\":[");
            any = false;
            if (fleet != null && fleet.getCargo() != null) for (CargoAPI.CargoItemQuantity<String> q : fleet.getCargo().getWeapons()) {
                if (q == null || q.getItem() == null || q.getCount() < 1) continue;
                b.append(any ? "," : "").append(LinkScript.q(q.getItem()));
                any = true;
            }
            return b.append(']').toString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static double n(double v) {
        return Math.round(v * 1000) / 1000.0;
    }

    static String describe(FleetMemberAPI m, CampaignFleetAPI fleet, boolean mine) {
        ShipHullSpecAPI h = m.getHullSpec();
        if (h == null || m.getStats() == null || m.getVariant() == null) return "";
        MutableCharacterStatsAPI me = Global.getSector().getPlayerPerson() == null ? null : Global.getSector().getPlayerPerson().getStats();
        double month = 0;
        double hold = 0;
        double tank = 0;
        boolean there = false;
        if (fleet != null && fleet.getFleetData() != null) for (FleetMemberAPI x : fleet.getFleetData().getMembersListCopy()) {
            if (x == null || x.getStats() == null) continue;
            there |= x == m;
            month += Fleet.month(x);
            hold += x.getCargoCapacity();
            tank += x.getFuelCapacity();
        }
        if (mine && !there) {
            month += Fleet.month(m);
            hold += m.getCargoCapacity();
            tank += m.getFuelCapacity();
        }
        StringBuilder b = new StringBuilder(",\"ship\":{\"n\":").append(LinkScript.q(m.getShipName())).append(",\"h\":").append(LinkScript.q(h.getHullName())).append(",\"i\":").append(LinkScript.q(h.getSpriteName()));
        b.append(",\"z\":").append(Fleet.size(m)).append(",\"d\":").append(LinkScript.q(h.getDesignation())).append(",\"mine\":").append(mine ? 1 : 0);
        b.append(",\"v\":").append(m.isMothballed() || m.isCivilian() ? 0 : Math.round(Misc.getMemberStrength(m)));
        b.append(",\"cr\":").append(m.getRepairTracker() == null ? 0 : Math.round(m.getRepairTracker().getCR() * 100));
        b.append(",\"eat\":[").append(Math.round(Fleet.month(m))).append(',').append(Math.round(month)).append("],\"c\":[").append(Math.round(m.getCargoCapacity())).append(',').append(Math.round(hold)).append("],\"f\":[").append(Math.round(m.getFuelCapacity())).append(',').append(Math.round(tank)).append(']');
        b.append(",\"burn\":").append(Fleet.burn(m)).append(",\"k\":").append(Kills.of(m)).append(",\"dp\":").append(Math.round(m.getDeploymentPointsCost())).append(",\"crew\":[").append(Math.round(m.getMinCrew())).append(',').append(Math.round(m.getMaxCrew())).append(']');
        b.append(",\"op\":[").append(me == null ? 0 : m.getVariant().getUnusedOP(me)).append(',').append(h.getOrdnancePoints(me)).append("],\"dm\":").append(DModManager.getNumDMods(m.getVariant()));
        b.append(live(m, h)).append(guns(m, h, fleet));
        if (m.getCaptain() != null && !m.getCaptain().isDefault()) b.append(",\"who\":").append(LinkScript.q(m.getCaptain().getNameString()));
        String s = h.getShipSystemId();
        if (s != null && !s.isEmpty() && Global.getSettings().getShipSystemSpec(s) != null) b.append(",\"sys\":").append(LinkScript.q(Global.getSettings().getShipSystemSpec(s).getName())).append(does(s));
        return b.append('}').toString();
    }
}

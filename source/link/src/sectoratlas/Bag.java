package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.SpecialItemSpecAPI;
import com.fs.starfarer.api.impl.campaign.econ.impl.ItemEffectsRepo;

import java.util.Map;
import java.util.TreeMap;

/** What is in your hold, while you look at it away from a shop. Reads only. */
class Bag {
    private String out = "";
    private long at = 0;
    private boolean told = false;

    /** ,"bag":{"cap":room in all,"w":{"weapon id":count},"c":{"colony item":count},"cf":{where each fits, see Fits},"b":[ships, weapons, fighters, industries, packages, hullmods]}. Things you already know how to build are not counted. */
    String json(boolean open) {
        if (!open) {
            at = 0;
            return out = "";
        }
        long now = System.currentTimeMillis();
        if (now - at < 700) return out;
        at = now;
        try {
            out = look(Global.getSector());
        } catch (Throwable e) { // whatever goes wrong here must not stop the rest
            if (!told) Global.getLogger(Bag.class).warn("Sector Atlas Link could not list the hold", e);
            told = true;
            out = "";
        }
        return out;
    }

    private static String look(SectorAPI sector) {
        CampaignFleetAPI me = sector.getPlayerFleet();
        if (me == null || me.getCargo() == null || Trade.docked(sector) != null) return "";
        CargoAPI hold = me.getCargo();
        FactionAPI you = sector.getPlayerFaction();
        Map<String, Integer> arms = new TreeMap<>();
        Map<String, Integer> colony = new TreeMap<>();
        Map<String, CargoStackAPI> fit = new TreeMap<>();
        int[] n = new int[6];
        for (CargoStackAPI s : hold.getStacksCopy()) {
            if (s == null || s.isNull()) continue;
            int many = Math.round(s.getSize());
            if (many < 1) continue;
            if (s.isWeaponStack() && s.getWeaponSpecIfWeapon() != null) {
                arms.merge(s.getWeaponSpecIfWeapon().getWeaponId(), many, Integer::sum);
                continue;
            }
            SpecialItemData d = s.getSpecialDataIfSpecial();
            SpecialItemSpecAPI spec = s.getSpecialItemSpecIfSpecial();
            if (d == null || spec == null || d.getId() == null) continue;
            String what = d.getData();
            if (forColony(d.getId())) {
                colony.merge(spec.getName(), many, Integer::sum);
                fit.putIfAbsent(spec.getName(), s);
            }
            else if (what != null && d.getId().equals("ship_bp")) n[0] += you.knowsShip(what) ? 0 : many;
            else if (what != null && d.getId().equals("weapon_bp")) n[1] += you.knowsWeapon(what) ? 0 : many;
            else if (what != null && d.getId().equals("fighter_bp")) n[2] += you.knowsFighter(what) ? 0 : many;
            else if (what != null && d.getId().equals("industry_bp")) n[3] += you.knowsIndustry(what) ? 0 : many;
            else if (what != null && d.getId().equals("modspec")) n[5] += you.knowsHullMod(what) || sector.getCharacterData() != null && sector.getCharacterData().knowsHullMod(what) ? 0 : many;
            else if (spec.hasTag("package_bp")) n[4] += many;
        }
        StringBuilder b = new StringBuilder(",\"bag\":{\"cap\":").append(Math.round(hold.getMaxCapacity())).append(",\"w\":");
        put(b, arms);
        put(b.append(",\"c\":"), colony);
        b.append(Fits.json(fit)).append(",\"b\":[");
        for (int i = 0; i < n.length; i++) b.append(i == 0 ? "" : ",").append(n[i]);
        return b.append("]}").toString();
    }

    /** The game keeps a list of what can be installed in a colony, and mods add theirs to it. */
    static boolean forColony(String id) {
        try {
            return ItemEffectsRepo.ITEM_EFFECTS.containsKey(id);
        } catch (Throwable e) {
            return false;
        }
    }

    private static void put(StringBuilder b, Map<String, Integer> m) {
        b.append('{');
        boolean any = false;
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            b.append(any ? "," : "").append(LinkScript.q(e.getKey())).append(':').append(e.getValue());
            any = true;
        }
        b.append('}');
    }
}

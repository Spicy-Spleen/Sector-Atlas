package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.SpecialItemPlugin;
import com.fs.starfarer.api.campaign.SpecialItemSpecAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.ShieldAPI;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.loading.Description;
import com.fs.starfarer.api.loading.FighterWingSpecAPI;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Whatever is on your mouse that is not a weapon: colony items, blueprints, items from mods, fighters and goods.
 * An item describes itself: it is asked for the same text it shows when you point at it, on a sheet nobody sees. Reads only.
 */
class Item {
    private String key = "";
    private String said = "";
    private Map<String, List<Float>> wings = null; // the base game's fighters: every number, sorted, by role

    /** ,"it":{...} or nothing. */
    String json(CargoStackAPI s) {
        String k = s.getType() + "|" + s.getData() + "|" + s.getDisplayName();
        if (s.getSpecialDataIfSpecial() != null) k += "|" + s.getSpecialDataIfSpecial().getId() + "|" + s.getSpecialDataIfSpecial().getData();
        if (k.equals(key)) return said;
        key = k;
        said = "";
        String b = null;
        try {
            if (s.isFighterWingStack()) b = wing(s.getFighterWingSpecIfWing());
            else if (s.isSpecialStack()) b = special(s);
            else if (s.isCommodityStack()) b = goods(s);
        } catch (Throwable t) { // one odd item from a mod: nothing to show for it, and the next one works again
            Global.getLogger(Item.class).info("Sector Atlas Link could not read the item you are holding: " + t);
        }
        if (b != null) said = ",\"it\":{\"n\":" + LinkScript.q(clean(s.getDisplayName())) + b + "}";
        return said;
    }

    void none() {
        key = said = "";
    }

    private static String special(CargoStackAPI s) throws Throwable {
        SpecialItemPlugin p = s.getPlugin();
        SpecialItemSpecAPI spec = s.getSpecialItemSpecIfSpecial();
        if (p == null || spec == null) return null;
        List<String> lines = new ArrayList<>();
        try {
            float w = Math.max(300f, p.getTooltipWidth());
            TooltipMakerAPI sheet = Global.getSettings().createCustom(w, 1000f, null).createUIElement(w, 1000f, false);
            p.createTooltip(sheet, true, null, null);
            read(sheet, 6, lines);
        } catch (Throwable t) { // it needs a real shop around it: then its plain description has to do
            lines.clear();
        }
        String name = clean(s.getDisplayName()), own = clean(p.getName());
        StringBuilder t = new StringBuilder();
        int n = 0;
        if (lines.isEmpty() && spec.getDesc() != null) lines.add(clean(spec.getDesc()));
        for (String l : lines) {
            if (l.length() < 3 || l.equals(name) || l.equals(own) || l.startsWith("Design type") || l.startsWith("Base value") || l.startsWith("Value:") || l.contains("press F") || l.contains("to expand")) continue;
            if (t.length() + l.length() > 1500 || n >= 14) break;
            t.append(n++ == 0 ? "" : ",").append(LinkScript.q(l));
        }
        String fit = "";
        if (Bag.forColony(spec.getId())) {
            List<MarketAPI> mine = new ArrayList<>(Misc.getPlayerMarkets(false));
            mine.sort((a, b) -> b.getSize() - a.getSize());
            fit = ",\"cf\":" + (mine.isEmpty() ? "null" : Fits.one(s, mine));
        }
        return ",\"k\":\"" + (fit.isEmpty() ? "special" : "colony") + "\",\"i\":" + LinkScript.q(String.valueOf(spec.getIconName())) + top(s, spec) + ",\"m\":[" + t + "]" + fit;
    }

    /** What the game draws on top of the plain picture: the cover that shows a module's condition, or the hullmod a mod spec is for. */
    private static String top(CargoStackAPI s, SpecialItemSpecAPI spec) {
        try {
            String d = s.getSpecialDataIfSpecial() == null ? null : s.getSpecialDataIfSpecial().getData();
            if (d == null) return "";
            if ("claudecores_cim_kit".equals(spec.getId())) {
                String tier = d.split(":")[0];
                return tier.matches("damaged|working|pristine") ? ",\"o\":\"graphics/claude_cores/cim/cim_tier_" + tier + ".png\"" : "";
            }
            if ("modspec".equals(spec.getId()) && Global.getSettings().getHullModSpec(d) != null) return ",\"h\":" + LinkScript.q(Global.getSettings().getHullModSpec(d).getSpriteName());
        } catch (Throwable t) { // the plain picture will do
        }
        return "";
    }

    /** The texts on a sheet, from top to bottom. */
    private static void read(Object on, int deep, List<String> out) throws Throwable {
        Object kids = deep < 1 ? null : Ui.call(on, "getChildrenCopy");
        if (!(kids instanceof List)) return;
        for (Object k : (List<?>) kids) {
            if (k instanceof LabelAPI) {
                String s = clean(((LabelAPI) k).getText());
                if (!s.isEmpty() && !out.contains(s)) out.add(s);
            } else if (k != null) {
                read(k, deep - 1, out);
            }
        }
    }

    private static String goods(CargoStackAPI s) {
        CommoditySpecAPI c = s.getResourceIfResource();
        if (c == null) return null;
        if (Parts.ID.equals(c.getId())) {
            try {
                String p = Parts.json();
                if (p != null) return p;
            } catch (Throwable t) { // a game without them, or one that changed how they work: the plain card will do
            }
        }
        Description d = Global.getSettings().getDescription(c.getId(), Description.Type.RESOURCE);
        String t = d == null ? "" : clean(d.getText1());
        return ",\"k\":\"goods\",\"i\":" + LinkScript.q(String.valueOf(c.getIconName())) + ",\"id\":" + LinkScript.q(c.getId()) + ",\"m\":[" + (t.isEmpty() || t.startsWith("No description") ? "" : LinkScript.q(t.length() > 700 ? t.substring(0, t.lastIndexOf(' ', 700)) + "..." : t)) + "]";
    }

    // ---------------------------------------------------------------- fighters

    /** Damage (a second for a fighter, one attack run for a bomber), toughness, speed and how fast lost ones are replaced, for the whole wing. */
    private static float[] numbers(FighterWingSpecAPI w) {
        ShipVariantAPI v = w.getVariant();
        ShipHullSpecAPI h = v.getHullSpec();
        float hurt = 0f;
        for (WeaponSpecAPI g : guns(v).keySet()) {
            WeaponAPI.DerivedWeaponStatsAPI d = g.getDerivedStats();
            if (d == null) continue;
            boolean few = g.usesAmmo() && g.getAmmoPerSecond() <= 0f;
            float x = w.isBomber() ? (few ? Math.min(d.getDamageOver30Sec(), g.getMaxAmmo() * d.getDamagePerShot()) : d.getDps() * 5f) : few ? 0f : d.getDps();
            hurt += Math.max(0f, x) * guns(v).get(g);
        }
        float tough = h.getHitpoints() + h.getArmorRating();
        return new float[]{hurt * w.getNumFighters(), tough * w.getNumFighters(), h.getEngineSpec().getMaxSpeed(), w.getRefitTime()};
    }

    private static Map<WeaponSpecAPI, Integer> guns(ShipVariantAPI v) {
        Map<String, String> at = new HashMap<>(v.getHullSpec().getBuiltInWeapons());
        for (String slot : v.getFittedWeaponSlots()) if (v.getWeaponId(slot) != null) at.put(slot, v.getWeaponId(slot));
        Map<WeaponSpecAPI, Integer> m = new LinkedHashMap<>();
        for (String id : at.values()) {
            WeaponSpecAPI g = Global.getSettings().getWeaponSpec(id);
            if (g != null && g.getType() != WeaponAPI.WeaponType.DECORATIVE) m.merge(g, 1, Integer::sum);
        }
        return m;
    }

    private void base() {
        wings = new HashMap<>();
        for (FighterWingSpecAPI w : Global.getSettings().getAllFighterWingSpecs()) {
            if (w.getSourceMod() != null || w.hasTag("no_drop") || w.hasTag("no_sell") || w.getVariant() == null) continue;
            float[] x = numbers(w);
            for (int i = 0; i < x.length; i++) wings.computeIfAbsent((w.isBomber() ? "b" : "f") + i, q -> new ArrayList<>()).add(x[i]);
        }
        for (List<Float> l : wings.values()) Collections.sort(l);
    }

    /** How many in 100 are below v. Equal ones count half. */
    static int beats(List<Float> l, float v) {
        if (l == null || l.size() < 5) return -1;
        int lo = 0, same = 0;
        for (float x : l) {
            if (Math.abs(x - v) < 0.001f) same++;
            else if (x < v) lo++;
        }
        return Math.round(100f * (lo + same / 2f) / l.size());
    }

    private String wing(FighterWingSpecAPI w) {
        ShipVariantAPI v = w.getVariant();
        ShipHullSpecAPI h = v.getHullSpec();
        if (wings == null) base();
        float[] x = numbers(w);
        String g = w.isBomber() ? "b" : "f";
        StringBuilder b = new StringBuilder(",\"k\":\"wing\",\"i\":").append(LinkScript.q(String.valueOf(h.getSpriteName())));
        b.append(",\"r\":").append(LinkScript.q(String.valueOf(w.getRoleDesc()))).append(",\"b\":").append(w.isBomber() ? 1 : 0).append(",\"c\":").append(w.getNumFighters());
        b.append(",\"o\":").append(Math.round(w.getOpCost(null))).append(",\"d\":").append(Math.round(w.getRange()));
        ShieldAPI.ShieldType s = h.getShieldType();
        b.append(",\"s\":").append(s == ShieldAPI.ShieldType.FRONT || s == ShieldAPI.ShieldType.OMNI ? 1 : 0).append(",\"x\":[");
        for (int i = 0; i < x.length; i++) b.append(i == 0 ? "" : ",").append(Math.round(x[i]));
        b.append("],\"q\":[");
        for (int i = 0; i < x.length; i++) b.append(i == 0 ? "" : ",").append(beats(wings.get(g + i), x[i]));
        b.append("],\"w\":[");
        int n = 0;
        for (Map.Entry<WeaponSpecAPI, Integer> e : guns(v).entrySet()) {
            DamageType d = e.getKey().getDamageType();
            b.append(n++ == 0 ? "[" : ",[").append(LinkScript.q(clean(e.getKey().getWeaponName()))).append(',').append(e.getValue()).append(",\"").append(d == null ? "" : d.name().toLowerCase()).append("\"]");
        }
        b.append("],\"m\":[");
        Description d = h.getDescriptionId() == null ? null : Global.getSettings().getDescription(h.getDescriptionId(), Description.Type.SHIP);
        String t = d == null ? "" : clean(d.getText1FirstPara());
        if (!t.isEmpty() && !t.startsWith("No description")) {
            if (t.length() > 420 && t.lastIndexOf(". ", 420) > 60) t = t.substring(0, t.lastIndexOf(". ", 420) + 1);
            b.append(LinkScript.q(t));
        }
        return b.append(']').toString();
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }
}

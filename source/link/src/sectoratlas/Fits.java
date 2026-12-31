package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.SpecialItemSpecAPI;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.InstallableIndustryItemPlugin;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.econ.impl.InstallableItemEffect;
import com.fs.starfarer.api.impl.campaign.econ.impl.ItemEffectsRepo;
import com.fs.starfarer.api.loading.IndustrySpecAPI;
import com.fs.starfarer.api.util.Misc;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which of your colonies can use a colony item. It asks the game's own industries, so items and buildings from mods work too. Installs nothing. */
class Fits {
    private static final int MOST = 6;

    /** ,"cf":{"item":{"ok":[[colony,building]],"full":[[colony,building,what it holds now]],"no":[[colony,building,what is missing]],"for":[buildings it is made for]}}, or nothing while you have no colony. */
    static String json(Map<String, CargoStackAPI> items) {
        if (items.isEmpty()) return "";
        List<MarketAPI> mine = new ArrayList<>(Misc.getPlayerMarkets(false));
        if (mine.isEmpty()) return "";
        mine.sort((a, b) -> b.getSize() - a.getSize());
        StringBuilder b = new StringBuilder(",\"cf\":{");
        boolean any = false;
        for (Map.Entry<String, CargoStackAPI> e : items.entrySet()) {
            String s;
            try {
                s = one(e.getValue(), mine);
            } catch (Throwable t) { // one odd item from a mod must not hide the others
                continue;
            }
            b.append(any ? "," : "").append(LinkScript.q(e.getKey())).append(':').append(s);
            any = true;
        }
        return b.append('}').toString();
    }

    static String one(CargoStackAPI stack, List<MarketAPI> mine) {
        SpecialItemData item = stack.getSpecialDataIfSpecial();
        List<String[]> ok = new ArrayList<>(), full = new ArrayList<>(), no = new ArrayList<>();
        for (MarketAPI m : mine) {
            for (Industry i : m.getIndustries()) {
                InstallableIndustryItemPlugin slot = slot(i, stack);
                if (slot == null) continue;
                SpecialItemData now = slot.getCurrentlyInstalledItemData();
                if (now != null) full.add(new String[]{m.getName(), i.getCurrentName(), name(now)});
                else if (i.isBuilding() && !i.isUpgrading()) no.add(new String[]{m.getName(), i.getCurrentName(), "still being built"});
                else if (slot.canBeInstalled(item)) ok.add(new String[]{m.getName(), i.getCurrentName()});
                else no.add(new String[]{m.getName(), i.getCurrentName(), missing(item, i)});
            }
        }
        StringBuilder b = new StringBuilder("{\"ok\":");
        put(b, ok);
        put(b.append(",\"full\":"), full);
        put(b.append(",\"no\":"), no);
        b.append(",\"for\":[");
        boolean any = false;
        for (String s : madeFor(stack.getSpecialItemSpecIfSpecial())) {
            b.append(any ? "," : "").append(LinkScript.q(s));
            any = true;
        }
        return b.append("]}").toString();
    }

    private static InstallableIndustryItemPlugin slot(Industry i, CargoStackAPI stack) {
        if (i == null || i.isHidden()) return null;
        List<InstallableIndustryItemPlugin> all = i.getInstallableItems();
        if (all != null) for (InstallableIndustryItemPlugin p : all) if (p != null && p.isInstallableItem(stack)) return p;
        return null;
    }

    private static String name(SpecialItemData d) {
        SpecialItemSpecAPI s = Global.getSettings().getSpecialItemSpec(d.getId());
        return s == null ? "" : s.getName();
    }

    /** What the colony lacks, in the game's own words, such as "extreme heat". */
    private static String missing(SpecialItemData item, Industry i) {
        InstallableItemEffect e = ItemEffectsRepo.ITEM_EFFECTS.get(item.getId());
        List<String> l = e == null ? null : e.getUnmetRequirements(i);
        return l == null ? "" : String.join(", ", l);
    }

    private static Set<String> madeFor(SpecialItemSpecAPI spec) {
        Set<String> names = new LinkedHashSet<>();
        String ids = spec == null ? null : spec.getParams();
        if (ids != null) for (String id : ids.split(",")) {
            if (id.trim().isEmpty() || names.size() >= MOST) continue;
            try {
                IndustrySpecAPI s = Global.getSettings().getIndustrySpec(id.trim());
                if (s != null) names.add(s.getName());
            } catch (Throwable e) {
                // made for something this game does not have
            }
        }
        return names;
    }

    private static void put(StringBuilder b, List<String[]> l) {
        b.append('[');
        for (int i = 0; i < l.size() && i < MOST; i++) {
            b.append(i == 0 ? "[" : ",[");
            for (int k = 0; k < l.get(i).length; k++) b.append(k == 0 ? "" : ",").append(LinkScript.q(l.get(i)[k]));
            b.append(']');
        }
        b.append(']');
    }
}

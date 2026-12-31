package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.characters.MutableCharacterStatsAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.DModManager;
import com.fs.starfarer.api.util.Misc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The fleet at a glance, for the fleet and refit screens. Strength is the game's own rating. Reads only. */
class Fleet {
    static String json(CampaignFleetAPI fleet) {
        List<FleetMemberAPI> all = new ArrayList<>();
        Map<FleetMemberAPI, Float> power = new HashMap<>();
        MutableCharacterStatsAPI me = Global.getSector().getPlayerPerson() == null ? null : Global.getSector().getPlayerPerson().getStats();
        int low = 999;
        double sum = 0;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (m == null || m.isFighterWing() || m.getStats() == null || m.getVariant() == null) continue;
            all.add(m);
            low = Math.min(low, burn(m));
            float p = m.isMothballed() || m.isCivilian() ? 0 : Misc.getMemberStrength(m);
            power.put(m, p);
            sum += p;
        }
        if (all.isEmpty()) return "";
        int next = 999;
        List<FleetMemberAPI> slow = new ArrayList<>();
        for (FleetMemberAPI m : all) {
            if (burn(m) == low) slow.add(m);
            else next = Math.min(next, burn(m));
        }
        CargoAPI c = fleet.getCargo();
        StringBuilder b = new StringBuilder(",\"fleet\":{\"n\":").append(all.size()).append(",\"power\":").append(Math.round(sum));
        if (c != null) {
            b.append(",\"cargo\":[").append(Math.round(c.getSpaceUsed())).append(',').append(Math.round(c.getMaxCapacity())).append("],\"crew\":[").append(c.getCrew()).append(',').append(Math.round(c.getMaxPersonnel())).append(',').append(Math.round(fleet.getFleetData().getMinCrew())).append(',').append(c.getMarines()).append(']');
        }
        b.append(",\"burn\":").append(low).append(",\"next\":").append(next == 999 ? low : next).append(",\"slowN\":").append(slow.size());
        List<FleetMemberAPI> l = new ArrayList<>(all);
        l.sort((x, y) -> Float.compare(power.get(y), power.get(x)));
        list(b, "top", l, 5, m -> power.get(m) > 0, m -> ",\"v\":" + Math.round(power.get(m)) + ",\"cr\":" + Math.round(m.getRepairTracker() == null ? 0 : m.getRepairTracker().getCR() * 100) + (m.getCaptain() == null || m.getCaptain().isDefault() ? ",\"no\":1" : ""));
        l.sort((x, y) -> Integer.compare(Kills.of(y), Kills.of(x)));
        list(b, "kills", l, 5, m -> Kills.of(m) > 0, m -> ",\"v\":" + Kills.of(m));
        list(b, "slow", slow, 5, m -> true, m -> ",\"c\":" + Math.round(m.getCargoCapacity()) + ",\"f\":" + Math.round(m.getFuelCapacity()));
        l.sort((x, y) -> Float.compare(month(y), month(x)));
        list(b, "eat", l, 5, m -> month(m) > 0, m -> ",\"v\":" + Math.round(month(m)));
        l.sort((x, y) -> Float.compare(y.getCargoCapacity(), x.getCargoCapacity()));
        list(b, "haul", l, 5, m -> m.getCargoCapacity() >= 1, m -> ",\"v\":" + Math.round(m.getCargoCapacity()));
        Map<FleetMemberAPI, Integer> spare = new HashMap<>();
        if (me != null) for (FleetMemberAPI m : all) spare.put(m, m.isMothballed() ? 0 : m.getVariant().getUnusedOP(me));
        l.sort((x, y) -> Integer.compare(spare.getOrDefault(y, 0), spare.getOrDefault(x, 0)));
        list(b, "spare", l, 5, m -> spare.getOrDefault(m, 0) >= 3, m -> ",\"v\":" + spare.get(m));
        l.sort((x, y) -> Integer.compare(DModManager.getNumDMods(y.getVariant()), DModManager.getNumDMods(x.getVariant())));
        list(b, "hurt", l, 5, m -> DModManager.getNumDMods(m.getVariant()) > 0, m -> ",\"v\":" + DModManager.getNumDMods(m.getVariant()));
        return b.append('}').toString();
    }

    private interface Yes {
        boolean of(FleetMemberAPI m);
    }

    private interface Extra {
        String of(FleetMemberAPI m);
    }

    private static void list(StringBuilder b, String key, List<FleetMemberAPI> l, int max, Yes yes, Extra extra) {
        b.append(",\"").append(key).append("\":[");
        int n = 0;
        for (FleetMemberAPI m : l) {
            if (n >= max) break;
            if (!yes.of(m)) continue;
            b.append(n++ == 0 ? "" : ",").append("{\"n\":").append(LinkScript.q(m.getShipName())).append(",\"h\":").append(LinkScript.q(m.getHullSpec() == null ? "" : m.getHullSpec().getHullName())).append(",\"i\":").append(LinkScript.q(m.getHullSpec() == null ? "" : m.getHullSpec().getSpriteName())).append(",\"z\":").append(size(m)).append(extra.of(m)).append('}');
        }
        b.append(']');
    }

    static int burn(FleetMemberAPI m) {
        return Math.round(m.getStats().getMaxBurnLevel().getModifiedValue());
    }

    /** 1 frigate, 2 destroyer, 3 cruiser, 4 capital. */
    static int size(FleetMemberAPI m) {
        return m.isCapital() ? 4 : m.isCruiser() ? 3 : m.isDestroyer() ? 2 : 1;
    }

    static float month(FleetMemberAPI m) {
        return m.isMothballed() ? 0 : m.getStats().getSuppliesPerMonth().getModifiedValue();
    }
}

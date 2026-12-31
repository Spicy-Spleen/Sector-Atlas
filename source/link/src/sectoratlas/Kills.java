package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.CombatDamageData;
import com.fs.starfarer.api.campaign.CombatDamageData.DealtByFleetMember;
import com.fs.starfarer.api.campaign.EngagementResultForFleetAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * How many ships each of yours has beaten. Nothing runs during a battle: when it is over, the game already knows who did how much
 * hull damage to whom, because it needs that for experience. A kill goes to the ship that did the most.
 * Kept in saves/common, never in your save. Each battle has its date, so going back to an older save takes its kills back too.
 */
class Kills extends BaseCampaignEventListener {
    private static final String FILE = "sector_atlas_kills";
    private static final int KEEP = 80; // battles kept one by one, older ones are added together
    private static JSONObject all = null;
    private static Map<String, Integer> sums = new HashMap<>();
    private static String whose = "";
    static long won = 0; // when you last won a battle, on your computer's clock

    Kills() {
        super(false);
    }

    /** Once, when a game is loaded. */
    static void load() {
        all = null;
        sums = new HashMap<>();
        whose = "";
        won = 0;
        try {
            all = Global.getSettings().fileExistsInCommon(FILE) ? new JSONObject(Global.getSettings().readTextFileFromCommon(FILE)) : new JSONObject();
            if (Global.getSector().getPlayerPerson() == null) return;
            whose = Global.getSector().getPlayerPerson().getId();
            add();
        } catch (Exception e) {
            Global.getLogger(Kills.class).warn("Sector Atlas Link could not read its kill counts", e);
        }
    }

    static int of(FleetMemberAPI m) {
        Integer n = m == null ? null : sums.get(m.getId());
        return n == null ? 0 : n;
    }

    /** Adds up every battle that has happened by now. */
    private static void add() throws Exception {
        sums = new HashMap<>();
        JSONArray l = all.optJSONArray(whose);
        long now = Global.getSector().getClock().getTimestamp();
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject b = l.getJSONObject(i);
            if (b.getLong("t") <= now) merge(sums, b.getJSONObject("k"));
        }
    }

    private static void merge(Map<String, Integer> to, JSONObject k) throws Exception {
        for (Iterator<?> it = k.keys(); it.hasNext(); ) {
            String id = String.valueOf(it.next());
            Integer had = to.get(id);
            to.put(id, (had == null ? 0 : had) + k.getInt(id));
        }
    }

    @Override
    public void reportPlayerEngagement(EngagementResultAPI result) {
        if (result != null && result.didPlayerWin()) won = System.currentTimeMillis();
        try {
            Map<String, Integer> k = count(result);
            if (k.isEmpty() || all == null || whose.isEmpty()) return;
            long now = Global.getSector().getClock().getTimestamp();
            JSONArray old = all.optJSONArray(whose);
            JSONArray l = new JSONArray();
            // battles from a future you went back on never happened
            for (int i = 0; old != null && i < old.length(); i++) if (old.getJSONObject(i).getLong("t") <= now) l.put(old.get(i));
            l.put(new JSONObject().put("t", now).put("k", new JSONObject(k)));
            while (l.length() > KEEP) {
                JSONArray less = new JSONArray();
                Map<String, Integer> both = new HashMap<>();
                merge(both, l.getJSONObject(0).getJSONObject("k"));
                merge(both, l.getJSONObject(1).getJSONObject("k"));
                less.put(new JSONObject().put("t", l.getJSONObject(1).getLong("t")).put("k", new JSONObject(both)));
                for (int i = 2; i < l.length(); i++) less.put(l.get(i));
                l = less;
            }
            all.put(whose, l);
            add();
            Global.getSettings().writeTextFileToCommon(FILE, all.toString());
        } catch (Throwable t) {
            Global.getLogger(Kills.class).warn("Sector Atlas Link could not count the kills of this battle", t);
        }
    }

    static Map<String, Integer> count(EngagementResultAPI result) {
        Map<String, Integer> out = new HashMap<>();
        CombatDamageData d = result == null ? null : result.getLastCombatDamageData();
        if (d == null) return out;
        EngagementResultForFleetAPI them = result.didPlayerWin() ? result.getLoserResult() : result.getWinnerResult();
        EngagementResultForFleetAPI us = result.didPlayerWin() ? result.getWinnerResult() : result.getLoserResult();
        if (them == null || us == null) return out;
        Set<FleetMemberAPI> dead = new HashSet<>();
        if (them.getDestroyed() != null) dead.addAll(them.getDestroyed());
        if (them.getDisabled() != null) dead.addAll(them.getDisabled());
        for (FleetMemberAPI x : dead) {
            if (x == null || x.isFighterWing()) continue;
            Map<FleetMemberAPI, Float> did = new HashMap<>();
            for (DealtByFleetMember by : d.getDealt().values()) {
                if (by.getMember() == null || !by.getDamage().containsKey(x)) continue;
                FleetMemberAPI who = by.getMember().isFighterWing() ? carrier(by.getMember(), us) : by.getMember();
                if (who == null) continue;
                Float had = did.get(who);
                did.put(who, (had == null ? 0 : had) + by.getDamage().get(x).hullDamage);
            }
            FleetMemberAPI best = null;
            for (FleetMemberAPI who : did.keySet()) if (best == null || did.get(who) > did.get(best)) best = who;
            if (best == null || did.get(best) <= 0 || best.getOwner() != 0 || best.isAlly()) continue;
            Integer had = out.get(best.getId());
            out.put(best.getId(), (had == null ? 0 : had) + 1);
        }
        return out;
    }

    /** What fighters shoot down counts for the ship that flies them. */
    private static FleetMemberAPI carrier(FleetMemberAPI wing, EngagementResultForFleetAPI us) {
        if (us.getDeployed() == null) return null;
        for (FleetMemberAPI m : us.getDeployed()) {
            if (m != null && m.getVariant() != null && m.getVariant().getFittedWings() != null && m.getVariant().getFittedWings().contains(wing.getSpecId())) return m;
        }
        return null;
    }
}

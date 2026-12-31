package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The weapon on your mouse in the cargo screen. The game takes it out of the hold or off the shelf for as long as you hold it. Reads only. */
class Arms {
    private Map<String, Integer> whole = null; // everything in the hold and on the shelves
    private int shelves = -1;
    private double purse = -1;
    private String last = null;
    private String hand = null;
    private boolean off = false;

    private final Item item = new Item();

    /** ,"arm":"id" for the weapon you hold, ,"it":{...} for anything else, or nothing. open = the cargo screen is up, loot = a dialog is, and no other screen on top. */
    String json(boolean open, boolean loot) {
        if (off) return "";
        try {
            CargoStackAPI[] s = open || loot ? Ui.hand(Global.getSector()) : null;
            if (s != null) { // the game says itself what is on the mouse, in loot windows too
                whole = null;
                last = hand = null;
                if (s.length == 0) {
                    item.none();
                    return "";
                }
                if (!s[0].isWeaponStack() || s[0].getWeaponSpecIfWeapon() == null) return item.json(s[0]);
                return ",\"arm\":" + LinkScript.q(s[0].getWeaponSpecIfWeapon().getWeaponId());
            }
            item.none();
            String now = open ? look(Global.getSector()) : null;
            if (!open) whole = null;
            boolean sure = now != null && now.equals(last); // seen twice in a row, so it is not just passing from one side to the other
            last = now;
            hand = sure ? now : now == null ? null : hand;
            return hand == null ? "" : ",\"arm\":" + LinkScript.q(hand);
        } catch (RuntimeException e) {
            off = true;
            Global.getLogger(Arms.class).warn("Sector Atlas Link cannot see which weapon you are holding", e);
            return "";
        }
    }

    private String look(SectorAPI sector) {
        CampaignFleetAPI me = sector.getPlayerFleet();
        if (me == null || me.getCargo() == null) return null;
        List<CargoAPI> all = new ArrayList<>();
        all.add(me.getCargo());
        MarketAPI m = Trade.docked(sector);
        if (m != null) for (SubmarketAPI s : m.getSubmarketsCopy()) if (s.getCargoNullOk() != null) all.add(s.getCargoNullOk());
        Map<String, Integer> n = new HashMap<>();
        for (CargoAPI c : all) {
            List<CargoAPI.CargoItemQuantity<String>> l = c.getWeapons();
            if (l != null) for (CargoAPI.CargoItemQuantity<String> q : l) if (q != null && q.getItem() != null) n.merge(q.getItem(), q.getCount(), Integer::sum);
        }
        double money = me.getCargo().getCredits().get();
        if (whole == null || all.size() != shelves || money != purse) { // just opened, or a deal went through: this is the new normal
            whole = n;
            shelves = all.size();
            purse = money;
            return null;
        }
        String gone = null;
        for (Map.Entry<String, Integer> e : whole.entrySet()) if (n.getOrDefault(e.getKey(), 0) < e.getValue()) gone = gone == null || e.getKey().equals(last) ? e.getKey() : gone;
        if (gone == null) whole = n; // nothing is missing, and something may have come in
        return gone;
    }
}

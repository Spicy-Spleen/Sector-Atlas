package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.DModManager;
import java.util.ArrayList;
import java.util.List;

/**
 * Domain-grade Parts, new in Starsector 0.98.5a. They are not for trading: they cost a lot, sell for next to nothing, and repair D-mods.
 * So the card says what they cost and what your own ships would need. Older games do not have them and never get here.
 */
final class Parts {
    private Parts() {}

    static final String ID = "parts";

    /** ,"k":"parts",... : price to buy and what you get, if you are at a port, and each damaged ship: name, class, D-mods, parts for one. */
    static String json() {
        CommoditySpecAPI c = Global.getSettings().getCommoditySpec(ID);
        CampaignFleetAPI me = Global.getSector().getPlayerFleet();
        if (c == null || me == null) return null;
        StringBuilder b = new StringBuilder(",\"k\":\"parts\",\"i\":").append(LinkScript.q(c.getIconName()));
        MarketAPI m = Trade.docked(Global.getSector());
        if (m != null) {
            float t = m.getTariff() == null ? 0 : m.getTariff().getModifiedValue();
            b.append(",\"bp\":").append(Math.round(c.getBasePrice() * (1 + t))).append(",\"sp\":").append(Math.round(c.getBasePrice() * c.getSellPriceMult() * (1 - t)));
        }
        List<Object[]> hurt = new ArrayList<>();
        for (FleetMemberAPI s : me.getFleetData().getMembersListCopy()) {
            if (s == null || s.isFighterWing() || s.getVariant() == null || s.getHullSpec() == null) continue;
            int n = DModManager.getNumDMods(s.getVariant());
            int each = s.getHullSpec().getPartsPerDmod();
            if (n > 0 && each > 0) hurt.add(new Object[] {s.getShipName(), s.getHullSpec().getHullName(), n, each});
        }
        // the cheapest repair first
        hurt.sort((x, y) -> (Integer) x[3] - (Integer) y[3]);
        b.append(",\"fx\":[");
        for (int i = 0; i < hurt.size() && i < 60; i++) {
            Object[] h = hurt.get(i);
            b.append(i == 0 ? "" : ",").append('[').append(LinkScript.q(String.valueOf(h[0]))).append(',').append(LinkScript.q(String.valueOf(h[1]))).append(',').append(h[2]).append(',').append(h[3]).append(']');
        }
        return b.append("],\"hv\":").append(Math.round(me.getCargo().getCommodityQuantity(ID))).toString();
    }
}

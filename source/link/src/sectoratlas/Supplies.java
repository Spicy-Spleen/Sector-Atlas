package sectoratlas;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetLogisticsAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

/** How long the supplies last: what is in the hold, what repairs still need, and what a normal day costs. */
class Supplies {
    private long looked = 0;
    private float repair = 0;
    private int was = 0;

    /** ,"sup":[in the hold, still needed for repairs, normal use per day, light-years per day] */
    String json(CampaignFleetAPI fleet, boolean busy) {
        FleetLogisticsAPI l = fleet.getLogistics();
        if (l == null || fleet.getCargo() == null || fleet.getFleetData() == null) return "";
        long now = System.currentTimeMillis();
        float day = 0;
        int hurt = 0;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (m == null || m.isMothballed() || m.getStats() == null) continue;
            if (m.needsRepairs() || m.getRepairTracker() != null && m.getRepairTracker().getCR() < m.getRepairTracker().getMaxCR() - 0.005f) hurt++;
            day += m.getStats().getSuppliesPerMonth().getModifiedValue() / 30f;
        }
        // adding up the repairs makes the game go over the whole fleet, so only ask when a ship needs any, and rarely
        if (hurt == 0) {
            repair = 0;
            looked = 0;
        } else if (!busy && (looked == 0 || hurt > was || now - looked > 20000)) {
            looked = now;
            repair = Math.max(0, l.getTotalRepairAndRecoverySupplyCost());
        }
        was = hurt;
        day += l.getExcessCargoCapacitySupplyCost() + l.getExcessFuelCapacitySupplyCost() + l.getExcessPersonnelCapacitySupplyCost() + l.getExcessShipsSupplyCost();
        float total = l.getTotalSuppliesPerDay(); // includes today's repairs
        if (repair < 1 && total > 0) day = total;
        // the game's day is 10 seconds and a light-year is 2000 units
        return ",\"sup\":[" + Math.round(fleet.getCargo().getSupplies()) + "," + Math.round(repair) + "," + Math.round(day * 10) / 10.0 + "," + Math.round(fleet.getTravelSpeed() * 10 / 2000f * 100) / 100.0 + "]";
    }
}

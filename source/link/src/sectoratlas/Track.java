package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SectorEntityToken.VisibilityLevel;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;

/**
 * Enemy fleets in this system that your own Intel screen keeps on the map, looked up once when you fire a sensor burst.
 * Only what Intel already gives you, under the name Intel uses, and only roughly where: the app points the way.
 */
final class Track {
    private Track() {}

    static String json(long now) {
        SectorAPI sector = Global.getSector();
        CampaignFleetAPI me = sector == null ? null : sector.getPlayerFleet();
        LocationAPI loc = me == null ? null : me.getContainingLocation();
        if (loc == null || loc.isHyperspace() || sector.getIntelManager() == null) return "";
        StringBuilder b = new StringBuilder();
        StringBuilder seen = new StringBuilder("|");
        int n = 0;
        for (IntelInfoPlugin i : sector.getIntelManager().getIntel()) {
            try {
                if (i == null || i.isHidden() || i.isEnding() || i.isEnded()) continue;
                SectorEntityToken at = i.getMapLocation(null);
                if (!(at instanceof CampaignFleetAPI)) continue;
                CampaignFleetAPI f = (CampaignFleetAPI) at;
                if (f == me || f.getContainingLocation() != loc || !f.isAlive() || f.isExpired() || f.isHidden() || f.isStationMode() || f.getLocation() == null || !f.isHostileTo(me)) continue;
                if (f.getVisibilityLevelToPlayerFleet() == VisibilityLevel.COMPOSITION_AND_FACTION_DETAILS) continue; // you can see it: it is on the map already
                if (seen.indexOf("|" + f.getId() + "|") >= 0) continue;
                String name = i.getSmallDescriptionTitle();
                if (name == null || name.isEmpty()) continue;
                seen.append(f.getId()).append('|');
                b.append(n++ == 0 ? "" : ",").append("{\"id\":").append(LinkScript.q(f.getId())).append(",\"n\":").append(LinkScript.q(name));
                b.append(",\"x\":").append(Math.round(f.getLocation().x / 100) * 100).append(",\"y\":").append(Math.round(f.getLocation().y / 100) * 100).append('}');
                if (n == 5) break;
            } catch (Throwable t) {
                // an entry from a mod that cannot answer without its own screen: skip it
            }
        }
        return n == 0 ? "" : ",\"trk\":{\"b\":" + now + ",\"l\":" + LinkScript.q(loc.getName()) + ",\"f\":[" + b + "]}";
    }
}

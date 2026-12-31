package sectoratlas;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.impl.campaign.intel.bar.PortsideBarData;
import com.fs.starfarer.api.impl.campaign.intel.bar.PortsideBarEvent;
import com.fs.starfarer.api.impl.campaign.intel.bar.events.BaseBarEventWithPerson;
import com.fs.starfarer.api.impl.campaign.missions.hub.BaseHubMission;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionBarEventWrapper;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.AddBarEvent;

import java.util.ArrayList;
import java.util.List;

/** What kind of offers the bar has, in the order the game lists them. Reads only: it never creates or changes an offer. */
class Bar {
    private static final List<String> LISTED = new ArrayList<>(); // rules offers on the list you last saw
    private static String chosen = null;

    static void forget() {
        LISTED.clear();
        chosen = null;
    }

    /** ,"offers":[{id, class, name, pay, option}] while the list of people at the bar is on screen, or nothing. */
    static String json(OptionPanelAPI o, MarketAPI m) {
        if (o == null || m == null || !o.hasOption("barLeave")) return "";
        try {
            StringBuilder b = new StringBuilder();
            int n = 0;
            forget();
            // story and rules offers come first; asking for them when there are none would create an empty list
            if (m.getMemoryWithoutUpdate().contains(AddBarEvent.KEY)) {
                for (AddBarEvent.BarEventData e : AddBarEvent.getTempEvents(m).events.values()) {
                    if (!o.hasOption(e.optionId)) continue;
                    LISTED.add(e.optionId);
                    add(b, n++, e.optionId, "", "", 0, e.option);
                }
            }
            Object ids = m.getMemoryWithoutUpdate().get("$BarCMD_shownEvents");
            if (ids instanceof List) {
                for (Object id : (List<?>) ids) {
                    for (PortsideBarEvent e : PortsideBarData.getInstance().getEvents()) {
                        if (id == null || !id.equals(e.getBarEventId())) continue;
                        if (e instanceof HubMissionBarEventWrapper) {
                            Object h = ((HubMissionBarEventWrapper) e).getMission();
                            if (h == null) continue;
                            boolean known = h instanceof BaseHubMission;
                            String name = known ? ((BaseHubMission) h).getBaseName() : "";
                            if (name == null || name.startsWith("Call setName")) name = "";
                            add(b, n++, String.valueOf(id), h.getClass().getSimpleName(), name, known ? ((BaseHubMission) h).getCreditsReward() : 0, "");
                        } else if (o.hasOption(e)) {
                            add(b, n++, String.valueOf(id), e.getClass().getSimpleName(), "", 0, "");
                        }
                        break;
                    }
                }
            }
            // numbers only when every line of the game's list is accounted for
            List<?> all = o.getSavedOptionList();
            return ",\"offers\":[" + b + "]" + (all != null && all.size() == n + 1 ? ",\"num\":1" : "");
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** ,"pick":{...}: the one offer you are talking about, who is offering it, and where the game's own map marker for it would be. */
    static String pick(InteractionDialogAPI d) {
        try {
            if (d.getOptionPanel() == null || d.getOptionPanel().hasOption("barLeave")) return "";
            HubMissionBarEventWrapper one = null;
            for (PortsideBarEvent e : PortsideBarData.getInstance().getEvents()) {
                if (!(e instanceof HubMissionBarEventWrapper) || ((HubMissionBarEventWrapper) e).getMission() == null) continue;
                if (one != null) return ""; // the game drops all others once you pick one
                one = (HubMissionBarEventWrapper) e;
            }
            PersonAPI p = d.getInteractionTarget().getActivePerson();
            String id = one == null ? null : one.getBarEventId();
            if (one == null) {
                PortsideBarEvent e = Peek.event(d);
                if (e != null) {
                    id = e.getBarEventId();
                    if (e instanceof BaseBarEventWithPerson && ((BaseBarEventWithPerson) e).getPerson() != null) p = ((BaseBarEventWithPerson) e).getPerson();
                    else {
                        PersonAPI shown = Peek.face(e, d);
                        if (shown != null) p = shown;
                    }
                } else {
                    Object o = d.getInteractionTarget().getMemoryWithoutUpdate().get("$option");
                    if (o == null && p != null) o = p.getMemoryWithoutUpdate().get("$option");
                    if (o instanceof String && LISTED.contains(o)) chosen = (String) o;
                    id = chosen;
                }
            }
            StringBuilder b = new StringBuilder();
            if (id != null) b.append("\"id\":").append(LinkScript.q(id));
            if (p != null) {
                String post = p.getPost() != null ? p.getPost() : p.getRank();
                b.append(b.length() == 0 ? "" : ",").append("\"who\":").append(LinkScript.q(p.getNameString())).append(",\"post\":").append(LinkScript.q(post)).append(",\"img\":").append(LinkScript.q(p.getPortraitSprite()));
                if (p.getFaction() != null) b.append(",\"fac\":").append(LinkScript.q(p.getFaction().getDisplayName()));
            }
            if (one != null && one.getMission() instanceof BaseHubMission) {
                BaseHubMission m = (BaseHubMission) one.getMission();
                SectorEntityToken t = null;
                try {
                    if (m.getStartingStage() != null) t = m.getMapLocation(null, m.getStartingStage());
                } catch (RuntimeException ignored) {
                    // a mission without a place
                }
                if (t != null && t.getLocationInHyperspace() != null) {
                    String s = t.getContainingLocation() == null ? "" : t.getContainingLocation().getName();
                    b.append(",\"at\":{\"n\":").append(LinkScript.q(t.getName())).append(",\"s\":").append(LinkScript.q(s));
                    b.append(",\"x\":").append(Math.round(t.getLocationInHyperspace().x)).append(",\"y\":").append(Math.round(t.getLocationInHyperspace().y)).append('}');
                }
            }
            return b.length() == 0 ? "" : ",\"pick\":{" + b + "}";
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static void add(StringBuilder b, int n, String id, String type, String name, int pay, String option) {
        b.append(n == 0 ? "" : ",").append("{\"id\":").append(LinkScript.q(id)).append(",\"c\":").append(LinkScript.q(type)).append(",\"n\":").append(LinkScript.q(name));
        if (pay > 0) b.append(",\"p\":").append(pay);
        if (option != null && !option.isEmpty()) b.append(",\"o\":").append(LinkScript.q(option));
        b.append('}');
    }
}

package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.submarkets.OpenMarketPlugin;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Compares prices, the same ones the game lists in the tooltip of a trade good. Reads only.
 * The work is spread over many frames so the game never waits for it.
 */
class Trade {
    private static final long BUDGET = 1500000L; // 1.5 ms per frame
    private static final int KEEP = 6;
    private static final int STEPS = 10; // prices move as you trade, so every deal is priced in ten steps
    private static final int DAYS = 60; // supplies the fleet keeps for itself

    private static class Offer {
        MarketAPI market;
        String name;
        String system;
        float x;
        float y;
        float price;
        float tariff;
        boolean illegal;
        double worth;
        int more; // how much this port is short of it, or has too much of it
        int count;
        String goods = "";
        final StringBuilder each = new StringBuilder();
    }

    private static class Row {
        String id;
        String name;
        int held;
        int open = -1;
        int black = -1;
        int spare; // what you could sell. Of supplies, what is left once the fleet has kept its own
        float room = 1; // how much of the hold one unit takes
        String deals = "";
        StringBuilder steps;
        int moved; // not confirmed yet: what you put on the counter to sell, or below zero what you took to buy
        int lot;
        float buy;
        float sell;
        boolean illegal;
        String icon;
        int shortBy;
        int extra;
        // cheapest and dearest among all ports in reach, after tariffs
        float sellLo = Float.MAX_VALUE;
        float sellHi;
        float buyLo = Float.MAX_VALUE;
        float buyHi;
        List<Offer> to = new ArrayList<>();
        List<Offer> from = new ArrayList<>();
    }

    private boolean off = false;
    private List<MarketAPI> markets = null;
    private List<Row> rows = null;
    private List<Offer> stops = new ArrayList<>();
    private int at = 0;
    private int priced = 0;
    private double most = 0; // the most money you had during this visit
    private int reserve = 0;
    private double counter = 0; // what the goods you took, but have not paid for, will cost
    private String bargain = "";
    private double bargainWorth = 0;
    private MarketAPI here = null;
    private long started = 0;
    private long checked = 0;
    private String key = "";
    private String out = "";
    private List<Row> done = new ArrayList<>();
    // what is on the mouse: goods you pick up leave both your hold and the shelf until you put them down
    private final Map<String, Integer> whole = new HashMap<>();
    private final Map<String, Integer> mine = new HashMap<>();
    private final Map<String, Integer> shelf = new HashMap<>(); // what lay on each shelf before you picked it up
    private int shelves = -1;
    private String last = null;
    private String hand = null;
    private boolean sure = false; // seen twice in a row, so it is on the mouse and not just passing from one side to the other
    private final Map<String, Integer> agreed = new HashMap<>(); // the hold as of the last confirmed deal
    private double purse = -1;
    private int fromHold = 0;

    /** Call often while the cargo screen is open, and with open = false otherwise. */
    void watch(boolean open) {
        look(open);
        sure = hand != null && hand.equals(last);
        last = hand;
    }

    /** The good on the mouse is what is missing from both sides of the counter. */
    private void look(boolean open) {
        SectorAPI sector = Global.getSector();
        MarketAPI m = open ? docked(sector) : null;
        if (off || m == null || sector.getPlayerFleet() == null) {
            shelves = -1;
            hand = null;
            agreed.clear();
            purse = -1;
            fromHold = 0;
            Shelf.id = "";
            return;
        }
        int n = 0;
        List<CargoAPI> all = new ArrayList<>();
        for (SubmarketAPI s : m.getSubmarketsCopy()) {
            CargoAPI c = s.getCargoNullOk();
            if (c != null) all.add(c);
        }
        n = all.size();
        CargoAPI hold = sector.getPlayerFleet().getCargo();
        // a confirmed deal changes your money. From then on, what lies where it lies is the new normal
        double now = credits(sector.getPlayerFleet());
        boolean paid = now != purse;
        purse = now;
        boolean fresh = n != shelves || paid;
        if (fresh) agreed.clear();
        shelves = n;
        hand = null;
        fromHold = 0;
        for (String id : sector.getEconomy().getAllCommodityIds()) {
            int have = Math.round(hold.getCommodityQuantity(id));
            int sum = have;
            for (CargoAPI c : all) sum += Math.round(c.getCommodityQuantity(id));
            Integer w = whole.get(id);
            if (!fresh && w != null && sum < w && hand == null) {
                hand = id;
                if (have < mine.get(id)) fromHold = w - sum;
                continue;
            }
            for (SubmarketAPI s : m.getSubmarketsCopy()) {
                CargoAPI c = s.getCargoNullOk();
                if (c != null) shelf.put(s.getSpecId() + "|" + id, Math.round(c.getCommodityQuantity(id)));
            }
            whole.put(id, sum);
            mine.put(id, have);
            if (fresh) agreed.put(id, have);
        }
    }

    /** ,"hand":{...}: where the good on your mouse sells best and costs least. */
    private String hand() {
        if (hand == null || !sure) return "";
        for (Row r : done) {
            if (!r.id.equals(hand)) continue;
            StringBuilder b = new StringBuilder(",\"hand\":{\"c\":").append(LinkScript.q(r.id)).append(",\"on\":1,\"from\":[");
            for (int i = 0; i < r.from.size(); i++) {
                Offer f = r.from.get(i);
                b.append(i == 0 ? "" : ",").append("{\"m\":").append(LinkScript.q(f.name)).append(",\"s\":").append(LinkScript.q(f.system)).append(",\"x\":").append(Math.round(f.x)).append(",\"y\":").append(Math.round(f.y));
                b.append(",\"p\":").append(r2(f.price)).append(",\"t\":").append(r2(f.tariff)).append(",\"q\":").append(f.more).append('}');
            }
            return b.append("]}").toString();
        }
        return "";
    }

    void stop() {
        off = true;
        markets = null;
        out = "";
    }

    void step() {
        if (off) return;
        SectorAPI sector = Global.getSector();
        CampaignFleetAPI fleet = sector == null ? null : sector.getPlayerFleet();
        if (fleet == null || fleet.getCargo() == null || sector.getEconomy() == null) return;
        if (markets == null) {
            long now = System.currentTimeMillis();
            MarketAPI m = docked(sector);
            if (now - checked < (m == null ? 1000 : 100)) return;
            checked = now;
            // look first: a good you have just picked up is not sold out
            if (m != null && shelves >= 0) look(true);
            CargoAPI c = fleet.getCargo();
            String k = (m == null ? "" : m.getId()) + "|" + (m == null ? "" : stock(m, "open_market", "food") + "/" + stock(m, "open_market", "supplies")) + "|" + hold(sector, c) + "|" + Math.round(purse);
            // look again when something was bought or sold, when docking or leaving, and otherwise once a minute
            if (k.equals(key) && now - started < 60000) return;
            begin(sector, fleet, m, now, k);
            return;
        }
        long end = System.nanoTime() + (here == null ? BUDGET : BUDGET * 4); // at a port the game stands still
        while (at < markets.size()) {
            compare(markets.get(at++), fleet);
            if (System.nanoTime() > end) return;
        }
        while (priced < rows.size() * 2) {
            Row r = rows.get(priced / 2);
            int part = priced++ % 2; // the open market and the black market take a turn each
            if (here != null) deal(r, fleet, part);
            else if (part == 0) bargain(r, fleet);
            if (System.nanoTime() > end) return;
        }
        finish();
    }

    static MarketAPI docked(SectorAPI sector) {
        InteractionDialogAPI d = sector.getCampaignUI() == null ? null : sector.getCampaignUI().getCurrentInteractionDialog();
        SectorEntityToken t = d == null ? null : d.getInteractionTarget();
        if (t == null || t instanceof CampaignFleetAPI) return null;
        MarketAPI m = t.getMarket();
        return m == null || m.isPlanetConditionMarketOnly() || m.getFaction() == null ? null : m;
    }

    /** What a shelf has for sale. What you hold on the mouse still counts, because it is not yours yet. */
    private int stock(MarketAPI m, String sub, String id) {
        SubmarketAPI s = m.getSubmarket(sub);
        CargoAPI c = s == null ? null : s.getCargoNullOk();
        Integer was = c != null && id.equals(hand) ? shelf.get(sub + "|" + id) : null;
        if (was != null) return was;
        return c == null ? -1 : Math.round(c.getCommodityQuantity(id));
    }

    /** What is in the hold, as the game counts it. Crew, marines and fuel are the fleet's own business. */
    private String hold(SectorAPI sector, CargoAPI c) {
        StringBuilder b = new StringBuilder();
        for (String id : sector.getEconomy().getAllCommodityIds()) {
            int n = tradable(sector, id) ? Math.round(c.getCommodityQuantity(id)) + (id.equals(hand) ? fromHold : 0) : 0; // goods on the mouse are still yours
            if (n > 0) b.append(b.length() == 0 ? "" : ",").append('[').append(LinkScript.q(id)).append(',').append(n).append(']');
        }
        return b.toString();
    }

    private static boolean tradable(SectorAPI sector, String id) {
        CommoditySpecAPI s = sector.getEconomy().getCommoditySpec(id);
        return s != null && !s.isNonEcon() && !s.isMeta() && !s.hasTag("personnel") && !crew(s) && !"fuel".equals(id) && !"crew".equals(id) && !"marines".equals(id);
    }

    /** Whatever the game handles the way it handles crew belongs to the fleet and is not cargo to trade. */
    private static boolean crew(CommoditySpecAPI s) {
        return "ui_cargo_crew".equals(s.getSoundId());
    }

    /** What this port pays for n more, on top of what already lies on the counter. The game itself forgets that until you confirm. */
    private double pays(Row r, double n) {
        return here.getDemandPrice(r.id, Math.max(0, r.moved) + n, true) - (r.moved > 0 ? here.getDemandPrice(r.id, r.moved, true) : 0);
    }

    private double asks(Row r, double n) {
        return here.getSupplyPrice(r.id, Math.max(0, -r.moved) + n, true) - (r.moved < 0 ? here.getSupplyPrice(r.id, -r.moved, true) : 0);
    }

    /** Supplies the fleet should hold on to: two months of flying, the repairs it needs now, and two battles with every ship deployed. */
    private static int reserve(CampaignFleetAPI fleet) {
        if (fleet.getFleetData() == null || fleet.getLogistics() == null) return 0;
        float day = 0;
        float battle = 0;
        for (FleetMemberAPI s : fleet.getFleetData().getMembersListCopy()) {
            if (s == null || s.isMothballed() || s.getStats() == null || s.getStats().getSuppliesPerMonth() == null) continue;
            day += s.getStats().getSuppliesPerMonth().getModifiedValue() / 30f;
            if (s.getStats().getSuppliesToRecover() != null) battle += s.getStats().getSuppliesToRecover().getModifiedValue();
        }
        return Math.round(Math.max(day, fleet.getLogistics().getTotalSuppliesPerDay()) * DAYS + battle * 2);
    }

    private static double credits(CampaignFleetAPI fleet) {
        return fleet.getCargo().getCredits() == null ? 0 : fleet.getCargo().getCredits().get();
    }

    /** What to do with one good at this port: the price in steps if you sell, and how much is worth buying, if any. */
    private void deal(Row r, CampaignFleetAPI fleet, int black) {
        if (r.spare > 0 && black == 0) {
            r.steps = new StringBuilder("[");
            for (int i = 1; i <= STEPS; i++) r.steps.append(i == 1 ? "" : ",").append(Math.round(pays(r, (double) r.spare * i / STEPS)));
            r.steps.append(']');
        }
        if (r.moved > 0) return; // you are just selling it
        double budget = credits(fleet) - counter - most * 0.25; // never the last quarter of your money
        double space = Math.max(0, fleet.getCargo().getMaxCapacity() - fleet.getCargo().getSpaceUsed()) / r.room;
        float tariff = here.getTariff() == null ? 0 : here.getTariff().getModifiedValue();
        if (black == 0 && r.illegal) return;
        int stock = black == 0 ? r.open : r.black;
        double tax = black == 0 ? 1 + tariff : 1;
        double one = asks(r, 1) * tax;
        int n = (int) Math.min(Math.min(stock, space), one > 0 ? budget / one : 0);
        if (n < 10) return;
        double best = 0;
        double paid = 0;
        double got = 0;
        int much = 0;
        Offer to = null;
        int near = Math.min(4, r.to.size());
        double[] had = new double[near];
        for (int k = 0; k < near; k++) had[k] = r.spare > 0 ? r.to.get(k).market.getDemandPrice(r.id, r.spare, true) : 0;
        for (int i = 1; i <= STEPS; i++) {
            int q = Math.max(1, (int) ((double) n * i / STEPS));
            double cost = asks(r, q) * tax;
            if (cost > budget) break;
            for (int k = 0; k < near; k++) {
                Offer f = r.to.get(k);
                // what you already carry gets sold there first, and brings the price down
                double get = (f.market.getDemandPrice(r.id, r.spare + q, true) - had[k]) * (f.illegal ? 1 : 1 - f.tariff) - fuel(fleet, f.x, f.y);
                double worth = get - cost * 1.05;
                if (worth > best) {
                    best = worth;
                    paid = cost;
                    got = get;
                    much = q;
                    to = f;
                }
            }
        }
        if (to == null || got - paid < 1000) return;
        r.deals += (r.deals.isEmpty() ? "" : ",") + "{\"b\":" + black + ",\"n\":" + much + ",\"pay\":" + Math.round(paid) + ",\"g\":" + Math.round(got - paid) + "," + place(to) + "}";
    }

    /** The one buy that pays best for a single trip, while you are out flying: where to load up and where to sell it. */
    private void bargain(Row r, CampaignFleetAPI fleet) {
        double space = Math.max(0, fleet.getCargo().getMaxCapacity() - fleet.getCargo().getSpaceUsed()) / r.room;
        double budget = credits(fleet) * 0.75;
        for (Offer s : r.from) {
            double one = s.market.getSupplyPrice(r.id, 1, true) * (1 + s.tariff);
            int n = (int) Math.min(Math.min(OpenMarketPlugin.getBaseStockpileLimit(s.market.getCommodityData(r.id)), space), one > 0 ? budget / one : 0);
            for (int half = 0; half < 3 && n >= 20; half++, n /= 2) {
                double cost = s.market.getSupplyPrice(r.id, n, true) * (1 + s.tariff);
                if (cost > budget) continue;
                for (int k = 0; k < Math.min(4, r.to.size()); k++) {
                    Offer f = r.to.get(k);
                    if (f.market == s.market || f.illegal) continue;
                    double way = fuel(fleet, s.x, s.y) / Math.max(1, perLy(fleet)) + Math.hypot(f.x - s.x, f.y - s.y) / 2000.0;
                    double gain = f.market.getDemandPrice(r.id, n, true) * (1 - f.tariff) - cost - fuel(fleet, s.x, s.y) - Math.hypot(f.x - s.x, f.y - s.y) / 2000.0 * perLy(fleet);
                    if (gain < 20000 || gain < cost * 0.05 || gain * near(way) <= bargainWorth) continue;
                    bargainWorth = gain * near(way);
                    bargain = ",\"get\":{\"c\":" + LinkScript.q(r.id) + ",\"n\":" + LinkScript.q(r.name) + ",\"ic\":" + LinkScript.q(r.icon) + ",\"k\":" + n + ",\"pay\":" + Math.round(cost) + ",\"g\":" + Math.round(gain) + ",\"at\":{" + place(s) + "},\"to\":{" + place(f) + "}}";
                }
            }
        }
    }

    /** Your time counts too: every light-year takes one percent off, but never more than half. */
    private static double near(double ly) {
        return Math.max(0.5, 1 - ly * 0.01);
    }

    private static double perLy(CampaignFleetAPI fleet) {
        return fleet.getLogistics() == null ? 0 : fleet.getLogistics().getFuelCostPerLightYear() * 25.0;
    }

    private static double fuel(CampaignFleetAPI fleet, float x, float y) {
        Vector2f o = fleet.getLocationInHyperspace();
        return o == null ? 0 : Math.hypot(x - o.x, y - o.y) / 2000.0 * perLy(fleet);
    }

    private static String place(Offer f) {
        return "\"m\":" + LinkScript.q(f.name) + ",\"s\":" + LinkScript.q(f.system) + ",\"x\":" + Math.round(f.x) + ",\"y\":" + Math.round(f.y) + (f.illegal ? ",\"i\":1" : "");
    }

    private void begin(SectorAPI sector, CampaignFleetAPI fleet, MarketAPI m, long now, String k) {
        started = now;
        key = k;
        if (m != here) {
            out = "";
            most = 0;
        }
        most = Math.max(most, credits(fleet));
        priced = 0;
        bargain = "";
        bargainWorth = 0;
        reserve = reserve(fleet);
        counter = 0;
        here = m;
        at = 0;
        rows = new ArrayList<>();
        stops = new ArrayList<>();
        if (sector.getIntelManager() == null || !sector.getIntelManager().isPlayerInRangeOfCommRelay()) {
            markets = null;
            out = ",\"trade\":{\"at\":" + LinkScript.q(m == null ? "" : m.getId()) + ",\"relay\":0}";
            return;
        }
        CargoAPI c = fleet.getCargo();
        int space = Math.max(0, Math.round(c.getMaxCapacity() - c.getSpaceUsed()));
        for (String id : sector.getEconomy().getAllCommodityIds()) {
            if (!tradable(sector, id)) continue;
            Row r = new Row();
            r.id = id;
            r.name = sector.getEconomy().getCommoditySpec(id).getName();
            r.icon = sector.getEconomy().getCommoditySpec(id).getIconName();
            r.held = Math.round(c.getCommodityQuantity(id)) + (id.equals(hand) ? fromHold : 0);
            r.room = Math.max(0.01f, sector.getEconomy().getCommoditySpec(id).getCargoSpace());
            r.spare = "supplies".equals(id) ? Math.max(0, r.held - reserve) : r.held;
            if ("supplies".equals(id) && r.spare < 100) r.spare = 0; // not worth a sale
            if (m == null && r.spare < 1 && space < 200) continue;
            if (m != null) {
                if (m.getCommodityData(id) == null) continue;
                r.open = stock(m, "open_market", id);
                r.black = stock(m, "black_market", id);
                r.illegal = m.getFaction().isIllegal(id);
                int most = Math.max(r.open, r.black);
                r.shortBy = m.getCommodityData(id).getDeficitQuantity();
                r.extra = m.getCommodityData(id).getExcessQuantity();
                Integer was = agreed.get(id);
                r.moved = was == null ? 0 : was - r.held;
                if (r.moved < 0) counter += m.getSupplyPrice(id, -r.moved, true) * (1 + (m.getTariff() == null ? 0 : m.getTariff().getModifiedValue()));
                r.lot = r.spare > 0 ? r.spare : // nothing to sell, so price what you could buy
                        Math.max(1, Math.min(most < 0 ? 500 : most, Math.min(space < 1 ? 500 : space, 5000)));
                r.buy = (float) (asks(r, r.lot) / r.lot);
                r.sell = (float) (pays(r, r.lot) / r.lot);
            } else r.lot = r.spare > 0 ? r.spare : Math.max(1, Math.min(space, 2000));
            rows.add(r);
        }
        markets = rows.isEmpty() ? new ArrayList<MarketAPI>() : sector.getEconomy().getMarketsCopy();
    }

    private void compare(MarketAPI m, CampaignFleetAPI fleet) {
        if (m == null || m == here || m.isHidden() || m.isPlayerOwned() || m.getFaction() == null || m.getContainingLocation() == null) return;
        if (m.getFaction().getRelToPlayer() != null && m.getFaction().getRelToPlayer().getRel() <= -0.5f) return; // they would not let you dock
        if (!m.hasSubmarket("open_market")) return;
        Vector2f v = m.getLocationInHyperspace();
        Vector2f o = fleet.getLocationInHyperspace();
        if (v == null || o == null) return;
        double ly = Math.hypot(v.x - o.x, v.y - o.y) / 2000.0;
        double fuel = fleet.getLogistics() == null ? 0 : fleet.getLogistics().getFuelCostPerLightYear() * 25.0 * ly;
        // what one stop would pay for everything in the hold it takes legally
        Offer all = new Offer();
        for (Row r : rows) {
            if (m.getCommodityData(r.id) == null) continue;
            Offer f = new Offer();
            f.market = m;
            f.price = m.getDemandPrice(r.id, r.lot, true) / r.lot;
            f.illegal = m.getFaction().isIllegal(r.id);
            f.tariff = m.getTariff() == null ? 0 : m.getTariff().getModifiedValue();
            f.more = m.getCommodityData(r.id).getDeficitQuantity();
            if (!f.illegal) {
                float each = f.price * (1 - f.tariff);
                r.sellLo = Math.min(r.sellLo, each);
                r.sellHi = Math.max(r.sellHi, each);
            }
            if (r.spare > 0 && !f.illegal) {
                all.worth += f.price * (1 - f.tariff) * r.spare;
                all.count++;
                all.each.append(all.each.length() == 0 ? "" : ",").append(LinkScript.q(r.id)).append(':').append(r2(f.price * (1 - f.tariff)));
                all.goods += (all.goods.isEmpty() ? "" : ", ") + r.name;
            }
            if (!f.illegal && m.getCommodityData(r.id).getAvailable() > 0) {
                Offer g = new Offer();
                g.market = m;
                g.price = m.getSupplyPrice(r.id, r.lot, true) / r.lot;
                g.tariff = f.tariff;
                g.worth = g.price * (1 + g.tariff) + fuel / r.lot;
                g.more = m.getCommodityData(r.id).getExcessQuantity();
                if (g.price > 0) {
                    r.buyLo = Math.min(r.buyLo, g.price * (1 + g.tariff));
                    r.buyHi = Math.max(r.buyHi, g.price * (1 + g.tariff));
                }
                if (g.price > 0 && (r.from.size() < 5 || g.worth < r.from.get(4).worth)) {
                    g.name = m.getName();
                    g.system = m.getContainingLocation().isHyperspace() ? "hyperspace" : m.getContainingLocation().getName();
                    g.x = v.x;
                    g.y = v.y;
                    int i = 0;
                    while (i < r.from.size() && r.from.get(i).worth <= g.worth) i++;
                    r.from.add(i, g);
                    if (r.from.size() > 5) r.from.remove(5);
                }
            }
            if (f.illegal && !m.hasSubmarket("black_market")) continue;
            f.worth = f.price * (f.illegal ? 1 : 1 - f.tariff) * r.lot - fuel;
            if (r.to.size() >= KEEP && f.worth <= r.to.get(r.to.size() - 1).worth) continue;
            f.name = m.getName();
            f.system = m.getContainingLocation().isHyperspace() ? "hyperspace" : m.getContainingLocation().getName();
            f.x = v.x;
            f.y = v.y;
            r.to.add(f);
            Collections.sort(r.to, new Comparator<Offer>() {
                @Override
                public int compare(Offer a, Offer b) {
                    return Double.compare(b.worth, a.worth);
                }
            });
            if (r.to.size() > KEEP) r.to.remove(KEEP);
        }
        if (all.count == 0) return;
        all.market = m;
        all.price = (float) all.worth;
        all.worth = (all.worth - fuel) * near(ly); // money first, but a long way round has to be worth it
        all.name = m.getName();
        all.system = m.getContainingLocation().isHyperspace() ? "hyperspace" : m.getContainingLocation().getName();
        all.x = v.x;
        all.y = v.y;
        int i = 0;
        while (i < stops.size() && stops.get(i).worth >= all.worth) i++;
        stops.add(i, all);
        if (stops.size() > 3) stops.remove(3);
    }

    private void finish() {
        StringBuilder b = new StringBuilder(",\"trade\":{\"relay\":1,\"at\":").append(LinkScript.q(here == null ? "" : here.getId()));
        if (here != null) {
            b.append(",\"tar\":").append(r2(here.getTariff() == null ? 0 : here.getTariff().getModifiedValue()));
            b.append(",\"open\":").append(here.hasSubmarket("open_market") ? 1 : 0).append(",\"black\":").append(here.hasSubmarket("black_market") ? 1 : 0);
        }
        b.append(",\"rows\":[");
        boolean first = true;
        for (Row r : rows) {
            if (r.to.isEmpty() && r.held < 1 || here == null && r.held < 1) continue;
            if (!first) b.append(',');
            first = false;
            b.append("{\"c\":").append(LinkScript.q(r.id)).append(",\"n\":").append(LinkScript.q(r.name)).append(",\"h\":").append(r.held).append(",\"u\":").append(r.spare);
            if (r.steps != null) b.append(",\"sc\":").append(r.steps);
            if (!r.deals.isEmpty()) b.append(",\"by\":[").append(r.deals).append(']');
            b.append(",\"o\":").append(r.open).append(",\"b\":").append(r.black).append(",\"l\":").append(r.lot);
            b.append(",\"bp\":").append(r2(r.buy)).append(",\"sp\":").append(r2(r.sell));
            if (r.illegal) b.append(",\"i\":1");
            if (r.shortBy > 0) b.append(",\"sh\":").append(r.shortBy);
            if (r.extra > 0) b.append(",\"ex\":").append(r.extra);
            b.append(",\"ic\":").append(LinkScript.q(r.icon));
            if (r.sellHi > 0) b.append(",\"sr\":[").append(r2(r.sellLo)).append(',').append(r2(r.sellHi)).append(']');
            if (r.buyHi > 0) b.append(",\"br\":[").append(r2(r.buyLo)).append(',').append(r2(r.buyHi)).append(']');
            b.append(",\"to\":[");
            for (int i = 0; i < r.to.size(); i++) {
                Offer f = r.to.get(i);
                b.append(i == 0 ? "" : ",").append("{\"m\":").append(LinkScript.q(f.name)).append(",\"s\":").append(LinkScript.q(f.system));
                b.append(",\"x\":").append(Math.round(f.x)).append(",\"y\":").append(Math.round(f.y));
                b.append(",\"p\":").append(r2(f.price)).append(",\"t\":").append(r2(f.tariff));
                if (f.more > 0) b.append(",\"q\":").append(f.more);
                if (f.illegal) b.append(",\"i\":1");
                b.append('}');
            }
            b.append("]}");
        }
        b.append("],\"stop\":[");
        for (int i = 0; i < stops.size(); i++) {
            Offer f = stops.get(i);
            b.append(i == 0 ? "" : ",").append("{\"m\":").append(LinkScript.q(f.name)).append(",\"s\":").append(LinkScript.q(f.system));
            b.append(",\"x\":").append(Math.round(f.x)).append(",\"y\":").append(Math.round(f.y)).append(",\"g\":").append(Math.round(f.price)).append(",\"k\":").append(f.count).append(",\"w\":").append(LinkScript.q(f.goods)).append(",\"v\":{").append(f.each).append('}');
            if (here != null) {
                b.append(",\"d\":{");
                boolean one = true;
                for (Row r : rows) {
                    if (r.spare < 1 || f.market.getFaction().isIllegal(r.id) || f.market.getCommodityData(r.id) == null) continue;
                    float keep = 1 - (f.market.getTariff() == null ? 0 : f.market.getTariff().getModifiedValue());
                    b.append(one ? "" : ",").append(LinkScript.q(r.id)).append(":[");
                    one = false;
                    for (int j = 1; j <= STEPS; j++) b.append(j == 1 ? "" : ",").append(Math.round(f.market.getDemandPrice(r.id, (double) r.spare * j / STEPS, true) * keep));
                    b.append(']');
                }
                b.append('}');
            }
            b.append('}');
        }
        out = b.append(']').append(bargain).append(",\"own\":").append(reserve).append('}').toString();
        done = rows;
        markets = null;
    }

    private static double r2(double v) {
        return Double.isNaN(v) || Double.isInfinite(v) ? 0 : Math.round(v * 100) / 100.0;
    }

    /** Prices are only sent while they fit where the player is. The hold and the wallet are always sent. */
    String json(String dockedAt) {
        SectorAPI sector = Global.getSector();
        CampaignFleetAPI fleet = sector == null ? null : sector.getPlayerFleet();
        if (off || fleet == null || fleet.getCargo() == null || sector.getEconomy() == null) return "";
        CargoAPI c = fleet.getCargo();
        StringBuilder b = new StringBuilder(",\"hold\":[").append(hold(sector, c)).append(']');
        if (c.getCredits() != null) b.append(",\"cr\":").append(Math.round((double) c.getCredits().get()));
        b.append(",\"space\":").append(Math.max(0, Math.round(c.getMaxCapacity() - c.getSpaceUsed())));
        MarketAPI m = docked(sector);
        if (m == here) b.append(out).append(hand());
        if (m != null && !Shelf.id.isEmpty()) b.append(",\"shelf\":").append(LinkScript.q(Shelf.id));
        return b.toString();
    }
}

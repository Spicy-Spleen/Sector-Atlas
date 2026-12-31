package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.ui.PositionAPI;
import com.fs.starfarer.api.ui.UIComponentAPI;
import com.fs.starfarer.campaign.fleet.FleetMember;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Looks at what the game's own windows show: the item on your mouse, and the ships you may recover. Reads only. */
class Ui {
    private static final Map<String, Object> KNOWN = new HashMap<>();
    private static MethodHandle find = null;
    private static MethodHandle run = null;
    private static boolean noHand = false;
    private static boolean noShips = false;

    /** The ships in the game's recovery window, or null while it is closed. */
    static List<FleetMemberAPI> pool = null;
    /** The one under your mouse, else the last one that was, else the only one. */
    static FleetMemberAPI pointed = null;

    /** Calls a method by its name. Nothing comes back if this kind of window has no such method. */
    static Object call(Object on, String name, Object... with) throws Throwable {
        if (on == null) return null;
        Class<?>[] kind = with.length == 0 ? new Class<?>[0] : new Class<?>[]{FleetMember.class};
        String key = on.getClass().getName() + "." + name + with.length;
        Object method = KNOWN.get(key);
        if (method == null) {
            if (KNOWN.containsKey(key)) return null;
            if (find == null) {
                MethodHandles.Lookup l = MethodHandles.lookup();
                Class<?> c = Class.forName("java.lang.reflect.Method", false, Class.class.getClassLoader());
                run = l.findVirtual(c, "invoke", MethodType.methodType(Object.class, Object.class, Object[].class)).asFixedArity();
                find = l.findVirtual(Class.class, "getMethod", MethodType.methodType(c, String.class, Class[].class)).asFixedArity();
            }
            try {
                method = find.invoke(on.getClass(), name, kind);
            } catch (NoSuchMethodException e) {
                method = null;
            }
            KNOWN.put(key, method);
            if (method == null) return null;
        }
        return run.invoke(method, on, with);
    }

    /** Everything inside a window, a few layers deep. */
    private static void inside(Object root, int deep, List<Object> out) throws Throwable {
        Object kids = root == null || deep < 1 ? null : call(root, "getChildrenCopy");
        if (!(kids instanceof List)) return;
        for (Object k : (List<?>) kids) {
            if (k == null || out.size() > 600) continue;
            out.add(k);
            inside(k, deep - 1, out);
        }
    }

    /** The stack on your mouse in a shop, your hold or a loot window. An empty array if a window is open and your hand is empty, null if this cannot tell. */
    static CargoStackAPI[] hand(SectorAPI sector) {
        if (noHand) return null;
        try {
            CampaignUIAPI ui = sector.getCampaignUI();
            InteractionDialogAPI d = ui == null ? null : ui.getCurrentInteractionDialog();
            Object core = d != null ? call(d, "getCoreUI") : call(ui, "getCore");
            if (core == null) return null;
            Object h = call(call(core, "getCurrentTab"), "getTransferHandler");
            if (h == null && d != null) {
                List<Object> all = new ArrayList<>();
                inside(core, 2, all);
                for (Object o : all) if ((h = call(o, "getTransferHandler")) != null) break;
            }
            if (h == null) return null;
            Object s = call(h, "getPickedUpStack");
            return s instanceof CargoStackAPI && !((CargoStackAPI) s).isNull() ? new CargoStackAPI[]{(CargoStackAPI) s} : new CargoStackAPI[0];
        } catch (Throwable t) {
            noHand = true; // then it works as it did before
            Global.getLogger(Ui.class).warn("Sector Atlas Link cannot see what you are holding", t);
            return null;
        }
    }

    /** Looks for the window where you pick the ships to recover, after a battle or at a derelict. */
    static void ships(SectorAPI sector) {
        if (noShips) return;
        try {
            CampaignUIAPI ui = sector.getCampaignUI();
            InteractionDialogAPI d = ui == null ? null : ui.getCurrentInteractionDialog();
            Object window = null;
            if (d != null) {
                for (Object root : new Object[]{call(ui, "getScreenPanel"), call(ui, "getDialogParent"), call(d, "getDialogParent"), d}) {
                    List<Object> all = new ArrayList<>();
                    inside(root, 1, all);
                    for (Object o : all) if (o.getClass().getSimpleName().endsWith("RecoveryDialog")) window = o;
                    if (window != null) break;
                }
            }
            if (window == null) {
                pool = null;
                pointed = null;
                return;
            }
            float mx = Global.getSettings().getMouseX();
            float my = Global.getSettings().getMouseY();
            if (mx > Global.getSettings().getScreenWidth() || my > Global.getSettings().getScreenHeight()) { // some versions count real pixels
                float k = Math.max(0.1f, Global.getSettings().getScreenScaleMult());
                mx /= k;
                my /= k;
            }
            List<Object> all = new ArrayList<>();
            inside(window, 4, all);
            List<FleetMemberAPI> ships = new ArrayList<>();
            FleetMemberAPI under = null;
            for (Object o : all) {
                Object l = call(o, "getMembers");
                if (!(l instanceof List)) continue;
                for (Object m : (List<?>) l) {
                    if (!(m instanceof FleetMemberAPI) || ships.contains(m)) continue;
                    ships.add((FleetMemberAPI) m);
                    Object at = m instanceof FleetMember ? call(o, "getIconForMember", m) : null;
                    if (!(at instanceof UIComponentAPI) && m instanceof FleetMember) at = call(o, "getButtonForMember", m);
                    PositionAPI p = at instanceof UIComponentAPI ? ((UIComponentAPI) at).getPosition() : null;
                    if (p != null && mx >= p.getX() && mx <= p.getX() + p.getWidth() && my >= p.getY() && my <= p.getY() + p.getHeight()) under = (FleetMemberAPI) m;
                }
            }
            pool = ships;
            if (under != null) pointed = under;
            else if (ships.size() == 1) pointed = ships.get(0);
            else if (pointed != null && !ships.contains(pointed)) pointed = null;
        } catch (Throwable t) {
            noShips = true;
            pool = null;
            pointed = null;
            Global.getLogger(Ui.class).warn("Sector Atlas Link cannot see the ships you may recover", t);
        }
    }
}

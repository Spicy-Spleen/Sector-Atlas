package sectoratlas;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.characters.PersonAPI;
import com.fs.starfarer.api.impl.campaign.intel.bar.BarEventDialogPlugin;
import com.fs.starfarer.api.impl.campaign.intel.bar.PortsideBarData;
import com.fs.starfarer.api.impl.campaign.intel.bar.PortsideBarEvent;
import com.fs.starfarer.api.impl.campaign.intel.bar.events.BaseBarEventWithPerson;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Which of the older kind of bar offers is open: historian, deliveries and most that mods add. Reads only. */
class Peek {
    private static boolean off = false;
    private static boolean faceOff = false;
    private static Object field = null;
    private static MethodHandle get = null;

    /** The face the game is showing for an offer that keeps its person to itself, as several mods do. */
    static PersonAPI face(Object event, InteractionDialogAPI d) {
        if (faceOff) return null;
        try {
            MethodHandles.Lookup l = MethodHandles.lookup();
            ClassLoader boot = Class.class.getClassLoader();
            Class<?> f = Class.forName("java.lang.reflect.Field", false, boot);
            Class<?> many = Class.forName("[Ljava.lang.reflect.Field;", false, boot);
            MethodHandle type = l.findVirtual(f, "getType", MethodType.methodType(Class.class));
            MethodHandle open = l.findVirtual(f, "setAccessible", MethodType.methodType(void.class, boolean.class));
            MethodHandle value = l.findVirtual(f, "get", MethodType.methodType(Object.class, Object.class));
            for (Class<?> c = event.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Object x : (Object[]) l.findVirtual(Class.class, "getDeclaredFields", MethodType.methodType(many)).invoke(c)) {
                    if (!PersonAPI.class.isAssignableFrom((Class<?>) type.invoke(x))) continue;
                    open.invoke(x, true);
                    PersonAPI p = (PersonAPI) value.invoke(x, event);
                    if (p != null && d.getVisualPanel().isShowingPersonInfo(p)) return p;
                }
            }
        } catch (Throwable t) {
            faceOff = true;
            Global.getLogger(Peek.class).warn("Sector Atlas Link cannot see who is behind some bar offers", t);
        }
        return null;
    }

    static PortsideBarEvent event(InteractionDialogAPI d) {
        InteractionDialogPlugin p = d.getPlugin();
        if (!(p instanceof BarEventDialogPlugin)) return null;
        if (!off) {
            try {
                if (field == null) {
                    Class<?> f = Class.forName("java.lang.reflect.Field", false, Class.class.getClassLoader());
                    MethodHandles.Lookup l = MethodHandles.lookup();
                    field = l.findVirtual(Class.class, "getDeclaredField", MethodType.methodType(f, String.class)).invoke(BarEventDialogPlugin.class, "event");
                    l.findVirtual(f, "setAccessible", MethodType.methodType(void.class, boolean.class)).invoke(field, true);
                    get = l.findVirtual(f, "get", MethodType.methodType(Object.class, Object.class));
                }
                return (PortsideBarEvent) get.invoke(field, (Object) p);
            } catch (Throwable t) {
                off = true;
                Global.getLogger(Peek.class).warn("Sector Atlas Link goes by the face on screen to see which bar offer is open", t);
            }
        }
        // the other way: whose face is the game showing
        for (PortsideBarEvent e : PortsideBarData.getInstance().getEvents()) {
            if (e instanceof BaseBarEventWithPerson && ((BaseBarEventWithPerson) e).getPerson() != null && d.getVisualPanel().isShowingPersonInfo(((BaseBarEventWithPerson) e).getPerson())) return e;
        }
        return null;
    }
}

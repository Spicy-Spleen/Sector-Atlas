package sectoratlas;

import com.fs.graphics.util.Fader;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.campaign.CampaignUIPersistentData;
import org.lwjgl.util.vector.Vector2f;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Which of the game's big screens is open right now, and which part of the sector map is in view. Reads only. */
class Screens {
    private boolean noFader = false;
    private boolean noMap = false;
    private Class<?> known = null;
    private MethodHandle fader = null;

    /** The tab in front. At a port the game still names the last tab after you close it, so see if the port's own text is back. */
    CoreUITabId tab(SectorAPI sector) {
        CampaignUIAPI ui = sector.getCampaignUI();
        CoreUITabId tab = ui == null ? null : ui.getCurrentCoreTab();
        if (tab == null) return null;
        InteractionDialogAPI d = ui.getCurrentInteractionDialog();
        return d == null || covered(d.getTextPanel()) ? tab : null;
    }

    /** The game fades a port's text out while a big screen covers it, and back in the moment that screen closes. */
    private boolean covered(Object text) {
        if (noFader || text == null) return true;
        try {
            if (known != text.getClass()) {
                known = text.getClass();
                fader = MethodHandles.publicLookup().findVirtual(known, "getFader", MethodType.methodType(Fader.class)).asType(MethodType.methodType(Fader.class, Object.class));
            }
            Fader f = (Fader) fader.invokeExact(text);
            return f == null || f.isFadingOut() || f.isFadedOut();
        } catch (Throwable t) {
            noFader = true; // then it works as it did before
            Global.getLogger(Screens.class).warn("Sector Atlas Link cannot tell when a port's screens close", t);
            return true;
        }
    }

    /** ,"map":[x,y,width,height,mouse x,mouse y] in map units, while the sector map is open, or ,"msys":"name" while it shows one system. */
    String map(SectorAPI sector) {
        if (noMap) return "";
        try {
            CampaignUIPersistentData d = (CampaignUIPersistentData) sector.getUIData();
            // the map screen notes every frame which place it is showing
            LocationAPI at = d.getCampaignMapLocation();
            if (at != null && !at.isHyperspace()) return ",\"msys\":" + LinkScript.q(at.getName());
            Vector2f c = d.getHyperMapCoordinates();
            float z = d.getHyperMapZoom();
            if (at == null || !d.isHyperMapCoordinatesValid() || c == null || !(z > 0)) return "";
            float k = 0.0375f / z; // screen points per map unit
            float w = Global.getSettings().getScreenWidth();
            float t = Global.getSettings().getScreenHeight();
            float scale = Math.max(0.1f, Global.getSettings().getScreenScaleMult());
            float mx = Global.getSettings().getMouseX();
            float my = Global.getSettings().getMouseY();
            if (mx > w || my > t) { // some versions count real pixels
                mx /= scale;
                my /= scale;
            }
            float x = -c.x / k;
            float y = -c.y / k;
            return ",\"map\":[" + Math.round(x) + "," + Math.round(y) + "," + Math.round((w - 30) / k) + "," + Math.round((t - 70) / k)
                    + "," + Math.round(x + (mx - w / 2) / k) + "," + Math.round(y + (my - t / 2 - 14) / k) + "]";
        } catch (Throwable t) {
            noMap = true; // then the whole sector is shown
            Global.getLogger(Screens.class).warn("Sector Atlas Link cannot follow the sector map", t);
            return "";
        }
    }
}

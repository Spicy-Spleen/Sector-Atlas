package sectoratlas;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;

public class LinkPlugin extends BaseModPlugin {
    private static Kills kills = null;

    @Override
    public void onGameLoad(boolean newGame) {
        // transient: the game never writes this into a save
        Global.getSector().removeTransientScriptsOfClass(LinkScript.class);
        Global.getSector().addTransientScript(new LinkScript());
        if (kills != null) Global.getSector().removeListener(kills);
        kills = new Kills();
        Kills.load();
        Global.getSector().addTransientListener(kills);
        Shelf.id = "";
        if (Global.getSector().getListenerManager() != null) Global.getSector().getListenerManager().addListener(new Shelf(), true); // true: not part of the save
    }
}

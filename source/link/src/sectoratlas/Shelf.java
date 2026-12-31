package sectoratlas;

import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.listeners.SubmarketInteractionListener;

/** Remembers which market tab the player has open: open market, black market, military or storage. Never saved. */
class Shelf implements SubmarketInteractionListener {
    static String id = "";

    @Override
    public void reportPlayerOpenedSubmarket(SubmarketAPI submarket, SubmarketInteractionType type) {
        id = submarket == null || submarket.getSpecId() == null ? "" : submarket.getSpecId();
    }
}

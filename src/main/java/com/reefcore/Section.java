package com.reefcore;

public enum Section {
    COMBAT("Combat", "Trackers for fighting", 0xFFFF5C7A),
    GEAR("Gear", "Armor, items and effects", 0xFFFFB02E),
    HUD("HUD", "Live stats on screen", 0xFF3DA5FF),
    UTILITY("Utility", "Quality of life", 0xFF2ED47A),
    MUSIC("Music", "Spotify on your HUD", 0xFF1DB954),
    TRACKER("Tracker", "Gamble wins, losses and profit", 0xFFFFD166),
    EVENTS("Giveaways", "Pay to enter, random winner", 0xFFFF8FAB),
    AUCTION("Auctions", "Highest payer wins", 0xFFFFA94D),
    BUILD("Build", "Placement helpers", 0xFF8BD450),
    LOOK("Look", "Sky, weather and screen filters", 0xFF7DD3FC),
    VISUALS("Visuals", "Graphics and performance", 0xFF9B7BFF),
    SKY("Sky", "Change the menu backdrop", 0xFF5CD6FF),
    PACKS("Packs", "Turn resource packs on and off", 0xFFFF8A65),
    STYLE("Style", "Colours and HUD look", 0xFFC792EA);

    public final String title, subtitle;
    public final int color;

    Section(String title, String subtitle, int color) {
        this.title = title; this.subtitle = subtitle; this.color = color;
    }

    /** Pages that list modules as tiles (the rest are settings pages). */
    public boolean hasModules() { return ordinal() <= UTILITY.ordinal(); }
}

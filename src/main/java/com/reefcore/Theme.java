package com.reefcore;

public final class Theme {
    public static final int[] ACCENTS = { 0xFF9B5CFF, 0xFFFF4FD8, 0xFF5C8CFF, 0xFF2ED4B0, 0xFFFFB02E };
    public static final String[] ACCENT_NAMES = { "Galaxy", "Nebula", "Azure", "Mint", "Amber" };
    public static final int TEXT = 0xFFF3EEFF;
    public static final int DIM  = 0xFFB3A6D6;

    public static int accentIndex = 0;
    public static int opacity = 150;      // HUD panel background alpha, 30..255
    public static boolean shadow = true;  // text shadow on HUD text
    public static int skyIndex = 8;       // menu backdrop
    public static float hudScale = 1f;    // size of every HUD panel (0.5 - 2.0)
    public static boolean smoothFont = true;

    private Theme() {}

    public static int accent() { return ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, accentIndex))]; }
    public static int panelBg() { return (opacity << 24) | 0x140A28; }
}

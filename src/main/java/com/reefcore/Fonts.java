package com.reefcore;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;

/**
 * Smooth text. Uses the bundled TrueType font (assets/reefclient/font/ui.ttf) when "Smooth font" is on,
 * and falls back to Minecraft's normal font if it can't be loaded.
 */
public final class Fonts {
    private static Style fontStyle;
    private static boolean tried;

    private Fonts() {}

    /** The style that selects our font, built once from a tiny piece of text JSON. */
    private static Style style() {
        if (!Theme.smoothFont) return Style.EMPTY;
        if (!tried) {
            tried = true;
            try {
                JsonObject o = new JsonObject();
                o.addProperty("text", "");
                o.addProperty("font", "reefclient:ui");
                Component t = ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, o).result().orElse(null);
                if (t != null) fontStyle = t.getStyle();
            } catch (Throwable ignored) {}
        }
        return fontStyle == null ? Style.EMPTY : fontStyle;
    }

    public static Component of(String s) { return Component.literal(s).setStyle(style()); }

    public static Component bold(String s) { return Component.literal(s).setStyle(style().withBold(true)); }

    public static int width(Font tr, String s) { return tr.width(of(s)); }

    public static int boldWidth(Font tr, String s) { return tr.width(bold(s)); }

    public static void draw(GuiGraphics c, Font tr, String s, int x, int y, int color, boolean shadow) {
        c.drawString(tr, of(s), x, y, color, shadow);
    }

    public static void drawBold(GuiGraphics c, Font tr, String s, int x, int y, int color, boolean shadow) {
        c.drawString(tr, bold(s), x, y, color, shadow);
    }

    public static void centered(GuiGraphics c, Font tr, String s, int cx, int y, int color, boolean shadow) {
        draw(c, tr, s, cx - width(tr, s) / 2, y, color, shadow);
    }

    /** Shortens s with ".." so it fits in maxW pixels. */
    public static String trim(Font tr, String s, int maxW) {
        if (width(tr, s) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && width(tr, t + "..") > maxW) t = t.substring(0, t.length() - 1);
        return t + "..";
    }
}

package com.reefcore;

import net.minecraft.client.gui.GuiGraphics;

public final class Gfx {
    private Gfx() {}

    // ---------- colour helpers ----------
    public static int argb(int a, int rgb) { return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF); }

    public static int lerp(int c0, int c1, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = (int) (((c0 >>> 24) & 255) * (1 - t) + ((c1 >>> 24) & 255) * t);
        int r = (int) (((c0 >> 16) & 255) * (1 - t) + ((c1 >> 16) & 255) * t);
        int g = (int) (((c0 >> 8) & 255) * (1 - t) + ((c1 >> 8) & 255) * t);
        int b = (int) ((c0 & 255) * (1 - t) + (c1 & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Mix a colour toward white (amount 0..1), keeping its alpha. */
    public static int lighten(int color, float amount) {
        return lerp(color, (color & 0xFF000000) | 0xFFFFFF, amount);
    }

    public static int darken(int color, float amount) {
        return lerp(color, (color & 0xFF000000), amount);
    }

    // ---------- shapes ----------

    /** Fast rounded rectangle (stair-stepped corners). Used for big soft glows. */
    public static void rrectFast(GuiGraphics c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        c.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            c.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
    }

    /** One edge row of a rounded gradient/solid shape, with anti-aliased end pixels. */
    private static void edgeRow(GuiGraphics c, int x, int w, int py, int inset, double cov, int color) {
        int a = (color >>> 24) & 255;
        int rgb = color & 0xFFFFFF;
        int sx = inset + 1;
        if (w - 2 * sx > 0) c.fill(x + sx, py, x + w - sx, py + 1, color);
        int ca = (int) (a * cov);
        if (ca > 0) {
            int pc = (ca << 24) | rgb;
            c.fill(x + inset, py, x + inset + 1, py + 1, pc);
            c.fill(x + w - inset - 1, py, x + w - inset, py + 1, pc);
        }
    }

    /** Smooth rounded rectangle: corner pixels are blended so the edge isn't jagged. */
    public static void rrect(GuiGraphics c, int x, int y, int w, int h, int r, int color) {
        rrectGrad(c, x, y, w, h, r, color, color);
    }

    /** Rounded rectangle with a vertical gradient from top colour to bottom colour. */
    public static void rrectGrad(GuiGraphics c, int x, int y, int w, int h, int r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        boolean flat = top == bottom;
        for (int j = 0; j < h; j++) {
            int col = flat ? top : lerp(top, bottom, h <= 1 ? 0f : j / (float) (h - 1));
            int i = j < r ? j : (j >= h - r ? h - 1 - j : -1);
            if (i < 0) {
                c.fill(x, y + j, x + w, y + j + 1, col);
            } else {
                double dy = r - i - 0.5;
                double xe = r - Math.sqrt(Math.max(0, (double) r * r - dy * dy));
                int xi = (int) Math.floor(xe);
                edgeRow(c, x, w, y + j, xi, 1.0 - (xe - xi), col);
            }
        }
    }

    /** Soft drop shadow under a rounded rectangle. */
    public static void shadow(GuiGraphics c, int x, int y, int w, int h, int r, int strength) {
        for (int k = 4; k >= 1; k--) {
            rrect(c, x - k, y - k + 3, w + 2 * k, h + 2 * k, r + k, argb(strength / (k + 1), 0x000000));
        }
    }

    /** Coloured glow around a rounded rectangle. */
    public static void glow(GuiGraphics c, int x, int y, int w, int h, int r, int rgb, int strength) {
        for (int k = 3; k >= 1; k--) {
            rrect(c, x - k, y - k, w + 2 * k, h + 2 * k, r + k, argb(strength / (k + 1), rgb));
        }
    }

    /** A HUD panel: soft shadow, gradient body, glass highlight and an accent bar. With bg=false nothing is drawn. */
    public static void panel(GuiGraphics c, int x, int y, int w, int h, int accent, boolean bg) {
        if (!bg) return;
        int a = Theme.opacity;
        rrect(c, x - 1, y, w + 2, h + 2, 5, argb(a / 4, 0x000000));
        rrectGrad(c, x, y, w, h, 4, argb(a, 0x24154E), argb(a, 0x0E0720));
        c.fill(x + 4, y + 1, x + w - 4, y + 2, 0x22FFFFFF);
        rrect(c, x + 1, y + 3, 4, h - 6, 2, argb(0x38, accent));
        rrect(c, x + 2, y + 3, 2, h - 6, 1, accent);
    }

    public static void panel(GuiGraphics c, int x, int y, int w, int h, int accent) { panel(c, x, y, w, h, accent, true); }

    /** "Attack Cooldown" -> "AC" */
    public static String initials(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.split("[ /]+")) {
            if (w.isEmpty()) continue;
            char ch = w.charAt(0);
            if (Character.isLetterOrDigit(ch)) sb.append(Character.toUpperCase(ch));
            if (sb.length() >= 2) break;
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }
}

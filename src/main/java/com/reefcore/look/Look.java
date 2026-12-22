package com.reefcore.look;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import java.util.Random;

/**
 * Visual extras that only change what YOU see: the time of day and weather on your screen, floating atmosphere
 * particles, and a screen filter (tint, vignette, cinematic bars). Nothing here affects the server or other players.
 */
public final class Look {
    private static final String[] TIME_MODES = { "Normal (server time)", "Locked", "Time-lapse" };
    private static final String[] TIMES = { "Sunrise", "Morning", "Noon", "Afternoon", "Golden hour", "Sunset", "Dusk", "Midnight" };
    private static final long[] TIME_TICKS = { 23400, 2000, 6000, 9000, 11500, 12800, 13600, 18000 };
    private static final int[] SPEEDS = { 5, 10, 20, 40, 80 };
    private static final String[] WEATHER = { "Normal", "Always clear", "Always rain", "Always storm" };
    private static final String[] ATMOS = { "Off", "Snow", "Cherry petals", "Fireflies", "Embers", "Spores", "Souls" };
    private static final String[] DENSITY = { "Light", "Medium", "Heavy", "Blizzard" };
    private static final int[] DENSITY_N = { 1, 2, 4, 7 };
    private static final String[] TINTS = { "Off", "Warm", "Cool", "Purple haze", "Sunset", "Mint" };
    private static final int[] TINT_RGB = { 0, 0xFFB45A, 0x5AA0FF, 0x9B5CFF, 0xFF7A59, 0x4DE0A8 };

    public static int timeMode = 0, timeIdx = 4, speedIdx = 2, weather = 0, atmo = 0, density = 1;
    public static int tint = 0, tintStr = 40, vignette = 0, bars = 0;

    private static long lapse = 6000;
    private static final Random RND = new Random();

    private Look() {}

    public static void clamp() {
        timeMode = Math.max(0, Math.min(2, timeMode));
        timeIdx = Math.max(0, Math.min(TIMES.length - 1, timeIdx));
        speedIdx = Math.max(0, Math.min(SPEEDS.length - 1, speedIdx));
        weather = Math.max(0, Math.min(3, weather));
        atmo = Math.max(0, Math.min(ATMOS.length - 1, atmo));
        density = Math.max(0, Math.min(3, density));
        tint = Math.max(0, Math.min(TINTS.length - 1, tint));
        tintStr = Math.max(0, Math.min(100, tintStr));
        vignette = Math.max(0, Math.min(100, vignette));
        bars = Math.max(0, Math.min(30, bars));
    }

    // ---------------- menu labels and buttons ----------------
    public static String timeModeLabel() { return TIME_MODES[timeMode]; }
    public static void cycleTimeMode() { timeMode = (timeMode + 1) % TIME_MODES.length; if (timeMode == 2) lapse = TIME_TICKS[timeIdx]; }
    public static String timeLabel() { return TIMES[timeIdx]; }
    public static void cycleTime() { timeIdx = (timeIdx + 1) % TIMES.length; }
    public static String speedLabel() { return "x" + (SPEEDS[speedIdx] / 5) + "  (a full day in " + (24000 / SPEEDS[speedIdx] / 20) + " seconds)"; }
    public static void cycleSpeed() { speedIdx = (speedIdx + 1) % SPEEDS.length; }
    public static String weatherLabel() { return WEATHER[weather]; }
    public static void cycleWeather() { weather = (weather + 1) % WEATHER.length; }
    public static String atmoLabel() { return ATMOS[atmo]; }
    public static void cycleAtmo() { atmo = (atmo + 1) % ATMOS.length; }
    public static String densityLabel() { return DENSITY[density]; }
    public static void cycleDensity() { density = (density + 1) % DENSITY.length; }
    public static String tintLabel() { return TINTS[tint]; }
    public static void cycleTint() { tint = (tint + 1) % TINTS.length; }

    /** One-click looks. */
    public static void preset(int n) {
        timeMode = 0; weather = 0; atmo = 0; tint = 0; tintStr = 40; vignette = 0; bars = 0;
        if (n == 0) { timeMode = 1; timeIdx = 4; weather = 1; tint = 1; tintStr = 30; vignette = 35; }                                // golden hour
        else if (n == 1) { timeMode = 1; timeIdx = 7; weather = 1; atmo = 3; density = 1; tint = 3; tintStr = 35; vignette = 55; }   // moody night
        else if (n == 2) { timeMode = 1; timeIdx = 2; weather = 1; atmo = 1; density = 2; tint = 2; tintStr = 25; vignette = 25; }   // winter
        else if (n == 3) { tint = 1; tintStr = 20; vignette = 40; bars = 12; }                                                        // cinematic
        // n == 4 : reset everything
    }

    // ---------------- every tick ----------------
    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) return;
        if (timeMode == 1) {
            mc.level.setTimeFromServer(mc.level.getGameTime(), TIME_TICKS[timeIdx], false);
        } else if (timeMode == 2) {
            lapse = (lapse + SPEEDS[speedIdx]) % 24000L;
            mc.level.setTimeFromServer(mc.level.getGameTime(), lapse, false);
        }
        if (weather == 1) { mc.level.setRainLevel(0f); mc.level.setThunderLevel(0f); }
        else if (weather == 2) { mc.level.setRainLevel(1f); mc.level.setThunderLevel(0f); }
        else if (weather == 3) { mc.level.setRainLevel(1f); mc.level.setThunderLevel(1f); }
        if (atmo > 0) atmosphere(mc);
    }

    private static void atmosphere(Minecraft mc) {
        var p = mc.player;
        int n = DENSITY_N[density];
        for (int i = 0; i < n; i++) {
            double x = p.getX() + (RND.nextDouble() - 0.5) * 26;
            double z = p.getZ() + (RND.nextDouble() - 0.5) * 26;
            double y = p.getY() + RND.nextDouble() * 12 - 3;
            double drift = (RND.nextDouble() - 0.5) * 0.02;
            ParticleOptions type;
            double vy;
            switch (atmo) {
                case 1 -> { type = ParticleTypes.SNOWFLAKE; vy = -0.03; y += 4; }
                case 2 -> { type = ParticleTypes.CHERRY_LEAVES; vy = -0.02; y += 4; }
                case 3 -> { type = ParticleTypes.GLOW; vy = 0.002; }
                case 4 -> { type = ParticleTypes.SMALL_FLAME; vy = 0.03; }
                case 5 -> { type = ParticleTypes.SPORE_BLOSSOM_AIR; vy = -0.005; }
                default -> { type = ParticleTypes.SOUL; vy = 0.02; }
            }
            mc.level.addParticle(type, x, y, z, drift, vy, drift);
        }
    }

    // ---------------- screen filter (drawn over the world, under the HUD) ----------------
    public static void renderOverlay(GuiGraphics ctx) {
        int w = ctx.guiWidth(), h = ctx.guiHeight();
        if (tint > 0 && tintStr > 0) {
            int a = Math.min(112, tintStr * 112 / 100);
            ctx.fill(0, 0, w, h, (a << 24) | TINT_RGB[tint]);
        }
        if (vignette > 0) {
            int a = Math.min(170, vignette * 17 / 10);
            int e = Math.max(8, h / 4);
            ctx.fillGradient(0, 0, w, e, a << 24, 0);
            ctx.fillGradient(0, h - e, w, h, 0, a << 24);
            int sw = Math.max(12, w / 6), strips = 18, stripW = Math.max(1, sw / strips);
            for (int i = 0; i < strips; i++) {
                float f = 1f - i / (float) strips;
                int al = (int) (a * f * f);
                if (al <= 0) continue;
                ctx.fill(i * stripW, 0, (i + 1) * stripW, h, al << 24);
                ctx.fill(w - (i + 1) * stripW, 0, w - i * stripW, h, al << 24);
            }
        }
        if (bars > 0) {
            int bh = h * bars / 100;
            ctx.fill(0, 0, w, bh, 0xFF000000);
            ctx.fill(0, h - bh, w, h, 0xFF000000);
        }
    }
}

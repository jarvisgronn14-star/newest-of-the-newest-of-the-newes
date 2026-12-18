package com.reefcore.mods;

import com.reefcore.Section;
import net.minecraft.client.Minecraft;

public final class Info {
    private Info() {}

    public static class Speed extends TextHud {
        private double px, pz, bps;
        private boolean has;

        public Speed(int x, int y) { super("speed", "Speed", "How fast you're moving, in blocks per second.", Section.HUD, x, y, false); }

        @Override public void onTick(Minecraft mc) {
            if (mc.player == null) { has = false; return; }
            double x = mc.player.getX(), z = mc.player.getZ();
            if (has) bps = bps * 0.8 + Math.hypot(x - px, z - pz) * 20.0 * 0.2;
            px = x; pz = z; has = true;
        }
        @Override protected String label() { return "Speed"; }
        @Override protected String value(Minecraft mc) { return String.format("%.1f b/s", bps); }
    }
}

package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.ReefMod;
import com.reefcore.Section;
import com.reefcore.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class Utility {
    private Utility() {}

    // ---------------- Auto sprint ----------------
    public static class AutoSprint extends Module {
        private boolean forced;
        public AutoSprint() { super("sprint", "Auto Sprint", "Sprints for you while you walk forward.", Section.UTILITY, false); }

        @Override public void onTick(Minecraft mc) {
            boolean want = enabled && mc.player != null && mc.screen == null
                    && mc.options.keyUp.isDown() && !mc.player.isShiftKeyDown()
                    && mc.player.getFoodData().getFoodLevel() > 6;
            if (want) { mc.options.keySprint.setDown(true); forced = true; }
            else if (forced) { mc.options.keySprint.setDown(false); forced = false; }
        }
    }

    // ---------------- Zoom ----------------
    public static class Zoom extends Module {
        private Integer saved = null;
        public Zoom() { super("zoom", "Zoom", "Hold C to zoom in like a spyglass.", Section.UTILITY, true); }

        @Override public void onTick(Minecraft mc) {
            var fov = mc.options.fov();
            boolean want = enabled && mc.player != null && mc.screen == null
                    && ReefMod.zoomKey != null && ReefMod.zoomKey.isDown();
            if (want) { if (saved == null) saved = fov.get(); fov.set(30); }
            else if (saved != null) { fov.set(saved); saved = null; }
        }
    }

    // ---------------- Potion effects ----------------
    public static class Potions extends HudModule {
        public Potions(int x, int y) { super("potions", "Potion Effects", "Active effects with time left.", Section.GEAR, x, y, false); }

        private static String time(int seconds) { return (seconds / 60) + ":" + String.format("%02d", seconds % 60); }

        @Override public void render(GuiGraphics ctx, Minecraft mc) {
            var effects = mc.player.getActiveEffects();
            if (effects.isEmpty()) return;
            List<String> lines = new ArrayList<>();
            for (MobEffectInstance e : effects) {
                String n = e.getEffect().value().getDisplayName().getString();
                int amp = e.getAmplifier() + 1;
                String t = e.isInfiniteDuration() ? "inf" : time(e.getDuration() / 20);
                lines.add(n + (amp > 1 ? " " + amp : "") + "  " + t);
            }
            int maxW = 0;
            for (String s : lines) maxW = Math.max(maxW, Fonts.width(mc.font, s));
            w = maxW + 14; h = lines.size() * 11 + 6;
            Gfx.panel(ctx, x, y, w, h, accent(), bg);
            for (int i = 0; i < lines.size(); i++)
                Fonts.draw(ctx, mc.font, lines.get(i), x + 7, y + 4 + i * 11, Theme.TEXT, Theme.shadow);
        }
    }

    // ---------------- Armor warning ----------------
    public static class ArmorWarning extends TextHud {
        public ArmorWarning(int x, int y) { super("armorwarn", "Armor Warning", "Warns when armor is about to break.", Section.GEAR, x, y, false); }
        @Override protected String label() { return "Armor low"; }
        @Override protected int accentColor() { return 0xFFEB5757; }
        @Override protected String value(Minecraft mc) {
            for (var slot : Combat.ArmorStatus.SLOTS) {
                ItemStack s = mc.player.getItemBySlot(slot);
                if (s.isEmpty() || !s.isDamageableItem()) continue;
                int left = s.getMaxDamage() - s.getDamageValue();
                if (left * 10 < s.getMaxDamage()) return s.getHoverName().getString() + " (" + left + ")";
            }
            return null;
        }
    }

    // ---------------- Low health ----------------
    public static class LowHealth extends TextHud {
        public LowHealth(int x, int y) { super("lowhp", "Low Health Warning", "Flags when you're at 3 hearts or less.", Section.GEAR, x, y, false); }
        @Override protected String label() { return "WARNING"; }
        @Override protected int accentColor() { return 0xFFEB5757; }
        @Override protected String value(Minecraft mc) {
            return mc.player.getHealth() <= 6f ? "Low health!" : null;
        }
    }
}

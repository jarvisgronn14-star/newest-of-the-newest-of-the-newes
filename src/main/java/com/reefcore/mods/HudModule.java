package com.reefcore.mods;

import com.reefcore.Section;
import com.reefcore.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public abstract class HudModule extends Module {
    public int x, y;
    public final int defX, defY;
    public int w = 70, h = 16;          // refreshed whenever the panel draws; used for dragging
    public boolean bg = true;           // per-module option: draw the panel background
    public int colorIdx = -1;           // per-module option: -1 = use the global accent
    public float scale = 1f;            // per-module option: size multiplier (0.5 - 2.0)

    protected HudModule(String id, String name, String desc, Section s, int x, int y, boolean on) {
        super(id, name, desc, s, on);
        this.x = x; this.y = y; this.defX = x; this.defY = y;
    }

    public abstract void render(GuiGraphics ctx, Minecraft mc);

    protected int accent() {
        return (colorIdx >= 0 && colorIdx < Theme.ACCENTS.length) ? Theme.ACCENTS[colorIdx] : Theme.accent();
    }

    /** The size this panel is actually drawn at (its own size times the global HUD size). */
    public float eff() { return Math.max(0.3f, Math.min(3f, scale * Theme.hudScale)); }
    public int sw() { return Math.max(1, Math.round(w * eff())); }
    public int sh() { return Math.max(1, Math.round(h * eff())); }

    public boolean contains(double mx, double my) {
        return mx >= x && mx <= x + sw() && my >= y && my <= y + sh();
    }
}

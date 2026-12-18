package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** One-line panel: a coloured label followed by a value. Return null from value() to hide it. */
public abstract class TextHud extends HudModule {
    protected TextHud(String id, String name, String desc, Section s, int x, int y, boolean on) {
        super(id, name, desc, s, x, y, on);
    }

    protected abstract String label();
    protected abstract String value(Minecraft mc);
    protected int accentColor() { return accent(); }

    @Override
    public void render(GuiGraphics ctx, Minecraft mc) {
        String v = value(mc);
        if (v == null) return;
        String l = label();
        Font tr = mc.font;
        int lw = Fonts.width(tr, l), vw = Fonts.width(tr, v);
        w = lw + vw + 20; h = 17;
        Gfx.panel(ctx, x, y, w, h, accentColor(), bg);
        Fonts.draw(ctx, tr, l, x + 8, y + 4, accentColor(), Theme.shadow);
        Fonts.draw(ctx, tr, v, x + 14 + lw, y + 4, Theme.TEXT, Theme.shadow);
    }
}

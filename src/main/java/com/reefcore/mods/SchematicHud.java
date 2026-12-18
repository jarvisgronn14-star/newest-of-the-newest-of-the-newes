package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import com.reefcore.schematic.Build;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Shows the loaded schematic, how much is built, which layer you're viewing and what to place next. */
public class SchematicHud extends HudModule {
    public SchematicHud(int x, int y) {
        super("schematichud", "Schematic Info", "Progress, layer and the next block to place.", Section.BUILD, x, y, false);
        w = 150; h = 44;
    }

    @Override
    public void render(GuiGraphics ctx, Minecraft mc) {
        if (Build.schem == null) return;
        var f = mc.font;
        int pct = Build.total <= 0 ? 0 : (int) (100L * Build.done / Build.total);
        String l1 = Fonts.trim(f, Build.schem.name, 200) + "   " + pct + "%";
        String l2 = Build.done + " / " + Build.total + " placed   -   " + Build.layerLabel();
        String l3 = Fonts.trim(f, Build.hint(), 220);
        int tw = Math.max(Fonts.boldWidth(f, l1), Math.max(Fonts.width(f, l2), Fonts.width(f, l3)));
        w = Math.max(150, tw + 22); h = 44;
        Gfx.panel(ctx, x, y, w, h, accent(), bg);
        Fonts.drawBold(ctx, f, l1, x + 10, y + 5, accent(), Theme.shadow);
        Fonts.draw(ctx, f, l2, x + 10, y + 17, Theme.DIM, false);
        Fonts.draw(ctx, f, l3, x + 10, y + 29, Theme.TEXT, Theme.shadow);
    }
}

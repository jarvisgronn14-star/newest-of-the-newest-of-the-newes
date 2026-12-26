package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import com.reefcore.tracker.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Map;

/** A little leaderboard of who has paid you the most, with every payment added up. */
public class TopPayersHud extends HudModule {
    public TopPayersHud(int x, int y) {
        super("toppayers", "Top Payers", "Who has paid you the most - every payment adds up.", Section.TRACKER, x, y, false);
        w = 130; h = 30;
    }

    @Override
    public void render(GuiGraphics ctx, Minecraft mc) {
        var f = mc.font;
        var top = Tracker.topPayers(5);
        String title = "TOP PAYERS";
        int tw = Fonts.boldWidth(f, title);
        String[] lines = new String[Math.max(1, top.size())];
        if (top.isEmpty()) lines[0] = "nobody yet";
        for (int i = 0; i < top.size(); i++) {
            Map.Entry<String, Long> e = top.get(i);
            lines[i] = (i + 1) + ". " + e.getKey() + "   " + Tracker.money(e.getValue());
        }
        for (String l : lines) tw = Math.max(tw, Fonts.width(f, l));
        w = Math.max(120, tw + 22); h = 10 + 12 * (lines.length + 1);
        Gfx.panel(ctx, x, y, w, h, accent(), bg);
        Fonts.drawBold(ctx, f, title, x + 10, y + 5, accent(), Theme.shadow);
        for (int i = 0; i < lines.length; i++)
            Fonts.draw(ctx, f, lines[i], x + 10, y + 18 + i * 12, i == 0 && !top.isEmpty() ? 0xFFFFD166 : Theme.TEXT, false);
    }
}

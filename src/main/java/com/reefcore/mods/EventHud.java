package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import com.reefcore.events.Event;
import com.reefcore.tracker.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Countdown panel for a giveaway or an auction: timer, prize, a live leaderboard, and the winner banner. */
public class EventHud extends HudModule {
    private final Event ev;

    public EventHud(String id, String name, String desc, Section section, Event ev, int x, int y) {
        super(id, name, desc, section, x, y, true);
        this.ev = ev; w = 170; h = 46;
    }

    @Override
    public void render(GuiGraphics ctx, Minecraft mc) {
        var f = mc.font;
        Event.State st = ev.state();
        if (st == Event.State.IDLE) return;
        int gold = 0xFFFFD166, col = accent();
        String me = mc.player.getName().getString();
        String title;
        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        if (st == Event.State.RUNNING) {
            long left = ev.secondsLeft();
            title = (ev.isAuction() ? "AUCTION   " : "GIVEAWAY   ") + Event.clock(left);
            if (left <= 10) col = 0xFFEB5757;
            lines.add("Prize: " + ev.prize()); colors.add(Theme.TEXT);
            if (ev.isAuction()) {
                var top = ev.leaderLines(3);
                if (top.isEmpty()) { lines.add("No bids yet - /pay " + me + " to bid"); colors.add(Theme.DIM); }
                for (int i = 0; i < top.size(); i++) { lines.add(top.get(i)); colors.add(i == 0 ? gold : Theme.DIM); }
            } else {
                lines.add("/pay " + me + " " + ev.entryPriceText() + " to enter   (" + ev.totalEntries() + " entries, " + ev.playerCount() + " players)"); colors.add(Theme.DIM);
                for (String l : ev.leaderLines(2)) { lines.add(l); colors.add(Theme.DIM); }
            }
        } else {
            col = gold;
            title = ev.winnerName() == null ? "NO WINNER" : "WINNER:  " + ev.winnerName();
            lines.add("Prize: " + ev.prize()); colors.add(Theme.TEXT);
            lines.add(ev.winnerInfo()); colors.add(Theme.DIM);
        }
        int tw = Fonts.boldWidth(f, title);
        for (int i = 0; i < lines.size(); i++) { lines.set(i, Fonts.trim(f, lines.get(i), 280)); tw = Math.max(tw, Fonts.width(f, lines.get(i))); }
        w = Math.max(150, tw + 22); h = 10 + 12 * (lines.size() + 1);
        Gfx.panel(ctx, x, y, w, h, col, bg);
        Fonts.drawBold(ctx, f, title, x + 10, y + 5, col, Theme.shadow);
        for (int i = 0; i < lines.size(); i++) Fonts.draw(ctx, f, lines.get(i), x + 10, y + 18 + i * 12, colors.get(i), i == 0 && st == Event.State.RUNNING ? Theme.shadow : false);
    }
}

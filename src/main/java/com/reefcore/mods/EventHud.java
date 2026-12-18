package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import com.reefcore.events.Events;
import com.reefcore.tracker.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Countdown panel for a giveaway or auction, and the winner banner when it ends. */
public class EventHud extends HudModule {
    public EventHud(int x, int y) {
        super("eventtimer", "Event Timer", "Giveaway / auction countdown with prize, entries and winner.", Section.EVENTS, x, y, true);
        w = 170; h = 46;
    }

    @Override
    public void render(GuiGraphics ctx, Minecraft mc) {
        var f = mc.font;
        Events.State st = Events.state();
        if (st == Events.State.IDLE) return;
        int gold = 0xFFFFD166;

        String l1, l2, l3;
        int col = accent();
        if (st == Events.State.RUNNING) {
            long left = Events.secondsLeft();
            l1 = (Events.isAuction() ? "AUCTION   " : "GIVEAWAY   ") + Events.clock(left);
            if (left <= 10) col = 0xFFEB5757;
            l2 = "Prize: " + Events.prize();
            if (Events.isAuction()) {
                l3 = Events.topBidder() == null ? "No bids yet - pay " + mc.player.getName().getString() + " to bid"
                        : "Top bid: " + Events.topBidder() + "  " + Tracker.money(Events.topBid());
            } else {
                l3 = "Pay " + Events.entryPriceText() + " to " + mc.player.getName().getString() + " to enter   (" + Events.totalEntries() + " entries)";
            }
        } else {
            col = gold;
            l1 = Events.winnerName() == null ? "NO WINNER" : "WINNER:  " + Events.winnerName();
            l2 = "Prize: " + Events.prize();
            l3 = Events.winnerInfo();
        }
        l2 = Fonts.trim(f, l2, 230); l3 = Fonts.trim(f, l3, 260);
        int tw = Math.max(Fonts.boldWidth(f, l1), Math.max(Fonts.width(f, l2), Fonts.width(f, l3)));
        w = Math.max(150, tw + 22); h = 46;
        Gfx.panel(ctx, x, y, w, h, col, bg);
        Fonts.drawBold(ctx, f, l1, x + 10, y + 5, col, Theme.shadow);
        Fonts.draw(ctx, f, l2, x + 10, y + 18, Theme.TEXT, Theme.shadow);
        Fonts.draw(ctx, f, l3, x + 10, y + 30, Theme.DIM, false);
    }
}

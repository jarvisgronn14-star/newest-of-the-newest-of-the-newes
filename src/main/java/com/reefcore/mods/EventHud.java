package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import com.reefcore.events.Event;
import com.reefcore.tracker.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Countdown panel for a giveaway or an auction, and the winner banner when it ends. */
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
        String l1, l2, l3;
        if (st == Event.State.RUNNING) {
            long left = ev.secondsLeft();
            l1 = (ev.isAuction() ? "AUCTION   " : "GIVEAWAY   ") + Event.clock(left);
            if (left <= 10) col = 0xFFEB5757;
            l2 = "Prize: " + ev.prize();
            l3 = ev.isAuction()
                    ? (ev.topBidder() == null ? "No bids yet - /pay " + me + " to bid" : "Top bid: " + ev.topBidder() + "  " + Tracker.money(ev.topBid()))
                    : "/pay " + me + " " + ev.entryPriceText() + " to enter   (" + ev.totalEntries() + " entries)";
        } else {
            col = gold;
            l1 = ev.winnerName() == null ? "NO WINNER" : "WINNER:  " + ev.winnerName();
            l2 = "Prize: " + ev.prize();
            l3 = ev.winnerInfo();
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

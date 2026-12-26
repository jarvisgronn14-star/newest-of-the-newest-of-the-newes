package com.reefcore.events;

import com.reefcore.tracker.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A giveaway (random winner among people who paid the entry price) or an auction (highest bidder wins). */
public final class Event {
    public enum State { IDLE, RUNNING, ENDED }

    private static final SecureRandom RND = new SecureRandom();
    private final boolean auction;
    private State state = State.IDLE;
    private long endAt = 0, winnerAt = 0;
    private String prize = "", winnerName = null, winnerInfo = "", notice = "";
    private final Map<String, Long> entries = new LinkedHashMap<>();   // giveaway: player -> entries
    private final Map<String, Long> totals = new LinkedHashMap<>();    // auction: player -> total paid
    private final Map<String, Long> bestSingle = new LinkedHashMap<>();
    private final Deque<String> recent = new ArrayDeque<>();

    Event(boolean auction) { this.auction = auction; }

    private Events.Saved c() { return Events.cfg; }
    private String kind() { return auction ? "AUCTION" : "GIVEAWAY"; }

    // ---------------- settings (each event has its own) ----------------
    public String durationLabel() { return Events.DUR_NAMES[auction ? c().aDur : c().gDur]; }
    public void cycleDuration() { if (auction) c().aDur = (c().aDur + 1) % Events.DURS.length; else c().gDur = (c().gDur + 1) % Events.DURS.length; Events.save(); }
    public String prizeSourceLabel() { return (auction ? c().aPrizeSrc : c().gPrizeSrc) == 0 ? "Item in my hand" : "Text from settings file"; }
    public void cyclePrizeSource() { if (auction) c().aPrizeSrc = (c().aPrizeSrc + 1) % 2; else c().gPrizeSrc = (c().gPrizeSrc + 1) % 2; Events.save(); }
    public String priceLabel() { return Tracker.money(Events.PRICES[c().gPrice]); }
    public void cyclePrice() { c().gPrice = (c().gPrice + 1) % Events.PRICES.length; Events.save(); }
    public boolean onePerPerson() { return c().gSingle; }
    public void setOnePerPerson(boolean v) { c().gSingle = v; Events.save(); }
    public String modeLabel() { return c().aMode == 0 ? "Total paid per player" : "Biggest single payment"; }
    public void cycleMode() { c().aMode = (c().aMode + 1) % 2; Events.save(); }
    public String minBidLabel() { return Tracker.money(Events.MIN_BIDS[c().aMinBid]); }
    public void cycleMinBid() { c().aMinBid = (c().aMinBid + 1) % Events.MIN_BIDS.length; Events.save(); }

    // ---------------- state for the HUD and menu ----------------
    public State state() { return state; }
    public boolean isAuction() { return auction; }
    public String prize() { return prize; }
    public String winnerName() { return winnerName; }
    public String winnerInfo() { return winnerInfo; }
    public long secondsLeft() { return Math.max(0, (endAt - System.currentTimeMillis() + 999) / 1000); }
    public String entryPriceText() { return Tracker.money(Events.PRICES[c().gPrice]); }
    public List<String> recentLines() { return new ArrayList<>(recent); }
    public long totalEntries() { long n = 0; for (long v : entries.values()) n += v; return n; }
    private Map<String, Long> bids() { return c().aMode == 0 ? totals : bestSingle; }
    /** Leaderboard lines: giveaway = most entries, auction = biggest bid, e.g. "Steve  $1.5K". */
    public List<String> leaderLines(int n) {
        List<Map.Entry<String, Long>> l = new ArrayList<>(auction ? bids().entrySet() : entries.entrySet());
        l.sort(Map.Entry.<String, Long>comparingByValue().reversed());
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(n, l.size()); i++) {
            var e = l.get(i);
            out.add((i + 1) + ". " + e.getKey() + "   " + (auction ? Tracker.money(e.getValue()) : "x" + e.getValue()));
        }
        return out;
    }
    public String topBidder() { String b = null; long bv = 0; for (var e : bids().entrySet()) if (e.getValue() > bv) { bv = e.getValue(); b = e.getKey(); } return b; }
    public long topBid() { long bv = 0; for (long v : bids().values()) bv = Math.max(bv, v); return bv; }

    public static String clock(long s) {
        long h = s / 3600, m = (s / 60) % 60, sec = s % 60;
        return h > 0 ? h + ":" + String.format("%02d:%02d", m, sec) : m + ":" + String.format("%02d", sec);
    }

    public String status() {
        if (state == State.IDLE) return notice.isEmpty() ? "No " + (auction ? "auction" : "giveaway") + " running" : notice;
        if (state == State.RUNNING) {
            return (auction ? "Auction" : "Giveaway") + " running - " + clock(secondsLeft()) + " left - "
                    + (auction ? (topBidder() == null ? "no bids yet" : "top bid " + Tracker.money(topBid()) + " by " + topBidder())
                               : totalEntries() + " entries from " + entries.size() + " players");
        }
        return winnerName == null ? "Ended - nobody won" : "Winner: " + winnerName + "  (" + winnerInfo + ")";
    }

    // ---------------- running it ----------------
    public void start() {
        if (state == State.RUNNING) { notice = "Already running."; return; }
        Minecraft mc = Minecraft.getInstance();
        int src = auction ? c().aPrizeSrc : c().gPrizeSrc;
        String p;
        if (src == 0) {
            if (mc.player == null) { notice = "Join a world first."; return; }
            ItemStack s = mc.player.getMainHandItem();
            if (s.isEmpty()) { notice = "Hold the item in your hand first (or choose 'Text from settings file')."; return; }
            p = (s.getCount() > 1 ? s.getCount() + "x " : "") + s.getHoverName().getString();
        } else {
            p = (auction ? c().aPrizeText : c().gPrizeText);
            p = p == null ? "" : p.strip();
            if (p.isEmpty()) { notice = "The prize text in the settings file is empty."; return; }
        }
        prize = p;
        entries.clear(); totals.clear(); bestSingle.clear(); recent.clear();
        winnerName = null; winnerInfo = ""; notice = "";
        int di = auction ? c().aDur : c().gDur;
        endAt = System.currentTimeMillis() + Events.DURS[di] * 1000L;
        state = State.RUNNING;
        Events.log(kind() + " started: " + prize + " (" + Events.DUR_NAMES[di] + ")");
    }

    public void cancel() { if (state == State.RUNNING) { Events.log(kind() + " cancelled: " + prize); state = State.IDLE; notice = "Cancelled."; } }
    public void endNow() { if (state == State.RUNNING) finish(); }
    public void clearWinner() { if (state == State.ENDED) { state = State.IDLE; notice = ""; } }

    void tick() {
        if (state == State.RUNNING && System.currentTimeMillis() >= endAt) finish();
        if (state == State.ENDED && System.currentTimeMillis() - winnerAt > 10 * 60_000L) { state = State.IDLE; notice = ""; }
    }

    private void note(String line) { recent.addFirst(line); while (recent.size() > 8) recent.removeLast(); }

    /** A real payment to you arrived (already checked as genuine). */
    void payment(String player, long amount) {
        if (state != State.RUNNING) return;
        if (!auction) {
            long price = Events.PRICES[c().gPrice];
            long total = totals.merge(player, amount, Long::sum);          // everything they've paid adds up
            long n = total / price;
            if (c().gSingle) n = Math.min(1, n);
            if (n <= 0) { note(player + " paid " + Tracker.money(amount) + "  (total " + Tracker.money(total) + ") - needs " + Tracker.money(price) + " for an entry"); return; }
            entries.put(player, n);
            note(player + " paid " + Tracker.money(amount) + "  (total " + Tracker.money(total) + ")  -> " + n + (n == 1 ? " entry" : " entries"));
            Events.log("ENTRY " + player + " paid " + amount + " (total " + total + ") -> " + n + " entries");
        } else {
            long total = totals.merge(player, amount, Long::sum);
            bestSingle.merge(player, amount, Math::max);
            note(player + " bid " + Tracker.money(amount) + "  (total " + Tracker.money(total) + ")");
            Events.log("BID " + player + " paid " + amount + " (total " + total + ")");
        }
    }

    private void finish() {
        if (!auction) {
            long total = totalEntries();
            if (total == 0) { winnerName = null; winnerInfo = "no entries"; }
            else {
                long pick = RND.nextLong(total), acc = 0;
                for (var e : entries.entrySet()) { acc += e.getValue(); if (pick < acc) { winnerName = e.getKey(); break; } }
                winnerInfo = "drawn at random from " + total + " entries, " + entries.size() + " players";
            }
        } else {
            String best = null; long bv = 0, min = Events.MIN_BIDS[c().aMinBid];
            for (var e : bids().entrySet()) if (e.getValue() >= min && e.getValue() > bv) { bv = e.getValue(); best = e.getKey(); }
            winnerName = best;
            winnerInfo = best == null ? "no bid reached the minimum" : "winning bid " + Tracker.money(bv);
        }
        state = State.ENDED; winnerAt = System.currentTimeMillis();
        try {   // also tell you in your own chat (only you see this)
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) mc.player.displayClientMessage(Component.literal("[Fishlads] " + kind() + " "
                    + (winnerName == null ? "ended - nobody won" : "winner: " + winnerName + " (" + winnerInfo + ")") + " - prize: " + prize), false);
        } catch (Exception ignored) {}
        Events.log("RESULT " + kind() + " '" + prize + "': " + (winnerName == null ? "no winner" : winnerName) + " - " + winnerInfo);
    }
}

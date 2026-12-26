package com.reefcore.tracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;

/** Keeps a running record of your gambling: wins, losses, profit. You log each result with a key or button. */
public final class Tracker {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("fishlads-gamble.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long[] STEPS = { 1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000 };
    private static final int[] PAYS = { 1, 2, 3, 5, 10 };

    private static class Entry { boolean win; long bet; long profit; String who; }
    private static class Saved {
        long bet = 1000; int stepIdx = 3, payIdx = 0;
        boolean auto = true;
        List<Entry> history = new ArrayList<>();
    }

    public static long bet = 1000;
    public static boolean auto = true;                 // count payments from chat automatically
    private static final Deque<String> RECENT = new ArrayDeque<>();
    private static int stepIdx = 3, payIdx = 0;
    private static final Deque<Entry> HISTORY = new ArrayDeque<>();   // newest first

    private Tracker() {}

    // ---------------- numbers the HUD shows ----------------
    public static int wins() { int n = 0; for (Entry e : HISTORY) if (e.win) n++; return n; }
    public static int losses() { return HISTORY.size() - wins(); }
    public static long net() { long n = 0; for (Entry e : HISTORY) n += e.profit; return n; }
    public static long wagered() { long n = 0; for (Entry e : HISTORY) n += e.bet; return n; }
    public static long biggestWin() { long b = 0; for (Entry e : HISTORY) if (e.win) b = Math.max(b, e.profit); return b; }
    public static int streak() {
        int s = 0; Boolean kind = null;
        for (Entry e : HISTORY) {
            if (kind == null) kind = e.win;
            if (e.win != kind) break;
            s++;
        }
        return kind == null ? 0 : (kind ? s : -s);
    }
    public static String winRate() {
        int t = HISTORY.size();
        return t == 0 ? "--" : String.format(Locale.ROOT, "%.1f%%", 100.0 * wins() / t);
    }
    public static long step() { return STEPS[stepIdx]; }
    public static int pay() { return PAYS[payIdx]; }
    public static long winProfit() { return bet * pay(); }

    // ---------------- automatic payments ----------------
    public static long received() { long n = 0; for (Entry e : HISTORY) if (e.profit > 0) n += e.profit; return n; }
    public static long paidOut() { long n = 0; for (Entry e : HISTORY) if (e.profit < 0) n += -e.profit; return n; }
    /** Everyone who has paid you, with their payments added up, biggest first. */
    public static List<Map.Entry<String, Long>> topPayers(int n) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (Entry e : HISTORY) if (e.profit > 0 && e.who != null) m.merge(e.who, e.profit, Long::sum);
        List<Map.Entry<String, Long>> l = new ArrayList<>(m.entrySet());
        l.sort(Map.Entry.<String, Long>comparingByValue().reversed());
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    public static List<String> recent() { return new ArrayList<>(RECENT); }
    public static void setAuto(boolean v) { auto = v; save(); }

    /** Someone paid you (received = true) or you paid someone (received = false). */
    public static void onPayment(boolean received, String player, long amount) {
        if (!auto || amount <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && player.equalsIgnoreCase(mc.player.getName().getString())) return;
        Entry e = new Entry();
        e.win = received; e.bet = amount; e.profit = received ? amount : -amount; e.who = player;
        HISTORY.addFirst(e);
        while (HISTORY.size() > 5000) HISTORY.removeLast();
        RECENT.addFirst((received ? player + " paid you  +" : "You paid " + player + "  -") + money(amount));
        while (RECENT.size() > 8) RECENT.removeLast();
        save();
    }

    // ---------------- actions ----------------
    public static void win() { record(true); }
    public static void loss() { record(false); }

    private static void record(boolean win) {
        Entry e = new Entry(); e.win = win; e.bet = bet; e.profit = win ? bet * pay() : -bet;
        HISTORY.addFirst(e);
        while (HISTORY.size() > 5000) HISTORY.removeLast();
        save();
    }

    public static void undo() { if (!HISTORY.isEmpty()) { HISTORY.removeFirst(); save(); } }
    public static void reset() { HISTORY.clear(); save(); }
    public static void betUp() { bet += step(); save(); }
    public static void betDown() { bet = Math.max(0, bet - step()); save(); }
    public static void cycleStep() { stepIdx = (stepIdx + 1) % STEPS.length; save(); }
    public static void cyclePay() { payIdx = (payIdx + 1) % PAYS.length; save(); }

    // ---------------- formatting ----------------
    public static String money(long v) {
        String sign = v < 0 ? "-" : "";
        long a = Math.abs(v);
        String s;
        if (a >= 1_000_000_000L) s = trim(a / 1e9) + "B";
        else if (a >= 1_000_000L) s = trim(a / 1e6) + "M";
        else if (a >= 10_000L) s = trim(a / 1e3) + "K";
        else s = String.valueOf(a);
        return sign + "$" + s;
    }

    private static String trim(double d) {
        String t = String.format(Locale.ROOT, "%.2f", d);
        if (t.contains(".")) t = t.replaceAll("0+$", "").replaceAll("\\.$", "");
        return t;
    }

    // ---------------- saving ----------------
    public static void load() {
        try {
            if (!Files.exists(FILE)) return;
            Saved s = GSON.fromJson(Files.readString(FILE), Saved.class);
            if (s == null) return;
            bet = Math.max(0, s.bet);
            stepIdx = Math.max(0, Math.min(STEPS.length - 1, s.stepIdx));
            payIdx = Math.max(0, Math.min(PAYS.length - 1, s.payIdx));
            auto = s.auto;
            HISTORY.clear();
            if (s.history != null) for (Entry e : s.history) HISTORY.addLast(e);
        } catch (Exception ignored) {}
    }

    private static void save() {
        try {
            Saved s = new Saved();
            s.bet = bet; s.stepIdx = stepIdx; s.payIdx = payIdx; s.auto = auto;
            s.history = new ArrayList<>(HISTORY);
            Files.writeString(FILE, GSON.toJson(s));
        } catch (Exception ignored) {}
    }
}

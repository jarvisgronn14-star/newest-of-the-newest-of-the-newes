package com.reefcore.events;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.reefcore.tracker.Tracker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Giveaways and auctions for streamers. Viewers pay you in game; the mod reads the payment message the
 * server shows you ("Name paid you $5"), counts it, and picks the winner when the timer ends.
 * Only messages that match a payment format IN FULL are counted, so typing "Bob paid you $50" in public
 * chat does not count (chat lines carry the sender's name and a colon in front).
 */
public final class Events {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("fishlads-events.json");
    private static final Path LOG = FabricLoader.getInstance().getConfigDir().resolve("fishlads-events-log.txt");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final SecureRandom RND = new SecureRandom();

    private static final long[] DURS = { 60, 120, 300, 600, 900, 1800, 3600, 7200 };
    private static final String[] DUR_NAMES = { "1 minute", "2 minutes", "5 minutes", "10 minutes", "15 minutes", "30 minutes", "1 hour", "2 hours" };
    private static final long[] PRICES = { 1, 10, 100, 1000, 10_000, 100_000, 1_000_000 };
    private static final long[] MIN_BIDS = { 1, 100, 1000, 10_000, 100_000, 1_000_000 };

    public enum State { IDLE, RUNNING, ENDED }

    private static class Saved {
        String prizeText = "My prize";
        List<String> patterns = new ArrayList<>(List.of(
            "(?<player>[A-Za-z0-9_.]{3,17}) (?:has )?(?:paid|sent|gave) you \\$?(?<amount>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbBtT]?)[.!]?",
            "You (?:have )?(?:received|got) \\$?(?<amount>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbBtT]?) from (?<player>[A-Za-z0-9_.]{3,17})[.!]?",
            "\\$?(?<amount>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbBtT]?) (?:was )?(?:received|sent) from (?<player>[A-Za-z0-9_.]{3,17})[.!]?"
        ));
        List<String> sentPatterns = new ArrayList<>(List.of(
            "You (?:have )?(?:paid|sent|gave) (?<player>[A-Za-z0-9_.]{3,17}) \\$?(?<amount>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbBtT]?)[.!]?",
            "You (?:paid|sent) \\$?(?<amount>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbBtT]?) to (?<player>[A-Za-z0-9_.]{3,17})[.!]?",
            "Sent \\$?(?<amount>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbBtT]?) to (?<player>[A-Za-z0-9_.]{3,17})[.!]?"
        ));
        int typeIdx = 0, durIdx = 2, priceIdx = 0, minBidIdx = 0, auctionMode = 0, prizeSource = 0;
        boolean onePerPerson = true;
    }

    private static Saved cfg = new Saved();
    private static final List<Pattern> PATTERNS = new ArrayList<>();
    private static final List<Pattern> SENT = new ArrayList<>();

    private static State state = State.IDLE;
    private static boolean auction = false;
    private static long endAt = 0;
    private static String prize = "";
    private static final Map<String, Long> entries = new LinkedHashMap<>();   // giveaway: player -> entries
    private static final Map<String, Long> totals = new LinkedHashMap<>();    // auction: player -> total paid
    private static final Map<String, Long> bestSingle = new LinkedHashMap<>();
    private static final Deque<String> recent = new ArrayDeque<>();
    private static String winnerName = null, winnerInfo = "", notice = "";
    private static long winnerAt = 0;

    private Events() {}

    // ================= settings file =================
    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Saved s = GSON.fromJson(Files.readString(FILE), Saved.class);
                if (s != null) cfg = s;
            } else save();
        } catch (Exception ignored) {}
        compile();
    }

    private static void save() {
        try { Files.writeString(FILE, GSON.toJson(cfg)); } catch (Exception ignored) {}
    }

    private static void compile() {
        PATTERNS.clear(); SENT.clear();
        if (cfg.patterns != null) for (String p : cfg.patterns) {
            try { PATTERNS.add(Pattern.compile(p)); } catch (Exception ignored) {}
        }
        if (cfg.sentPatterns != null) for (String p : cfg.sentPatterns) {
            try { SENT.add(Pattern.compile(p)); } catch (Exception ignored) {}
        }
    }

    public static void openSettingsFile() {
        save();
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            String t = FILE.toAbsolutePath().toString();
            ProcessBuilder pb = os.contains("win") ? new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", t)
                    : os.contains("mac") ? new ProcessBuilder("open", t) : new ProcessBuilder("xdg-open", t);
            pb.start();
            notice = "Edit the prize text or payment formats, save the file, then press 'Reload settings'.";
        } catch (Exception e) { notice = "Couldn't open it. The file is: " + FILE.toAbsolutePath(); }
    }

    public static void reloadSettings() { load(); notice = "Settings reloaded."; }

    // ================= menu settings =================
    public static String typeLabel() { return cfg.typeIdx == 0 ? "Giveaway" : "Auction"; }
    public static void cycleType() { cfg.typeIdx = (cfg.typeIdx + 1) % 2; save(); }
    public static String durationLabel() { return DUR_NAMES[cfg.durIdx]; }
    public static void cycleDuration() { cfg.durIdx = (cfg.durIdx + 1) % DURS.length; save(); }
    public static String priceLabel() { return Tracker.money(PRICES[cfg.priceIdx]); }
    public static void cyclePrice() { cfg.priceIdx = (cfg.priceIdx + 1) % PRICES.length; save(); }
    public static String minBidLabel() { return Tracker.money(MIN_BIDS[cfg.minBidIdx]); }
    public static void cycleMinBid() { cfg.minBidIdx = (cfg.minBidIdx + 1) % MIN_BIDS.length; save(); }
    public static String modeLabel() { return cfg.auctionMode == 0 ? "Total paid per player" : "Biggest single payment"; }
    public static void cycleMode() { cfg.auctionMode = (cfg.auctionMode + 1) % 2; save(); }
    public static String prizeSourceLabel() { return cfg.prizeSource == 0 ? "Item in my hand" : "Text from settings file"; }
    public static void cyclePrizeSource() { cfg.prizeSource = (cfg.prizeSource + 1) % 2; save(); }
    public static boolean onePerPerson() { return cfg.onePerPerson; }
    public static void setOnePerPerson(boolean v) { cfg.onePerPerson = v; save(); }

    // ================= running an event =================
    public static State state() { return state; }
    public static boolean isAuction() { return auction; }
    public static String prize() { return prize; }
    public static String notice() { return notice; }
    public static long secondsLeft() { return Math.max(0, (endAt - System.currentTimeMillis() + 999) / 1000); }
    public static String entryPriceText() { return Tracker.money(PRICES[cfg.priceIdx]); }
    public static String winnerName() { return winnerName; }
    public static String winnerInfo() { return winnerInfo; }
    public static List<String> recentLines() { return new ArrayList<>(recent); }

    public static long totalEntries() { long n = 0; for (long v : entries.values()) n += v; return n; }
    public static int playerCount() { return auction ? totals.size() : entries.size(); }
    public static String topBidder() { String b = null; long bv = 0; for (var e : bids().entrySet()) if (e.getValue() > bv) { bv = e.getValue(); b = e.getKey(); } return b; }
    public static long topBid() { long bv = 0; for (long v : bids().values()) bv = Math.max(bv, v); return bv; }

    private static Map<String, Long> bids() { return cfg.auctionMode == 0 ? totals : bestSingle; }

    public static String status() {
        if (state == State.IDLE) return notice.isEmpty() ? "No event running" : notice;
        if (state == State.RUNNING) {
            return (auction ? "Auction" : "Giveaway") + " running - " + clock(secondsLeft()) + " left - "
                    + (auction ? (topBidder() == null ? "no bids yet" : "top bid " + Tracker.money(topBid()) + " by " + topBidder())
                               : totalEntries() + " entries from " + entries.size() + " players");
        }
        return winnerName == null ? "Ended - nobody won" : "Winner: " + winnerName + "  (" + winnerInfo + ")";
    }

    public static String clock(long s) {
        long h = s / 3600, m = (s / 60) % 60, sec = s % 60;
        return h > 0 ? h + ":" + String.format("%02d:%02d", m, sec) : m + ":" + String.format("%02d", sec);
    }

    public static void start() {
        if (state == State.RUNNING) { notice = "An event is already running."; return; }
        Minecraft mc = Minecraft.getInstance();
        String p;
        if (cfg.prizeSource == 0) {
            if (mc.player == null) { notice = "Join a world first."; return; }
            ItemStack s = mc.player.getMainHandItem();
            if (s.isEmpty()) { notice = "Hold the prize item in your hand first (or choose 'Text from settings file')."; return; }
            p = (s.getCount() > 1 ? s.getCount() + "x " : "") + s.getHoverName().getString();
        } else {
            p = cfg.prizeText == null ? "" : cfg.prizeText.strip();
            if (p.isEmpty()) { notice = "The prize text in the settings file is empty."; return; }
        }
        prize = p; auction = cfg.typeIdx == 1;
        entries.clear(); totals.clear(); bestSingle.clear(); recent.clear();
        winnerName = null; winnerInfo = ""; notice = "";
        endAt = System.currentTimeMillis() + DURS[cfg.durIdx] * 1000L;
        state = State.RUNNING;
        log((auction ? "AUCTION" : "GIVEAWAY") + " started: " + prize + " (" + DUR_NAMES[cfg.durIdx] + ")");
    }

    public static void cancel() {
        if (state != State.RUNNING) return;
        log("Event cancelled: " + prize);
        state = State.IDLE; notice = "Event cancelled.";
    }

    public static void endNow() { if (state == State.RUNNING) finish(); }

    public static void clearWinner() { if (state == State.ENDED) { state = State.IDLE; notice = ""; } }

    public static void tick() {
        if (state == State.RUNNING && System.currentTimeMillis() >= endAt) finish();
        if (state == State.ENDED && System.currentTimeMillis() - winnerAt > 10 * 60_000L) { state = State.IDLE; notice = ""; }
    }

    // ================= payments =================
    public record Payment(String player, long amount) {}

    private static Payment match(List<Pattern> ps, String text) {
        if (text == null) return null;
        String t = text.strip();
        for (Pattern p : ps) {
            try {
                Matcher m = p.matcher(t);
                if (!m.matches()) continue;
                String player = m.group("player");
                long amount = parseAmount(m.group("amount"));
                if (player != null && amount > 0) return new Payment(player, amount);
            } catch (Exception ignored) {}
        }
        return null;
    }

    /** "Name paid you $5"  ->  (Name, 5). Only a full-line match counts, so fake chat lines are ignored. */
    public static Payment matchReceived(String text) { return match(PATTERNS, text); }
    /** "You paid Name $5"  ->  (Name, 5). */
    public static Payment matchSent(String text) { return match(SENT, text); }

    /** Called for every system message the server sends you. */
    public static void onMessage(String text, boolean overlay) {
        if (state != State.RUNNING || overlay || text == null) return;
        String t = text.strip();
        for (Pattern p : PATTERNS) {
            try {
                Matcher m = p.matcher(t);
                if (!m.matches()) continue;
                String player = m.group("player");
                long amount = parseAmount(m.group("amount"));
                if (player != null && amount > 0) { payment(player, amount); return; }
            } catch (Exception ignored) {}
        }
    }

    static long parseAmount(String s) {
        s = s.replace(",", "").trim();
        if (s.isEmpty()) return -1;
        double mult = 1;
        char last = Character.toLowerCase(s.charAt(s.length() - 1));
        if (Character.isLetter(last)) {
            switch (last) {
                case 'k' -> mult = 1e3; case 'm' -> mult = 1e6; case 'b' -> mult = 1e9; case 't' -> mult = 1e12;
                default -> { return -1; }
            }
            s = s.substring(0, s.length() - 1);
        }
        try { return Math.round(Double.parseDouble(s) * mult); } catch (NumberFormatException e) { return -1; }
    }

    private static void note(String line) { recent.addFirst(line); while (recent.size() > 8) recent.removeLast(); }

    private static void payment(String player, long amount) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && player.equalsIgnoreCase(mc.player.getName().getString())) return;
        if (!auction) {
            long price = PRICES[cfg.priceIdx];
            if (amount < price) { note(player + " paid " + Tracker.money(amount) + "  - too little (entry costs " + Tracker.money(price) + ")"); return; }
            long n = cfg.onePerPerson ? 1 : amount / price;
            if (cfg.onePerPerson && entries.containsKey(player)) { note(player + " paid " + Tracker.money(amount) + "  - already entered"); return; }
            entries.merge(player, n, Long::sum);
            note(player + " paid " + Tracker.money(amount) + "  -> " + n + (n == 1 ? " entry" : " entries"));
            log("ENTRY " + player + " paid " + amount + " -> " + n + " entries");
        } else {
            long total = totals.merge(player, amount, Long::sum);
            bestSingle.merge(player, amount, Math::max);
            note(player + " bid " + Tracker.money(amount) + "  (total " + Tracker.money(total) + ")");
            log("BID " + player + " paid " + amount + " (total " + total + ")");
        }
    }

    private static void finish() {
        if (!auction) {
            long total = totalEntries();
            if (total == 0) { winnerName = null; winnerInfo = "no entries"; }
            else {
                long pick = RND.nextLong(total), acc = 0;
                for (var e : entries.entrySet()) {
                    acc += e.getValue();
                    if (pick < acc) { winnerName = e.getKey(); break; }
                }
                winnerInfo = "drawn at random from " + total + " entries, " + entries.size() + " players";
            }
        } else {
            String best = null; long bv = 0;
            long min = MIN_BIDS[cfg.minBidIdx];
            for (var e : bids().entrySet()) if (e.getValue() >= min && e.getValue() > bv) { bv = e.getValue(); best = e.getKey(); }
            winnerName = best;
            winnerInfo = best == null ? "no bid reached the minimum" : "winning bid " + Tracker.money(bv);
        }
        state = State.ENDED; winnerAt = System.currentTimeMillis();
        log("RESULT " + (auction ? "auction" : "giveaway") + " '" + prize + "': " + (winnerName == null ? "no winner" : winnerName) + " - " + winnerInfo);
    }

    private static void log(String line) {
        try {
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            Files.writeString(LOG, stamp + "  " + line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {}
    }
}

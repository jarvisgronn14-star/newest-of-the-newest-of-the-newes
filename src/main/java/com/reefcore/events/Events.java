package com.reefcore.events;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.reefcore.tracker.Tracker;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads DonutSMP payment messages ("Name paid you $5" / "You paid Name $5") and hands them to the profit tracker,
 * the giveaway and the auction. Like the other Donut streamer mods, a payment only counts when the money is shown in
 * GREEN (how the server colours real payments); a viewer typing the same words in chat sends white text, so it's ignored.
 */
public final class Events {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("fishlads-events.json");
    private static final Path LOG = FabricLoader.getInstance().getConfigDir().resolve("fishlads-events-log.txt");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static final long[] DURS = { 60, 120, 300, 600, 900, 1800, 3600, 7200 };
    static final String[] DUR_NAMES = { "1 minute", "2 minutes", "5 minutes", "10 minutes", "15 minutes", "30 minutes", "1 hour", "2 hours" };
    static final long[] PRICES = { 1, 10, 100, 1000, 10_000, 100_000, 1_000_000 };
    static final long[] MIN_BIDS = { 1, 100, 1000, 10_000, 100_000, 1_000_000 };

    private static final String AMT = "\\$?\\s*(?<amount>[0-9][0-9,]*(?:\\.[0-9]+)?\\s?[kKmMbBtT]?)";
    private static final String LEAD = "(?:[^A-Za-z0-9\\s]+\\s*)?(?:\\[[^\\]]*\\]\\s*)*";
    private static final String NAME = "(?<player>[A-Za-z0-9_.]{3,17})";

    static class Saved {
        List<String> patterns = new ArrayList<>(List.of(
            LEAD + NAME + " (?:has )?(?:paid|payed|sent|gave|tipped) you " + AMT + "[.!]?",
            LEAD + "You (?:have )?(?:received|got) " + AMT + " from " + NAME + "[.!]?"
        ));
        List<String> sentPatterns = new ArrayList<>(List.of(
            LEAD + "You (?:have )?(?:paid|payed|sent|gave|tipped) " + NAME + " " + AMT + "[.!]?",
            LEAD + "You (?:paid|sent) " + AMT + " to " + NAME + "[.!]?"
        ));
        boolean requireGreen = true;
        // giveaway
        int gDur = 2, gPrice = 0, gPrizeSrc = 0; boolean gSingle = false; String gPrizeText = "My giveaway prize";
        // auction
        int aDur = 2, aMinBid = 0, aMode = 0, aPrizeSrc = 0; String aPrizeText = "My auction item";
    }

    static Saved cfg = new Saved();
    private static final List<Pattern> PATTERNS = new ArrayList<>();
    private static final List<Pattern> SENT = new ArrayList<>();
    private static final Pattern LOOKS = Pattern.compile("(?i)\\b(paid|payed|sent|gave|received)\\b");
    private static volatile String lastCheck = "No payment message seen yet.";
    private static final Deque<String> SEEN = new ArrayDeque<>();
    private static final Pattern MONEY = Pattern.compile("\\$\\s*[0-9]");

    /** The latest messages that looked like money, with what the mod decided - handy for fixing the format. */
    public static synchronized List<String> seen() { return new ArrayList<>(SEEN); }
    private static synchronized void see(String verdict, String text) {
        SEEN.addFirst(verdict + "  |  " + clip(text));
        while (SEEN.size() > 8) SEEN.removeLast();
    }

    public static final Event GIVEAWAY = new Event(false);
    public static final Event AUCTION = new Event(true);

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

    static void save() { try { Files.writeString(FILE, GSON.toJson(cfg)); } catch (Exception ignored) {} }

    private static void compile() {
        PATTERNS.clear(); SENT.clear();
        if (cfg.patterns != null) for (String p : cfg.patterns) { try { PATTERNS.add(Pattern.compile(p)); } catch (Exception ignored) {} }
        if (cfg.sentPatterns != null) for (String p : cfg.sentPatterns) { try { SENT.add(Pattern.compile(p)); } catch (Exception ignored) {} }
    }

    public static void openSettingsFile() {
        save();
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            String t = FILE.toAbsolutePath().toString();
            ProcessBuilder pb = os.contains("win") ? new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", t)
                    : os.contains("mac") ? new ProcessBuilder("open", t) : new ProcessBuilder("xdg-open", t);
            pb.start();
        } catch (Exception ignored) {}
    }

    public static void reloadSettings() { load(); lastCheck = "Settings reloaded."; }
    public static boolean requireGreen() { return cfg.requireGreen; }
    public static void setRequireGreen(boolean v) { cfg.requireGreen = v; save(); }
    public static String lastCheck() { return lastCheck; }

    public static void tick() { GIVEAWAY.tick(); AUCTION.tick(); }

    // ================= reading messages =================
    private record Match(String player, long amount, int amountStart) {}

    private static Match match(List<Pattern> ps, String t) {
        for (Pattern p : ps) {
            try {
                Matcher m = p.matcher(t);
                if (!m.matches()) continue;
                String player = m.group("player");
                long amount = parseAmount(m.group("amount"));
                if (player != null && amount > 0) return new Match(player, amount, m.start("amount"));
            } catch (Exception ignored) {}
        }
        return null;
    }

    static long parseAmount(String s) {
        s = s.replace(",", "").replace(" ", "").trim();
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

    private static boolean greenish(int rgb) {
        if (rgb < 0) return false;
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return g >= 150 && g > r + 50 && g > b + 50;
    }

    /** True if the amount in this message is drawn in green (real server payments are; typed chat text is white). */
    private static boolean isGreen(Component c, String full, int amountIndex) {
        List<Integer> cols = new ArrayList<>();
        c.visit((style, str) -> {
            TextColor tc = style.getColor();
            int v = tc == null ? -1 : tc.getValue();
            for (int i = 0; i < str.length(); i++) cols.add(v);
            return Optional.empty();
        }, Style.EMPTY);
        if (cols.size() != full.length()) {                 // can't line the letters up: accept if any part of it is green
            for (int v : cols) if (greenish(v)) return true;
            return false;
        }
        return amountIndex >= 0 && amountIndex < cols.size() && greenish(cols.get(amountIndex));
    }

    private static String clip(String s) { return s.length() > 70 ? s.substring(0, 70) + "..." : s; }

    /** Called for every message the server shows you. */
    public static void handle(Component message) {
        try {
            String full = message.getString();
            if (full == null) return;
            String t = full.strip();
            int lead = full.length() - full.stripLeading().length();
            Match in = match(PATTERNS, t);
            Match out = in == null ? match(SENT, t) : null;
            Match m = in != null ? in : out;
            boolean money = LOOKS.matcher(t).find() || MONEY.matcher(t).find();
            if (m == null) {
                if (money) { lastCheck = "Ignored - format not recognised: " + clip(t); see("NOT RECOGNISED", t); }
                return;
            }
            if (cfg.requireGreen && !isGreen(message, full, m.amountStart() + lead)) {
                lastCheck = "Ignored - not green, so it looks typed by a player: " + clip(t);
                see("IGNORED (not green)", t);
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && m.player().equalsIgnoreCase(mc.player.getName().getString())) { lastCheck = "Ignored - that's you."; see("IGNORED (that's you)", t); return; }
            if (in != null) {
                lastCheck = "Counted: " + m.player() + " paid you " + Tracker.money(m.amount());
                see("COUNTED +" + Tracker.money(m.amount()), t);
                Tracker.onPayment(true, m.player(), m.amount());
                GIVEAWAY.payment(m.player(), m.amount());
                AUCTION.payment(m.player(), m.amount());
            } else {
                lastCheck = "Counted: you paid " + m.player() + " " + Tracker.money(m.amount());
                see("COUNTED -" + Tracker.money(m.amount()), t);
                Tracker.onPayment(false, m.player(), m.amount());
            }
        } catch (Exception ignored) {}
    }

    static void log(String line) {
        try {
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            Files.writeString(LOG, stamp + "  " + line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {}
    }
}

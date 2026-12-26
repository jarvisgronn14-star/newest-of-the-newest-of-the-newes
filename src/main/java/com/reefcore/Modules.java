package com.reefcore;

import com.reefcore.mods.*;
import com.reefcore.mods.Module;
import com.reefcore.events.Events;
import com.reefcore.tracker.Tracker;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** The list of every module, in menu order. */
public final class Modules {
    private static final List<Module> ALL = new ArrayList<>();
    private static final List<HudModule> HUD = new ArrayList<>();
    private static final long START = System.currentTimeMillis();
    public static NowPlaying nowPlaying;
    public static EventHud giveawayHud, auctionHud;
    public static EasyPlace easyPlace;
    public static SchematicHud schematicHud;
    private static int slot = 0;   // default position slots for the small panels

    private Modules() {}

    private static int px() { return 140 + (slot / 12) * 130; }
    private static int py() { return 4 + (slot % 12) * 18; }

    private static void add(Module m) {
        ALL.add(m);
        if (m instanceof HudModule h) HUD.add(h);
    }

    /** Add a panel and give the next one a fresh default spot. */
    private static void addSlot(HudModule m) { add(m); slot++; }

    private static void lam(String id, String name, String desc, Section s, boolean on, String label,
                            java.util.function.Function<net.minecraft.client.Minecraft, String> f) {
        add(new LambdaHud(id, name, desc, s, px(), py(), on, label, f));
        slot++;
    }

    private static String cap(String s) {
        String t = s.toLowerCase().replace('_', ' ');
        return t.substring(0, 1).toUpperCase() + t.substring(1);
    }

    public static void init() {
        if (!ALL.isEmpty()) return;
        DateTimeFormatter clock = DateTimeFormatter.ofPattern("HH:mm");

        // ================= COMBAT =================
        add(new Combat.Cps(4, 22));
        add(new Combat.Keystrokes(4, 80));
        addSlot(new Combat.ComboCounter(px(), py()));
        addSlot(new Combat.ReachDisplay(px(), py()));
        addSlot(new Combat.AttackCooldown(px(), py()));
        addSlot(new Combat.HitCounter(px(), py()));
        addSlot(new Combat.LastDamage(px(), py()));
        addSlot(new Combat.KillCounter(px(), py()));
        addSlot(new Combat.CritIndicator(px(), py()));
        addSlot(new Combat.TargetInfo(px(), py()));
        addSlot(new Combat.TargetRange(px(), py()));
        addSlot(new Combat.TargetArmor(px(), py()));
        addSlot(new Combat.ClosestPlayer(px(), py()));
        addSlot(new Combat.NearbyPlayers(px(), py()));
        addSlot(new Combat.HurtTime(px(), py()));

        // ================= GEAR =================
        add(new Combat.ArmorStatus(4, 162));
        addSlot(new Utility.ArmorWarning(px(), py()));
        addSlot(new Utility.LowHealth(px(), py()));
        addSlot(new Utility.Potions(px(), py()));
        addSlot(new Combat.PvpItems(px(), py()));
        addSlot(new Combat.ArrowCounter(px(), py()));
        addSlot(new Combat.BowCharge(px(), py()));

        // ================= HUD =================
        add(new LambdaHud("fps", "FPS", "Frames per second.", Section.HUD, 4, 4, true, "FPS",
                mc -> String.valueOf(mc.getFps())));
        add(new LambdaHud("coords", "Coordinates", "Your X, Y and Z.", Section.HUD, 4, 40, true, "XYZ",
                mc -> (int) Math.floor(mc.player.getX()) + "  " + (int) Math.floor(mc.player.getY()) + "  " + (int) Math.floor(mc.player.getZ())));
        add(new LambdaHud("ping", "Ping", "Latency to the server.", Section.HUD, 4, 58, true, "Ping",
                mc -> {
                    if (mc.getConnection() == null) return "--";
                    var e = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                    return e == null ? "--" : e.getLatency() + " ms";
                }));
        lam("direction", "Direction", "Which way you're facing.", Section.HUD, false, "Facing", mc -> {
            Direction d = mc.player.getDirection();
            int yaw = (int) (((mc.player.getYRot() % 360) + 360) % 360);
            return cap(d.name()) + " (" + yaw + ")";
        });
        lam("biome", "Biome", "The biome you're standing in.", Section.HUD, false, "Biome", mc ->
                mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown").replace('_', ' '));
        lam("clock", "Real Clock", "The time in the real world.", Section.HUD, false, "Time", mc -> LocalTime.now().format(clock));
        lam("day", "Day Counter", "How many days the world has run.", Section.HUD, false, "Day", mc -> String.valueOf(mc.level.getGameTime() / 24000L + 1));
        addSlot(new Info.Speed(px(), py()));
        lam("server", "Server Address", "The server you're connected to.", Section.HUD, false, "Server", mc -> {
            var si = mc.getCurrentServer();
            return si == null ? "Singleplayer" : si.ip;
        });
        lam("memory", "Memory", "Game memory use.", Section.HUD, false, "RAM", mc -> {
            Runtime r = Runtime.getRuntime();
            return ((r.totalMemory() - r.freeMemory()) / 1048576L) + " / " + (r.maxMemory() / 1048576L) + " MB";
        });
        lam("players", "Player Count", "Players currently online.", Section.HUD, false, "Online", mc ->
                mc.getConnection() == null ? null : String.valueOf(mc.getConnection().getOnlinePlayers().size()));
        lam("weather", "Weather", "Clear, rain or storm.", Section.HUD, false, "Weather", mc ->
                mc.level.isThundering() ? "Storm" : (mc.level.isRaining() ? "Rain" : "Clear"));
        lam("light", "Light Level", "Light at your feet.", Section.HUD, false, "Light", mc -> String.valueOf(mc.level.getMaxLocalRawBrightness(mc.player.blockPosition())));
        lam("hunger", "Hunger", "Food and saturation.", Section.HUD, false, "Food", mc ->
                mc.player.getFoodData().getFoodLevel() + "  (sat " + String.format("%.1f", mc.player.getFoodData().getSaturationLevel()) + ")");
        lam("health", "Health", "Your hearts as a number.", Section.HUD, false, "HP", mc -> {
            float abs = mc.player.getAbsorptionAmount();
            return String.format("%.1f", mc.player.getHealth()) + (abs > 0 ? " +" + String.format("%.1f", abs) : "");
        });
        lam("xp", "XP Level", "Your experience level.", Section.HUD, false, "XP", mc -> String.valueOf(mc.player.experienceLevel));
        lam("air", "Air Meter", "Seconds of breath left while underwater.", Section.HUD, false, "Air", mc -> {
            int air = mc.player.getAirSupply(), max = mc.player.getMaxAirSupply();
            return air >= max ? null : String.format("%.1fs", air / 20.0);
        });
        lam("gamemode", "Game Mode", "Survival, creative and so on.", Section.HUD, false, "Mode", mc ->
                mc.gameMode == null ? null : cap(mc.gameMode.getPlayerMode().name()));
        lam("chunk", "Chunk", "Which chunk you're in.", Section.HUD, false, "Chunk", mc ->
                ((int) Math.floor(mc.player.getX()) >> 4) + ", " + ((int) Math.floor(mc.player.getZ()) >> 4));
        lam("portal", "Portal Coordinates", "Where you'd arrive through a nether portal.", Section.HUD, false, "Portal", mc -> {
            boolean nether = mc.level.dimension().identifier().getPath().equals("the_nether");
            double x = mc.player.getX(), z = mc.player.getZ();
            return nether ? ((int) Math.floor(x * 8)) + " " + ((int) Math.floor(z * 8)) : ((int) Math.floor(x / 8)) + " " + ((int) Math.floor(z / 8));
        });
        lam("session", "Session Timer", "How long you've been playing.", Section.HUD, false, "Session", mc -> {
            long s = (System.currentTimeMillis() - START) / 1000;
            return (s / 3600) + ":" + String.format("%02d", (s / 60) % 60) + ":" + String.format("%02d", s % 60);
        });
        lam("helditem", "Held Item", "Name of the item in your hand.", Section.HUD, false, "Holding", mc -> {
            ItemStack s = mc.player.getMainHandItem();
            return s.isEmpty() ? null : s.getHoverName().getString();
        });

        // ================= UTILITY =================
        add(new Utility.AutoSprint());
        add(new Utility.Zoom());
        lam("movement", "Movement Status", "Sprinting, sneaking or flying.", Section.UTILITY, false, "Move", mc ->
                mc.player.getAbilities().flying ? "Flying" : (mc.player.isShiftKeyDown() ? "Sneaking" : (mc.player.isSprinting() ? "Sprinting" : "Walking")));
        lam("itemcount", "Item Counter", "How many of your held item you carry.", Section.UTILITY, false, "Items", mc -> {
            ItemStack held = mc.player.getMainHandItem();
            if (held.isEmpty()) return null;
            int n = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.is(held.getItem())) n += s.getCount();
            }
            return n + "x " + held.getHoverName().getString();
        });
        lam("helddur", "Held Durability", "Uses left on the item in your hand.", Section.UTILITY, false, "Durability", mc -> {
            ItemStack s = mc.player.getMainHandItem();
            if (s.isEmpty() || !s.isDamageableItem()) return null;
            return (s.getMaxDamage() - s.getDamageValue()) + "/" + s.getMaxDamage();
        });
        lam("freeslots", "Free Slots", "Empty slots left in your inventory.", Section.UTILITY, false, "Free", mc -> {
            int n = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < 36; i++) if (inv.getItem(i).isEmpty()) n++;
            return String.valueOf(n);
        });

        // ================= MUSIC =================
        nowPlaying = new NowPlaying(250, 4);
        add(nowPlaying);

        // ================= TRACKER =================
        add(new TrackerHud("gb_wins", "Wins", "Payments you've received (and wins you log by hand).", 300, 40, true,
                () -> "Wins", () -> String.valueOf(Tracker.wins()), () -> 0));
        add(new TrackerHud("gb_losses", "Losses", "Payments you've sent (and losses you log by hand).", 300, 58, true,
                () -> "Losses", () -> String.valueOf(Tracker.losses()), () -> 0));
        add(new TrackerHud("gb_net", "Profit / Loss", "Money paid to you minus money you paid out - green is profit, red is loss.", 300, 76, true,
                () -> Tracker.net() >= 0 ? "Profit" : "Loss",
                () -> (Tracker.net() > 0 ? "+" : "") + Tracker.money(Tracker.net()),
                () -> Tracker.net() >= 0 ? 0xFF2ED47A : 0xFFEB5757));
        add(new TrackerHud("gb_rate", "Win Rate", "Share of your gambles that you won.", 300, 94, false,
                () -> "Win rate", Tracker::winRate, () -> 0));
        add(new TrackerHud("gb_wagered", "Total Moved", "All the money that has moved in either direction.", 300, 112, false,
                () -> "Wagered", () -> Tracker.money(Tracker.wagered()), () -> 0));
        add(new TrackerHud("gb_streak", "Streak", "Your current winning (W) or losing (L) streak.", 300, 130, false,
                () -> "Streak",
                () -> Tracker.streak() > 0 ? "W" + Tracker.streak() : (Tracker.streak() < 0 ? "L" + (-Tracker.streak()) : "-"),
                () -> Tracker.streak() > 0 ? 0xFF2ED47A : (Tracker.streak() < 0 ? 0xFFEB5757 : 0)));
        add(new TrackerHud("gb_bet", "Current Bet", "Your bet and what a win would pay.", 300, 148, false,
                () -> "Bet", () -> Tracker.money(Tracker.bet) + "  wins +" + Tracker.money(Tracker.winProfit()), () -> 0));

        add(new TrackerHud("gb_in", "Money In", "Total money people have paid you.", 300, 166, false,
                () -> "In", () -> "+" + Tracker.money(Tracker.received()), () -> 0xFF2ED47A));
        add(new TrackerHud("gb_out", "Money Out", "Total money you have paid out.", 300, 184, false,
                () -> "Out", () -> "-" + Tracker.money(Tracker.paidOut()), () -> 0xFFEB5757));

        add(new TopPayersHud(300, 202));

        // ================= EVENTS =================
        giveawayHud = new EventHud("giveawaytimer", "Giveaway Timer", "Countdown, prize and entries for your giveaway.", Section.EVENTS, Events.GIVEAWAY, 230, 46);
        add(giveawayHud);
        auctionHud = new EventHud("auctiontimer", "Auction Timer", "Countdown, prize and top bid for your auction.", Section.AUCTION, Events.AUCTION, 230, 100);
        add(auctionHud);

        // ================= BUILD =================
        easyPlace = new EasyPlace(250, 92);
        add(easyPlace);
        schematicHud = new SchematicHud(250, 110);
        add(schematicHud);
    }

    public static List<Module> all() { return ALL; }
    public static List<HudModule> hud() { return HUD; }

    public static List<Module> bySection(Section s) {
        List<Module> out = new ArrayList<>();
        for (Module m : ALL) if (m.section == s) out.add(m);
        return out;
    }
}

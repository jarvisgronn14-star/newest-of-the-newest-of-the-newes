package com.reefcore.gui;

import com.reefcore.Config;
import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Modules;
import com.reefcore.Section;
import com.reefcore.Theme;
import com.reefcore.Visuals;
import com.reefcore.look.Look;
import com.reefcore.mods.HudModule;
import com.reefcore.events.Event;
import com.reefcore.events.Events;
import com.reefcore.mods.Module;
import com.reefcore.schematic.Build;
import com.reefcore.spotify.Spotify;
import com.reefcore.tracker.Tracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** The Fishlads menu: section rail, module tiles, settings pages, per-module options and an Edit HUD mode. */
public class ReefScreen extends Screen {
    private static final int RAIL = 116;

    private static class Tile { int x, y, w, h; Module m; int ox, oy, ow, oh; }

    /** kinds: 0 toggle, 1 slider, 2 cycle, 3 button, 4 heading, 5 swatches, 7 choice, 8 preview */
    private static class Row {
        int x, y, w, h, kind;
        String label, btn;
        BooleanSupplier getB; Consumer<Boolean> setB;
        DoubleSupplier get01; DoubleConsumer set01;
        Supplier<String> text; Runnable click;
        IntSupplier sel; IntConsumer pick;
        Module m;
    }

    private Section current = Section.COMBAT;
    private boolean edit = false;
    private int scroll = 0, maxScroll = 0;
    private HudModule dragging;
    private int dragDX, dragDY;
    private Row draggingRow;
    private boolean modalSliding = false;
    private Module optionsFor;
    private int wx, wy, ww, wh;
    private final List<Tile> tiles = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Float> animMap = new HashMap<>();
    private long lastNs = 0;

    public ReefScreen() {
        super(Component.literal("Fishlads Client"));
        Sky.refresh();
    }

    // ---------------- small helpers ----------------
    private float anim(String key, float target, float dt) {
        float v = animMap.getOrDefault(key, target);
        v += (target - v) * Math.min(1f, dt * 14f);
        animMap.put(key, v);
        return v;
    }
    private int tw(String s) { return Fonts.width(font, s); }
    private void txt(GuiGraphics c, String s, int x, int y, int color) { Fonts.draw(c, font, s, x, y, color, false); }
    private void txs(GuiGraphics c, String s, int x, int y, int color) { Fonts.draw(c, font, s, x, y, color, true); }
    private void ctr(GuiGraphics c, String s, int cx, int y, int color) { Fonts.centered(c, font, s, cx, y, color, true); }
    private static boolean in(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private void drawSwitch(GuiGraphics ctx, int x, int y, float t) {
        int accent = Theme.accent();
        int w = 26, h = 14;
        Gfx.rrectGrad(ctx, x, y, w, h, 7,
                Gfx.lerp(0xFF4B3A82, Gfx.lighten(accent, 0.2f), t), Gfx.lerp(0xFF2C1F58, Gfx.darken(accent, 0.25f), t));
        int kx = x + 2 + (int) ((w - 14) * t);
        Gfx.rrect(ctx, kx, y + 3, 10, 10, 5, 0x44000000);
        Gfx.rrectGrad(ctx, kx, y + 2, 10, 10, 5, 0xFFFFFFFF, 0xFFD8CEF5);
    }

    // ---------------- layout ----------------
    private void layout() {
        ww = Math.min(width - 16, 560);
        wh = Math.min(height - 16, 320);
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
    }
    private int cx() { return wx + RAIL + 10; }
    private int cy() { return wy + 42; }
    private int cw() { return ww - RAIL - 20; }
    private int ch() { return wh - 42 - 8; }
    private int railStep() { return Math.max(14, Math.min(22, (wh - 50) / Section.values().length)); }
    private int railY(int i) { return wy + 44 + i * railStep(); }
    private int editX() { return wx + ww - 82; }
    private int editY() { return wy + 9; }

    // ---------------- module tiles ----------------
    private void buildTiles() {
        tiles.clear();
        int gap = 8, th = 50, tw = (cw() - gap) / 2;
        for (Module m : Modules.bySection(current)) { Tile t = new Tile(); t.m = m; tiles.add(t); }
        int nRows = (tiles.size() + 1) / 2;
        int total = nRows * (th + gap) - gap;
        maxScroll = Math.max(0, total - ch());
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        for (int k = 0; k < tiles.size(); k++) {
            Tile t = tiles.get(k);
            t.x = cx() + (k % 2) * (tw + gap);
            t.y = cy() + (k / 2) * (th + gap) - scroll;
            t.w = tw; t.h = th;
            if (t.m instanceof HudModule) {
                t.ow = tw("Options"); t.oh = 10;
                t.ox = t.x + 44; t.oy = t.y + 37;
            } else { t.ow = 0; t.oh = 0; }
        }
    }

    // ---------------- settings-page rows ----------------
    private void header(String t) { Row r = new Row(); r.kind = 4; r.label = t; rows.add(r); }
    private void toggleRow(String label, BooleanSupplier g, Consumer<Boolean> st) { Row r = new Row(); r.kind = 0; r.label = label; r.getB = g; r.setB = st; rows.add(r); }
    private void sliderRow(String label, DoubleSupplier g, DoubleConsumer st, Supplier<String> txt) { Row r = new Row(); r.kind = 1; r.label = label; r.get01 = g; r.set01 = st; r.text = txt; rows.add(r); }
    private void cycleRow(String label, Supplier<String> txt, Runnable c) { Row r = new Row(); r.kind = 2; r.label = label; r.text = txt; r.click = c; rows.add(r); }
    private void buttonRow(String label, String btn, Runnable c) { Row r = new Row(); r.kind = 3; r.label = label; r.btn = btn; r.click = c; rows.add(r); }
    private void swatchRow(String label, IntSupplier sel, IntConsumer pick) { Row r = new Row(); r.kind = 5; r.label = label; r.sel = sel; r.pick = pick; rows.add(r); }
    private void choiceRow(String label, BooleanSupplier sel, Runnable pick) { Row r = new Row(); r.kind = 7; r.label = label; r.getB = sel; r.click = pick; rows.add(r); }
    private void moduleRow(Module m) { Row r = new Row(); r.kind = 9; r.label = m.name; r.m = m; rows.add(r); }
    private void previewRow() { Row r = new Row(); r.kind = 8; r.label = ""; rows.add(r); }

    private void buildRows() {
        rows.clear();
        var o = Minecraft.getInstance().options;
        switch (current) {
            case VISUALS -> {
                header("Presets - set many options at once");
                buttonRow("Performance  (short distance, minimal particles)", "APPLY", () -> { Visuals.preset(0); Visuals.save(); });
                buttonRow("Balanced  (good looks, steady FPS)", "APPLY", () -> { Visuals.preset(1); Visuals.save(); });
                buttonRow("Cinematic  (far distance, full effects)", "APPLY", () -> { Visuals.preset(2); Visuals.save(); });
                header("Quality");
                cycleRow("Particles", () -> Visuals.enumName(o.particles()), () -> { Visuals.cycle(o.particles()); Visuals.save(); });
                toggleRow("View bobbing", () -> o.bobView().get(), v -> o.bobView().set(v));
                toggleRow("Entity shadows", () -> o.entityShadows().get(), v -> o.entityShadows().set(v));
                toggleRow("Smooth lighting", () -> o.ambientOcclusion().get(), v -> o.ambientOcclusion().set(v));
                header("Adjust");
                sliderRow("Field of view", () -> (o.fov().get() - 30) / 80.0,
                        v -> o.fov().set(30 + (int) Math.round(v * 80)), () -> String.valueOf(o.fov().get()));
                sliderRow("Brightness", () -> o.gamma().get(),
                        v -> o.gamma().set(v), () -> (int) Math.round(o.gamma().get() * 100) + "%");
                sliderRow("Render distance", () -> (o.renderDistance().get() - 2) / 30.0,
                        v -> o.renderDistance().set(2 + (int) Math.round(v * 30)), () -> o.renderDistance().get() + " chunks");
                sliderRow("Max FPS", () -> (o.framerateLimit().get() - 10) / 250.0,
                        v -> o.framerateLimit().set(10 + (int) Math.round(v * 25) * 10),
                        () -> o.framerateLimit().get() >= 260 ? "Unlimited" : String.valueOf(o.framerateLimit().get()));
                sliderRow("Entity distance", () -> (o.entityDistanceScaling().get() - 0.5) / 4.5,
                        v -> o.entityDistanceScaling().set(0.5 + v * 4.5), () -> Math.round(o.entityDistanceScaling().get() * 100) + "%");
                sliderRow("Mipmap levels (smooth distance)", () -> o.mipmapLevels().get() / 4.0,
                        v -> o.mipmapLevels().set((int) Math.round(v * 4)), () -> String.valueOf(o.mipmapLevels().get()));
                sliderRow("Biome blend", () -> o.biomeBlendRadius().get() / 7.0,
                        v -> o.biomeBlendRadius().set((int) Math.round(v * 7)), () -> String.valueOf(o.biomeBlendRadius().get()));
                sliderRow("FOV effects", () -> o.fovEffectScale().get(),
                        v -> o.fovEffectScale().set(v), () -> (int) Math.round(o.fovEffectScale().get() * 100) + "%");
                sliderRow("Distortion effects", () -> o.screenEffectScale().get(),
                        v -> o.screenEffectScale().set(v), () -> (int) Math.round(o.screenEffectScale().get() * 100) + "%");
            }
            case MUSIC -> {
                header("No login needed - it shows whatever is playing on this computer (Spotify app, YouTube in a browser, and so on).");
                header("Status: " + Spotify.status());
                header("Controls (they control whatever is playing)");
                buttonRow("Previous track", "PREVIOUS", Spotify::previous);
                buttonRow("Play / pause", "PLAY / PAUSE", Spotify::togglePlay);
                buttonRow("Next track", "NEXT", Spotify::next);
                header("HUD panel");
                moduleRow(Modules.nowPlaying);
                header("In-game keys:  [ previous    \\ play/pause    ] next   (change them in Controls)");
                header("Works on Windows, and on Linux if 'playerctl' is installed.");
            }
            case TRACKER -> {
                header("Automatic: when someone pays you it adds to your profit; when you pay someone it comes off.");
                toggleRow("Track payments automatically", () -> Tracker.auto, Tracker::setAuto);
                header("Record: " + Tracker.wins() + " payments in, " + Tracker.losses() + " out   -   net "
                        + (Tracker.net() > 0 ? "+" : "") + Tracker.money(Tracker.net()));
                header("Top payers (everything each person has paid you, added up)");
                List<Map.Entry<String, Long>> top = Tracker.topPayers(5);
                if (top.isEmpty()) header("nobody yet");
                for (int ti = 0; ti < top.size(); ti++) header((ti + 1) + ".  " + top.get(ti).getKey() + "   " + Tracker.money(top.get(ti).getValue()));
                header("Last message check: " + Events.lastCheck());
                header("Latest payments (newest first)");
                List<String> pays = Tracker.recent();
                if (pays.isEmpty()) header("none yet - they show up here when a payment message appears in chat");
                for (String l : pays) header(l);
                header("Messages the mod saw that looked like money (newest first) - if a payment isn't counted, send me these");
                List<String> seen = Events.seen();
                if (seen.isEmpty()) header("none yet - have someone /pay you $1");
                for (String l : seen) header(l);
                header("Stat panels on your screen");
                for (Module m : Modules.bySection(Section.TRACKER)) moduleRow(m);
                header("Manual entries, for bets that aren't /pay  (keys:  . = win    , = loss    = and - change the bet)");
                buttonRow("Log a WIN  (+" + Tracker.money(Tracker.winProfit()) + ")", "WIN", Tracker::win);
                buttonRow("Log a LOSS  (-" + Tracker.money(Tracker.bet) + ")", "LOSS", Tracker::loss);
                buttonRow("Undo the last entry", "UNDO", Tracker::undo);
                buttonRow("Bet: " + Tracker.money(Tracker.bet) + "   raise by " + Tracker.money(Tracker.step()), "RAISE", Tracker::betUp);
                buttonRow("Lower the bet by " + Tracker.money(Tracker.step()), "LOWER", Tracker::betDown);
                cycleRow("Bet step", () -> Tracker.money(Tracker.step()), Tracker::cycleStep);
                cycleRow("A manual win pays", () -> "profit = bet x " + Tracker.pay(), Tracker::cyclePay);
                buttonRow("Reset all gambling stats", "RESET", Tracker::reset);
                header("Payment messages must match a format in the settings file (Events page > OPEN FILE). Fake chat lines don't count.");
            }
            case EVENTS -> eventRows(Events.GIVEAWAY, Modules.giveawayHud);
            case AUCTION -> eventRows(Events.AUCTION, Modules.auctionHud);
            case BUILD -> {
                header("Schematic: " + Build.status);
                header("Put .litematic files in your Minecraft 'schematics' folder (the one Litematica uses).");
                buttonRow("Open the schematics folder", "OPEN", Build::openFolder);
                List<String> files = Build.files();
                if (files.isEmpty()) header("No schematics found in that folder yet.");
                for (int fi = 0; fi < Math.min(files.size(), 10); fi++) {
                    final String file = files.get(fi);
                    buttonRow(file, "LOAD", () -> Build.load(file));
                }
                buttonRow("Unload the schematic", "UNLOAD", Build::unload);
                header("Position - stand where the schematic's corner should be, then:");
                buttonRow("Put the schematic's corner where I'm standing", "SET HERE", Build::setOriginHere);
                buttonRow("Move east  (+X)", "+X", () -> Build.nudge(1, 0, 0));
                buttonRow("Move west  (-X)", "-X", () -> Build.nudge(-1, 0, 0));
                buttonRow("Move up  (+Y)", "+Y", () -> Build.nudge(0, 1, 0));
                buttonRow("Move down  (-Y)", "-Y", () -> Build.nudge(0, -1, 0));
                buttonRow("Move south  (+Z)", "+Z", () -> Build.nudge(0, 0, 1));
                buttonRow("Move north  (-Z)", "-Z", () -> Build.nudge(0, 0, -1));
                buttonRow("Rotate 90 degrees", "ROTATE", Build::rotate);
                header("Layers  (keys: Page Up / Page Down)");
                cycleRow("Show", Build::layerLabel, Build::cycleLayerMode);
                buttonRow("Next layer up", "UP", Build::layerUp);
                buttonRow("Next layer down", "DOWN", Build::layerDown);
                header("Easy Place - you place each block yourself, even in the air where the schematic is");
                moduleRow(Modules.easyPlace);
                moduleRow(Modules.schematicHud);
                toggleRow("Sparkles on blocks still to place", () -> Build.overlay, v -> { Build.overlay = v; Config.save(); });
                cycleRow("Sparkle distance", Build::radiusLabel, () -> { Build.cycleRadius(); Config.save(); });
                cycleRow("Placing speed", Build::speedLabel, () -> { Build.cycleSpeed(); Config.save(); });
                toggleRow("Right-click places when aiming at air", () -> Build.rightClick, v -> { Build.rightClick = v; Config.save(); });
                toggleRow("Place with nothing next to the spot (air place)", () -> Build.airPlace, v -> { Build.airPlace = v; Config.save(); });
                header("Hold the matching block, aim at the green sparkle, and right-click (or hold the Easy Place key, R by default).");
                header("It only ever places blocks the schematic asks for, within normal reach. Block direction is not copied.");
                header("Materials still needed");
                if (Build.materials.isEmpty()) header("none (or still counting)");
                for (String m : Build.materials) header(m);
                header("Some servers don't allow placement helpers - check the rules before using it on a server.");
            }
            case LOOK -> {
                header("One-click looks");
                buttonRow("Golden hour  (warm light, soft edges)", "APPLY", () -> { Look.preset(0); Config.save(); });
                buttonRow("Moody night  (starry, purple haze, fireflies)", "APPLY", () -> { Look.preset(1); Config.save(); });
                buttonRow("Winter  (snow falling, cool colours)", "APPLY", () -> { Look.preset(2); Config.save(); });
                buttonRow("Cinematic  (black bars, warm tint, soft edges)", "APPLY", () -> { Look.preset(3); Config.save(); });
                buttonRow("Reset everything on this page", "RESET", () -> { Look.preset(4); Config.save(); });
                header("Sky and time - only changes what YOU see, never the server");
                cycleRow("Time of day", Look::timeModeLabel, () -> { Look.cycleTimeMode(); Config.save(); });
                cycleRow("Locked time", Look::timeLabel, () -> { Look.cycleTime(); Config.save(); });
                cycleRow("Time-lapse speed", Look::speedLabel, () -> { Look.cycleSpeed(); Config.save(); });
                header("Weather");
                cycleRow("Weather on your screen", Look::weatherLabel, () -> { Look.cycleWeather(); Config.save(); });
                header("Atmosphere");
                cycleRow("Floating effect", Look::atmoLabel, () -> { Look.cycleAtmo(); Config.save(); });
                cycleRow("Amount", Look::densityLabel, () -> { Look.cycleDensity(); Config.save(); });
                header("Screen filter");
                cycleRow("Colour tint", Look::tintLabel, () -> { Look.cycleTint(); Config.save(); });
                sliderRow("Tint strength", () -> Look.tintStr / 100.0, v -> Look.tintStr = (int) Math.round(v * 100), () -> Look.tintStr + "%");
                sliderRow("Soft edges (vignette)", () -> Look.vignette / 100.0, v -> Look.vignette = (int) Math.round(v * 100), () -> Look.vignette + "%");
                sliderRow("Cinematic bars", () -> Look.bars / 30.0, v -> Look.bars = (int) Math.round(v * 30), () -> Look.bars == 0 ? "Off" : Look.bars + "%");
                header("Tip: for more control over graphics and speed, see the Visuals page.");
            }
            case SKY -> {
                header("Pick the sky behind this menu");
                List<String> names = Sky.names();
                for (int i = 0; i < names.size(); i++) {
                    final int idx = i;
                    choiceRow(names.get(i), () -> Theme.skyIndex == idx, () -> { Theme.skyIndex = idx; Config.save(); });
                }
                if (Sky.imageCount() == 0) header("Your own pictures: add sky1.png, sky2.png ... to the mod (see the guide).");
                else header("The last " + Sky.imageCount() + " in this list are your own pictures.");
            }
            case PACKS -> {
                header("MouseButtonEvent a pack to turn it on or off. The game reloads each time.");
                List<Pack> packs = Visuals.packs();
                if (packs.isEmpty()) header("No extra packs found. Put .zip packs in your resourcepacks folder, then Rescan.");
                for (Pack p : packs) {
                    final String id = p.getId();
                    toggleRow(p.getTitle().getString(), () -> Visuals.packOn(id), v -> Visuals.setPack(id, v));
                }
                buttonRow("Look for newly added packs", "RESCAN", Visuals::rescan);
                header("Shader packs need the Iris mod, which is separate from this.");
            }
            default -> {   // STYLE
                header("Accent colour");
                swatchRow("Colour", () -> Theme.accentIndex, i -> { Theme.accentIndex = i; Config.save(); });
                header("HUD panels");
                sliderRow("HUD size (all panels)", () -> (Theme.hudScale - 0.5) / 1.5,
                        v -> Theme.hudScale = 0.5f + (float) v * 1.5f, () -> Math.round(Theme.hudScale * 100) + "%");
                sliderRow("Panel opacity", () -> (Theme.opacity - 30) / 225.0,
                        v -> Theme.opacity = 30 + (int) Math.round(v * 225), () -> (Theme.opacity * 100 / 255) + "%");
                toggleRow("Text shadow", () -> Theme.shadow, v -> { Theme.shadow = v; Config.save(); });
                toggleRow("Smooth font", () -> Theme.smoothFont, v -> { Theme.smoothFont = v; Config.save(); });
                header("Preview");
                previewRow();
            }
        }
        int y = cy() - scroll, start = y;
        for (Row r : rows) {
            r.x = cx(); r.w = cw();
            r.h = r.kind == 4 ? 16 : (r.kind == 5 ? 30 : (r.kind == 8 ? 30 : 25));
            r.y = y;
            y += r.h + 5;
        }
        maxScroll = Math.max(0, (y - start - 5) - ch());
        scroll = Math.max(0, Math.min(maxScroll, scroll));
    }

    private void eventRows(Event ev, Module hud) {
        String kind = ev.isAuction() ? "auction" : "giveaway";
        header("Status: " + ev.status());
        header("Last payment check: " + Events.lastCheck());
        header("Set up");
        cycleRow("Timer length", ev::durationLabel, ev::cycleDuration);
        cycleRow("Prize comes from", ev::prizeSourceLabel, ev::cyclePrizeSource);
        if (ev.isAuction()) {
            cycleRow("A bid is (total adds up every payment)", ev::modeLabel, ev::cycleMode);
            cycleRow("Minimum bid", ev::minBidLabel, ev::cycleMinBid);
        } else {
            cycleRow("Every this much they pay you = 1 entry", ev::priceLabel, ev::cyclePrice);
            toggleRow("Only 1 entry per person (off = payments add up)", ev::onePerPerson, ev::setOnePerPerson);
        }
        buttonRow("Open the settings file (prize text, payment formats)", "OPEN FILE", Events::openSettingsFile);
        buttonRow("Reload settings after editing the file", "RELOAD", Events::reloadSettings);
        toggleRow("Only count green payment messages (stops fake chat)", Events::requireGreen, Events::setRequireGreen);
        header("Run it");
        buttonRow("Start the " + kind + " timer", "START", ev::start);
        buttonRow("End now and pick the winner", "END NOW", ev::endNow);
        buttonRow("Cancel with no winner", "CANCEL", ev::cancel);
        buttonRow("Hide the winner banner", "CLEAR", ev::clearWinner);
        header(ev.isAuction() ? "Leaderboard (highest total)" : "Leaderboard (most entries)");
        List<String> board = ev.leaderLines(5);
        if (board.isEmpty()) header("nobody yet");
        for (String l : board) header(l);
        header(ev.isAuction() ? "Bids so far (newest first)" : "Entries so far (newest first)");
        List<String> rec = ev.recentLines();
        if (rec.isEmpty()) header("none yet - payments show up here when viewers /pay you");
        for (String l : rec) header(l);
        header("On screen");
        moduleRow(hud);
        header("Payments are read straight from the server's /pay messages, only when shown in green. Everything is logged in config/fishlads-events-log.txt");
    }

    private static int sliderX(Row r) { return r.x + r.w - 100 - 64; }

    private void setRowSlider(Row r, double mx) {
        double v = Math.max(0, Math.min(1, (mx - sliderX(r)) / 100.0));
        r.set01.accept(v);
    }

    // ---------------- background ----------------
    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        if (edit) { ctx.fill(0, 0, width, height, 0x55000A12); return; }
        Sky.draw(ctx, width, height, (System.currentTimeMillis() % 1000000L) / 1000f, Theme.skyIndex);
    }

    // ---------------- render ----------------
    @Override
    public void render(GuiGraphics ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : Math.min(0.05f, (now - lastNs) / 1e9f);
        lastNs = now;

        super.render(ctx, mx, my, delta);
        layout();
        if (edit) { renderEdit(ctx, mx, my); return; }

        int accent = Theme.accent();
        int hx = optionsFor != null ? -1000 : mx, hy = optionsFor != null ? -1000 : my;

        // window: soft shadow, faint coloured glow, glass gradient, bright top edge
        Gfx.shadow(ctx, wx, wy, ww, wh, 10, 0x44);
        Gfx.glow(ctx, wx, wy, ww, wh, 10, accent & 0xFFFFFF, 0x34);
        Gfx.rrectGrad(ctx, wx, wy, ww, wh, 10, 0xCC241454, 0xD80E0624);
        ctx.fill(wx + 10, wy + 1, wx + ww - 10, wy + 2, 0x34FFFFFF);

        // rail
        Gfx.rrectGrad(ctx, wx, wy, RAIL, wh, 10, 0xE4180C38, 0xEA0A0420);
        ctx.fillGradient(wx + RAIL - 10, wy, wx + RAIL, wy + wh, 0xE4180C38, 0xEA0A0420);
        ctx.fill(wx + RAIL, wy + 10, wx + RAIL + 1, wy + wh - 10, 0x26FFFFFF);
        Fonts.drawBold(ctx, font, "FISHLADS", wx + 14, wy + 11, accent, true);
        txt(ctx, "CLIENT", wx + 14, wy + 23, Theme.DIM);
        ctx.fill(wx + 14, wy + 36, wx + RAIL - 14, wy + 37, 0x22FFFFFF);

        Section[] secs = Section.values();
        int step = railStep(), ih = step - 2, iw = RAIL - 16;
        for (int i = 0; i < secs.length; i++) {
            Section s = secs[i];
            boolean sel = s == current;
            boolean hov = in(hx, hy, wx + 8, railY(i), iw, ih);
            float hv = anim("rail" + i, (sel || hov) ? 1f : 0f, dt);
            int iy = railY(i);
            if (hv > 0.02f) Gfx.rrectGrad(ctx, wx + 8, iy, iw, ih, 6, Gfx.argb((int) (sel ? 0x58 : 0x30 * hv), s.color), Gfx.argb((int) (sel ? 0x22 : 0x14 * hv), s.color));
            if (sel) Gfx.rrect(ctx, wx + 8, iy + 3, 3, ih - 6, 1, s.color);
            int isz = Math.min(10, step - 7);
            Gfx.rrectGrad(ctx, wx + 16, iy + (ih - isz) / 2, isz, isz, 3, Gfx.lighten(s.color, 0.3f), Gfx.darken(s.color, 0.2f));
            txt(ctx, s.title, wx + 32, iy + (ih - 8) / 2, sel ? 0xFFFFFFFF : Gfx.lerp(Theme.DIM, 0xFFFFFFFF, hv));
        }

        // header
        Fonts.drawBold(ctx, font, current.title, cx(), wy + 10, 0xFFFFFFFF, true);
        txt(ctx, current.subtitle, cx(), wy + 23, Theme.DIM);
        boolean hovEdit = in(hx, hy, editX(), editY(), 72, 18);
        float he = anim("edit", hovEdit ? 1f : 0f, dt);
        Gfx.glow(ctx, editX(), editY(), 72, 18, 6, accent & 0xFFFFFF, (int) (0x2A + 0x30 * he));
        Gfx.rrectGrad(ctx, editX(), editY(), 72, 18, 6, Gfx.lighten(accent, 0.22f + 0.18f * he), Gfx.darken(accent, 0.28f));
        ctx.fill(editX() + 6, editY() + 1, editX() + 66, editY() + 2, 0x44FFFFFF);
        ctr(ctx, "Edit HUD", editX() + 36, editY() + 5, 0xFFFFFFFF);
        ctx.fill(cx(), wy + 36, cx() + cw(), wy + 37, 0x1EFFFFFF);

        if (current.hasModules()) { buildTiles(); renderTiles(ctx, hx, hy, dt); }
        else { buildRows(); renderRows(ctx, hx, hy, dt); }

        if (optionsFor != null) renderModal(ctx, mx, my);
    }

    private void renderTiles(GuiGraphics ctx, int mx, int my, float dt) {
        int accent = Theme.accent();
        ctx.enableScissor(cx() - 4, cy(), cx() + cw() + 4, cy() + ch());
        for (Tile t : tiles) {
            if (t.y + t.h < cy() - 4 || t.y > cy() + ch() + 4) continue;
            boolean hov = in(mx, my, t.x, t.y, t.w, t.h) && my >= cy() && my < cy() + ch();
            float hv = anim("h" + t.m.id, hov ? 1f : 0f, dt);
            float on = anim("o" + t.m.id, t.m.enabled ? 1f : 0f, dt);

            Gfx.shadow(ctx, t.x, t.y, t.w, t.h, 7, 0x2C);
            if (on > 0.02f) Gfx.glow(ctx, t.x, t.y, t.w, t.h, 7, accent & 0xFFFFFF, (int) (0x34 * on));
            Gfx.rrectGrad(ctx, t.x, t.y, t.w, t.h, 7,
                    Gfx.lerp(0x80342068, 0x9648308C, hv), Gfx.lerp(0x7A22134A, 0x8A301D68, hv));
            ctx.fill(t.x + 7, t.y + 1, t.x + t.w - 7, t.y + 2, 0x28FFFFFF);
            if (on > 0.02f) Gfx.rrect(ctx, t.x + 1, t.y + 8, 2, t.h - 16, 1, Gfx.argb((int) (255 * on), accent));

            // icon badge
            int bx = t.x + 9, by = t.y + 11, bs = 28;
            int ic = current.color | 0xFF000000;
            if (on > 0.02f) Gfx.glow(ctx, bx, by, bs, bs, 8, current.color & 0xFFFFFF, (int) (0x46 * on));
            Gfx.rrectGrad(ctx, bx, by, bs, bs, 8,
                    Gfx.lerp(0x68503A8C, Gfx.lighten(ic, 0.35f), on), Gfx.lerp(0x68261552, Gfx.darken(ic, 0.15f), on));
            ctx.fill(bx + 6, by + 1, bx + bs - 6, by + 2, 0x38FFFFFF);
            ctr(ctx, Gfx.initials(t.m.name), bx + bs / 2, by + 10, Gfx.lerp(0xFFFFFFFF, 0xFF140A2E, on));

            txs(ctx, Fonts.trim(font, t.m.name, t.w - 92), t.x + 44, t.y + 9, Theme.TEXT);
            txt(ctx, Fonts.trim(font, t.m.description, t.w - 54), t.x + 44, t.y + 22, Theme.DIM);
            drawSwitch(ctx, t.x + t.w - 34, t.y + 8, on);

            if (t.ow > 0) {
                boolean ho = in(mx, my, t.ox, t.oy - 1, t.ow, t.oh + 2);
                txt(ctx, "Options", t.ox, t.oy, ho ? 0xFFFFFFFF : Gfx.lighten(accent, 0.25f));
                if (ho) ctx.fill(t.ox, t.oy + 10, t.ox + t.ow, t.oy + 11, Gfx.argb(0xAA, 0xFFFFFF));
            }
        }
        ctx.disableScissor();
        scrollbar(ctx);
    }

    private void scrollbar(GuiGraphics ctx) {
        if (maxScroll <= 0) return;
        int barH = Math.max(18, ch() * ch() / (ch() + maxScroll));
        int barY = cy() + (int) ((ch() - barH) * (scroll / (float) maxScroll));
        Gfx.rrect(ctx, cx() + cw() + 3, barY, 3, barH, 1, 0x88FFFFFF);
    }

    private void renderRows(GuiGraphics ctx, int mx, int my, float dt) {
        int accent = Theme.accent();
        ctx.enableScissor(cx() - 4, cy(), cx() + cw() + 4, cy() + ch());
        int ri = 0;
        for (Row r : rows) {
            ri++;
            if (r.y + r.h < cy() - 4 || r.y > cy() + ch() + 4) continue;
            if (r.kind == 4) {
                txt(ctx, Fonts.trim(font, r.label, r.w), r.x, r.y + 4, Theme.DIM);
                continue;
            }
            boolean hov = in(mx, my, r.x, r.y, r.w, r.h) && my >= cy() && my < cy() + ch() && r.kind != 8;
            float hv = anim("r" + current.ordinal() + "_" + ri, hov ? 1f : 0f, dt);
            Gfx.shadow(ctx, r.x, r.y, r.w, r.h, 6, 0x22);
            Gfx.rrectGrad(ctx, r.x, r.y, r.w, r.h, 6, Gfx.lerp(0x7A342068, 0x9448308C, hv), Gfx.lerp(0x7022134A, 0x8A301D68, hv));
            ctx.fill(r.x + 6, r.y + 1, r.x + r.w - 6, r.y + 2, 0x22FFFFFF);
            int labelW = r.kind == 1 ? r.w - 200 : r.w - 90;
            if (r.kind != 8) txs(ctx, Fonts.trim(font, r.label, labelW), r.x + 12, r.y + (r.h - 9) / 2, Theme.TEXT);
            int midY = r.y + r.h / 2;
            switch (r.kind) {
                case 0 -> {
                    float on = anim("s" + current.ordinal() + "_" + ri, r.getB.getAsBoolean() ? 1f : 0f, dt);
                    drawSwitch(ctx, r.x + r.w - 34, midY - 7, on);
                }
                case 1 -> {
                    int tx = sliderX(r);
                    double v = Math.max(0, Math.min(1, r.get01.getAsDouble()));
                    Gfx.rrectGrad(ctx, tx, midY - 3, 100, 6, 3, 0xFF170E34, 0xFF2C1F52);
                    int fw = Math.max(6, (int) (100 * v));
                    Gfx.rrectGrad(ctx, tx, midY - 3, fw, 6, 3, Gfx.lighten(accent, 0.25f), accent);
                    int kx = tx + (int) (90 * v);
                    Gfx.glow(ctx, kx, midY - 5, 10, 10, 5, accent & 0xFFFFFF, 0x40);
                    Gfx.rrect(ctx, kx, midY - 4, 10, 10, 5, 0x44000000);
                    Gfx.rrectGrad(ctx, kx, midY - 5, 10, 10, 5, 0xFFFFFFFF, 0xFFD8CEF5);
                    String t = r.text.get();
                    txt(ctx, t, r.x + r.w - 10 - tw(t), midY - 4, Theme.DIM);
                }
                case 2 -> {
                    String t = r.text.get() + "  >";
                    txt(ctx, t, r.x + r.w - 10 - tw(t), midY - 4, Gfx.lighten(accent, 0.25f));
                }
                case 3 -> {
                    int bw = tw(r.btn) + 18, bx = r.x + r.w - 8 - bw, by = midY - 9;
                    Gfx.rrectGrad(ctx, bx, by, bw, 18, 7, Gfx.argb((int) (0x80 + 0x40 * hv), accent), Gfx.argb(0x48, accent));
                    ctr(ctx, r.btn, bx + bw / 2, by + 5, 0xFFFFFFFF);
                }
                case 5 -> {
                    int sel = r.sel.getAsInt();
                    for (int i = 0; i < Theme.ACCENTS.length; i++) {
                        int sx = r.x + r.w - 8 - (Theme.ACCENTS.length - i) * 26 + 4;
                        if (i == sel) Gfx.rrect(ctx, sx - 2, midY - 10, 26, 20, 6, 0xFFFFFFFF);
                        Gfx.rrectGrad(ctx, sx, midY - 8, 22, 16, 5, Gfx.lighten(Theme.ACCENTS[i], 0.25f), Gfx.darken(Theme.ACCENTS[i], 0.15f));
                    }
                }
                case 7 -> {
                    float on = anim("c" + current.ordinal() + "_" + ri, r.getB.getAsBoolean() ? 1f : 0f, dt);
                    int px = r.x + r.w - 22, py = midY - 7;
                    Gfx.rrectGrad(ctx, px, py, 14, 14, 7, 0xFF4B3A82, 0xFF2C1F58);
                    if (on > 0.02f) {
                        Gfx.glow(ctx, px + 3, py + 3, 8, 8, 4, accent & 0xFFFFFF, (int) (0x50 * on));
                        Gfx.rrect(ctx, px + 3, py + 3, 8, 8, 4, Gfx.argb((int) (255 * on), accent));
                    }
                }
                case 9 -> {
                    float on = anim("m" + r.m.id, r.m.enabled ? 1f : 0f, dt);
                    drawSwitch(ctx, r.x + r.w - 34, midY - 7, on);
                    if (r.m instanceof HudModule) {
                        String o = "Options";
                        int ox = r.x + r.w - 34 - 10 - tw(o);
                        boolean ho = in(mx, my, ox, midY - 5, tw(o), 11);
                        txt(ctx, o, ox, midY - 4, ho ? 0xFFFFFFFF : Gfx.lighten(accent, 0.25f));
                    }
                }
                case 8 -> {
                    String l = "FPS", v = "240";
                    int pw = tw(l) + tw(v) + 20;
                    Gfx.panel(ctx, r.x + 12, r.y + 6, pw, 17, accent, true);
                    Fonts.draw(ctx, font, l, r.x + 20, r.y + 10, accent, Theme.shadow);
                    Fonts.draw(ctx, font, v, r.x + 26 + tw(l), r.y + 10, Theme.TEXT, Theme.shadow);
                }
                default -> {}
            }
        }
        ctx.disableScissor();
        scrollbar(ctx);
    }

    // ---------------- per-module options ----------------
    private int[] modalBox() {
        int h = (optionsFor instanceof HudModule) ? 172 : 84;
        return new int[] { (width - 240) / 2, (height - h) / 2, 240, h };
    }

    private void renderModal(GuiGraphics ctx, int mx, int my) {
        int accent = Theme.accent();
        int[] b = modalBox();
        int x0 = b[0], y0 = b[1];
        ctx.fill(0, 0, width, height, 0x99000000);
        Gfx.shadow(ctx, x0, y0, b[2], b[3], 9, 0x55);
        Gfx.glow(ctx, x0, y0, b[2], b[3], 9, accent & 0xFFFFFF, 0x40);
        Gfx.rrectGrad(ctx, x0, y0, b[2], b[3], 9, 0xF2281658, 0xF2120A2C);
        ctx.fill(x0 + 9, y0 + 1, x0 + b[2] - 9, y0 + 2, 0x34FFFFFF);
        Fonts.drawBold(ctx, font, optionsFor.name, x0 + 14, y0 + 10, 0xFFFFFFFF, true);
        txt(ctx, Fonts.trim(font, optionsFor.description, b[2] - 28), x0 + 14, y0 + 25, Theme.DIM);

        int by;
        if (optionsFor instanceof HudModule h) {
            // show background
            Gfx.rrectGrad(ctx, x0 + 12, y0 + 42, 216, 22, 6, 0x66342068, 0x5C22134A);
            txs(ctx, "Show background", x0 + 22, y0 + 49, Theme.TEXT);
            drawSwitch(ctx, x0 + 12 + 216 - 34, y0 + 46, h.bg ? 1f : 0f);
            // size
            Gfx.rrectGrad(ctx, x0 + 12, y0 + 70, 216, 22, 6, 0x66342068, 0x5C22134A);
            txs(ctx, "Size", x0 + 22, y0 + 77, Theme.TEXT);
            int tx = x0 + 76, my2 = y0 + 81;
            double v = (h.scale - 0.5) / 1.5;
            Gfx.rrectGrad(ctx, tx, my2 - 3, 100, 6, 3, 0xFF170E34, 0xFF2C1F52);
            Gfx.rrectGrad(ctx, tx, my2 - 3, Math.max(6, (int) (100 * v)), 6, 3, Gfx.lighten(accent, 0.25f), accent);
            int kx = tx + (int) (90 * v);
            Gfx.rrect(ctx, kx, my2 - 4, 10, 10, 5, 0x44000000);
            Gfx.rrectGrad(ctx, kx, my2 - 5, 10, 10, 5, 0xFFFFFFFF, 0xFFD8CEF5);
            String pct = Math.round(h.scale * 100) + "%";
            txt(ctx, pct, x0 + 12 + 216 - 8 - tw(pct), y0 + 77, Theme.DIM);
            // colour
            txt(ctx, "Colour", x0 + 14, y0 + 100, Theme.DIM);
            for (int i = 0; i < 6; i++) {
                int sx = x0 + 12 + i * 36;
                boolean sel = (h.colorIdx + 1) == i;
                if (sel) Gfx.rrect(ctx, sx - 2, y0 + 112, 34, 20, 6, 0xFFFFFFFF);
                if (i == 0) {
                    Gfx.rrectGrad(ctx, sx, y0 + 114, 30, 16, 5, 0xFF54428A, 0xFF30225E);
                    ctr(ctx, "Auto", sx + 15, y0 + 118, 0xFFFFFFFF);
                } else {
                    Gfx.rrectGrad(ctx, sx, y0 + 114, 30, 16, 5, Gfx.lighten(Theme.ACCENTS[i - 1], 0.25f), Gfx.darken(Theme.ACCENTS[i - 1], 0.15f));
                }
            }
            by = y0 + 142;
            boolean hr = in(mx, my, x0 + 12, by, 110, 20);
            Gfx.rrectGrad(ctx, x0 + 12, by, 110, 20, 7, hr ? 0xFF4B3A82 : 0xFF3A2B66, 0xFF24174A);
            ctr(ctx, "Reset position", x0 + 12 + 55, by + 6, 0xFFFFFFFF);
        } else {
            by = y0 + 54;
        }
        boolean hc = in(mx, my, x0 + b[2] - 82, by, 70, 20);
        Gfx.glow(ctx, x0 + b[2] - 82, by, 70, 20, 7, accent & 0xFFFFFF, 0x30);
        Gfx.rrectGrad(ctx, x0 + b[2] - 82, by, 70, 20, 7, Gfx.lighten(accent, hc ? 0.35f : 0.2f), Gfx.darken(accent, 0.25f));
        ctr(ctx, "Done", x0 + b[2] - 47, by + 6, 0xFFFFFFFF);
    }

    private void setModalSize(double mx) {
        int[] b = modalBox();
        double v = Math.max(0, Math.min(1, (mx - (b[0] + 76)) / 100.0));
        ((HudModule) optionsFor).scale = Math.round((0.5f + (float) v * 1.5f) * 20f) / 20f;   // steps of 5%
    }

    private void clickModal(double mx, double my) {
        int[] b = modalBox();
        int x0 = b[0], y0 = b[1];
        if (!in(mx, my, x0, y0, b[2], b[3])) { optionsFor = null; Config.save(); return; }
        int by;
        if (optionsFor instanceof HudModule h) {
            if (in(mx, my, x0 + 12, y0 + 42, 216, 22)) { h.bg = !h.bg; Config.save(); return; }
            if (in(mx, my, x0 + 70, y0 + 70, 112, 22)) { modalSliding = true; setModalSize(mx); return; }
            for (int i = 0; i < 6; i++) {
                if (in(mx, my, x0 + 12 + i * 36, y0 + 114, 30, 16)) { h.colorIdx = i - 1; Config.save(); return; }
            }
            by = y0 + 142;
            if (in(mx, my, x0 + 12, by, 110, 20)) { h.x = h.defX; h.y = h.defY; h.scale = 1f; Config.save(); return; }
        } else {
            by = y0 + 54;
        }
        if (in(mx, my, x0 + b[2] - 82, by, 70, 20)) { optionsFor = null; Config.save(); }
    }

    // ---------------- edit HUD mode ----------------
    private void renderEdit(GuiGraphics ctx, int mx, int my) {
        ctr(ctx, "Drag a panel to move it  -  scroll over a panel to make it bigger or smaller", width / 2, 12, 0xFFFFFFFF);
        for (HudModule h : Modules.hud()) {
            if (!h.enabled) continue;
            int c = (h == dragging) ? 0xFFFFFFFF : Gfx.argb(0xCC, Theme.accent());
            int sw = h.sw(), sh = h.sh();
            ctx.fill(h.x - 1, h.y - 1, h.x + sw + 1, h.y, c);
            ctx.fill(h.x - 1, h.y + sh, h.x + sw + 1, h.y + sh + 1, c);
            ctx.fill(h.x - 1, h.y, h.x, h.y + sh, c);
            ctx.fill(h.x + sw, h.y, h.x + sw + 1, h.y + sh, c);
            String tag = h.name + "  " + Math.round(h.eff() * 100) + "%";
            int ty = h.y >= 12 ? h.y - 11 : h.y + sh + 2;
            Fonts.draw(ctx, font, tag, h.x, ty, 0xFFE9E0FF, true);
        }
        int bx = width / 2 - 48, by = height - 34;
        boolean hov = in(mx, my, bx, by, 96, 22);
        Gfx.glow(ctx, bx, by, 96, 22, 7, Theme.accent() & 0xFFFFFF, 0x30);
        Gfx.rrectGrad(ctx, bx, by, 96, 22, 7, Gfx.lighten(Theme.accent(), hov ? 0.35f : 0.2f), Gfx.darken(Theme.accent(), 0.25f));
        ctr(ctx, "Back to menu", width / 2, by + 7, 0xFFFFFFFF);
    }

    // ---------------- input ----------------
    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        if (click.button() != 0) return super.mouseClicked(click, doubled);
        double mx = click.x(), my = click.y();
        layout();

        if (edit) {
            if (in(mx, my, width / 2 - 48, height - 34, 96, 22)) { edit = false; Config.save(); return true; }
            for (int i = Modules.hud().size() - 1; i >= 0; i--) {
                HudModule h = Modules.hud().get(i);
                if (h.enabled && h.contains(mx, my)) {
                    dragging = h; dragDX = (int) mx - h.x; dragDY = (int) my - h.y;
                    return true;
                }
            }
            return true;
        }

        if (optionsFor != null) { clickModal(mx, my); return true; }

        Section[] secs = Section.values();
        for (int i = 0; i < secs.length; i++) {
            if (in(mx, my, wx + 8, railY(i), RAIL - 16, railStep() - 2)) { current = secs[i]; scroll = 0; return true; }
        }
        if (in(mx, my, editX(), editY(), 72, 18)) { edit = true; return true; }

        if (my < cy() || my >= cy() + ch()) return true;

        if (current.hasModules()) {
            buildTiles();
            for (Tile t : tiles) {
                if (!in(mx, my, t.x, t.y, t.w, t.h)) continue;
                if (t.ow > 0 && in(mx, my, t.ox, t.oy - 1, t.ow, t.oh + 2)) { optionsFor = t.m; return true; }
                t.m.enabled = !t.m.enabled;
                Config.save();
                return true;
            }
        } else {
            buildRows();
            clickRows(mx, my);
        }
        return true;
    }

    private void clickRows(double mx, double my) {
        for (Row r : rows) {
            if (r.kind == 4 || r.kind == 8 || !in(mx, my, r.x, r.y, r.w, r.h)) continue;
            switch (r.kind) {
                case 0 -> { r.setB.accept(!r.getB.getAsBoolean()); Visuals.save(); Config.save(); }
                case 1 -> {
                    int tx = sliderX(r);
                    if (mx >= tx - 6 && mx <= tx + 106) { draggingRow = r; setRowSlider(r, mx); }
                }
                case 5 -> {
                    int midY = r.y + r.h / 2;
                    for (int i = 0; i < Theme.ACCENTS.length; i++) {
                        int sx = r.x + r.w - 8 - (Theme.ACCENTS.length - i) * 26 + 4;
                        if (in(mx, my, sx, midY - 8, 22, 16)) { r.pick.accept(i); break; }
                    }
                }
                case 9 -> {
                    int ox = r.x + r.w - 34 - 10 - tw("Options");
                    if (r.m instanceof HudModule && in(mx, my, ox - 2, r.y, tw("Options") + 4, r.h)) optionsFor = r.m;
                    else { r.m.enabled = !r.m.enabled; Config.save(); }
                }
                default -> { if (r.click != null) r.click.run(); }
            }
            return;
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        if (edit && dragging != null) {
            dragging.x = Math.max(0, Math.min(width - dragging.sw(), (int) click.x() - dragDX));
            dragging.y = Math.max(0, Math.min(height - dragging.sh(), (int) click.y() - dragDY));
            return true;
        }
        if (modalSliding && optionsFor instanceof HudModule) { setModalSize(click.x()); return true; }
        if (draggingRow != null) { setRowSlider(draggingRow, click.x()); return true; }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (dragging != null || draggingRow != null || modalSliding) {
            if (draggingRow != null) Visuals.save();
            draggingRow = null; dragging = null; modalSliding = false;
            Config.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (edit) {
            for (int i = Modules.hud().size() - 1; i >= 0; i--) {
                HudModule h = Modules.hud().get(i);
                if (h.enabled && h.contains(mouseX, mouseY)) {
                    float s = h.scale + (float) verticalAmount * 0.05f;
                    h.scale = Math.round(Math.max(0.5f, Math.min(2f, s)) * 20f) / 20f;
                    Config.save();
                    return true;
                }
            }
            return true;
        }
        if (optionsFor == null) {
            scroll = (int) Math.max(0, Math.min(maxScroll, scroll - verticalAmount * 16));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void onClose() {
        if (optionsFor != null) { optionsFor = null; Config.save(); return; }
        if (edit) { edit = false; Config.save(); return; }
        Config.save();
        super.onClose();
    }

    @Override public boolean isPauseScreen() { return false; }
}

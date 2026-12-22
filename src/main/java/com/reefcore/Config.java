package com.reefcore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.reefcore.mods.HudModule;
import com.reefcore.mods.Module;
import com.reefcore.look.Look;
import com.reefcore.schematic.Build;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Config {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("reefcore.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static class Entry { public boolean enabled; public int x, y; public boolean bg = true; public int color = -1; public float scale = 1f; }
    public static class Root {
        public Map<String, Entry> modules = new LinkedHashMap<>();
        public int accent = 0;
        public int opacity = 150;
        public boolean shadow = true;
        public int sky = 8;
        public float hudScale = 1f;
        public boolean smoothFont = true;
        public boolean buildOverlay = true, buildAir = true, buildRight = true;
        public int buildRadius = 1, buildSpeed = 2;
        public int lookTimeMode = 0, lookTimeIdx = 4, lookSpeed = 2, lookWeather = 0, lookAtmo = 0, lookDensity = 1;
        public int lookTint = 0, lookTintStr = 40, lookVignette = 0, lookBars = 0;
    }

    private Config() {}

    public static void load() {
        try {
            if (!Files.exists(FILE)) return;
            Root r = GSON.fromJson(Files.readString(FILE), Root.class);
            if (r == null) return;
            Theme.accentIndex = r.accent;
            Theme.opacity = Math.max(30, Math.min(255, r.opacity));
            Theme.shadow = r.shadow;
            Theme.skyIndex = Math.max(0, r.sky);
            Theme.hudScale = Math.max(0.5f, Math.min(2f, r.hudScale));
            Theme.smoothFont = r.smoothFont;
            Look.timeMode = r.lookTimeMode; Look.timeIdx = r.lookTimeIdx; Look.speedIdx = r.lookSpeed; Look.weather = r.lookWeather;
            Look.atmo = r.lookAtmo; Look.density = r.lookDensity; Look.tint = r.lookTint; Look.tintStr = r.lookTintStr;
            Look.vignette = r.lookVignette; Look.bars = r.lookBars; Look.clamp();
            Build.overlay = r.buildOverlay; Build.airPlace = r.buildAir; Build.rightClick = r.buildRight;
            Build.radiusIdx = Math.max(0, Math.min(3, r.buildRadius)); Build.speedIdx = Math.max(0, Math.min(4, r.buildSpeed));
            if (r.modules == null) return;
            for (Module m : Modules.all()) {
                Entry e = r.modules.get(m.id);
                if (e == null) continue;
                m.enabled = e.enabled;
                if (m instanceof HudModule h) { h.x = e.x; h.y = e.y; h.bg = e.bg; h.colorIdx = e.color; h.scale = Math.max(0.5f, Math.min(2f, e.scale <= 0 ? 1f : e.scale)); }
            }
        } catch (Exception ex) {
            System.err.println("[Fishlads] Could not load config: " + ex);
        }
    }

    public static void save() {
        try {
            Root r = new Root();
            r.accent = Theme.accentIndex; r.opacity = Theme.opacity; r.shadow = Theme.shadow; r.sky = Theme.skyIndex; r.hudScale = Theme.hudScale; r.smoothFont = Theme.smoothFont;
            r.lookTimeMode = Look.timeMode; r.lookTimeIdx = Look.timeIdx; r.lookSpeed = Look.speedIdx; r.lookWeather = Look.weather;
            r.lookAtmo = Look.atmo; r.lookDensity = Look.density; r.lookTint = Look.tint; r.lookTintStr = Look.tintStr;
            r.lookVignette = Look.vignette; r.lookBars = Look.bars;
            r.buildOverlay = Build.overlay; r.buildAir = Build.airPlace; r.buildRight = Build.rightClick; r.buildRadius = Build.radiusIdx; r.buildSpeed = Build.speedIdx;
            for (Module m : Modules.all()) {
                Entry e = new Entry();
                e.enabled = m.enabled;
                if (m instanceof HudModule h) { e.x = h.x; e.y = h.y; e.bg = h.bg; e.color = h.colorIdx; e.scale = h.scale; }
                r.modules.put(m.id, e);
            }
            Files.writeString(FILE, GSON.toJson(r));
        } catch (Exception ex) {
            System.err.println("[Fishlads] Could not save config: " + ex);
        }
    }
}

package com.reefcore.spotify;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Shows whatever music is playing on your computer, with no account or login. On Windows it asks Windows' own
 * "now playing" service (the same one behind the volume pop-up), so it works for the Spotify app, YouTube or any
 * music site in a browser, and most other players. On Linux it uses playerctl if that's installed.
 * (The class keeps its old name so the rest of the client didn't need to change.)
 */
public final class Spotify {
    private static final Path DIR = FabricLoader.getInstance().getConfigDir();
    private static final Path SCRIPT = DIR.resolve("fishlads-media.ps1");
    private static final Path CMD = DIR.resolve("fishlads-media-cmd.txt");
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase().contains("win");
    private static final boolean LINUX = System.getProperty("os.name", "").toLowerCase().contains("linux");

    private static volatile String status = "Starting...";
    private static volatile String title = "", artist = "", source = "";
    private static volatile boolean playing = false, hasTrack = false;
    private static volatile long durationMs = 0, progressMs = 0, progressStamp = 0;

    private static Process proc;
    private static boolean started = false;
    private static final ScheduledExecutorService POOL = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "Fishlads-Music"); t.setDaemon(true); return t;
    });

    private Spotify() {}

    // ---------------- what the HUD reads ----------------
    public static String status() { return status; }
    public static boolean hasTrack() { return hasTrack; }
    public static boolean playing() { return playing; }
    public static String title() { return title; }
    public static String artist() { return artist; }
    public static String source() { return source; }
    public static long durationMs() { return durationMs; }
    public static long progressNow() {
        long p = progressMs + (playing ? System.currentTimeMillis() - progressStamp : 0);
        return Math.max(0, durationMs > 0 ? Math.min(durationMs, p) : p);
    }

    // ---------------- start ----------------
    public static synchronized void start() {
        if (started) return;
        started = true;
        if (WINDOWS) startWindows();
        else if (LINUX) POOL.scheduleWithFixedDelay(Spotify::pollLinux, 1, 1, TimeUnit.SECONDS);
        else status = "Music detection works on Windows and Linux.";
    }

    // ---------------- controls ----------------
    public static void next() { command("next", "next"); }
    public static void previous() { command("prev", "previous"); }
    public static void togglePlay() { command("toggle", "play-pause"); }

    private static void command(String winCmd, String linuxCmd) {
        POOL.execute(() -> {
            try {
                if (WINDOWS) Files.writeString(CMD, winCmd);
                else if (LINUX) new ProcessBuilder("playerctl", linuxCmd).start();
            } catch (Exception e) { status = "Couldn't send that to your music player."; }
        });
    }

    // ---------------- Windows: Windows' own "now playing" service, via PowerShell ----------------
    private static final String PS = """
param([string]$CmdFile)
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) {
  $m = $asTaskGeneric.MakeGenericMethod($type)
  $t = $m.Invoke($null, @($op))
  $t.Wait(-1) | Out-Null
  $t.Result
}
$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
function Best() {
  $best = $null
  foreach ($s in $mgr.GetSessions()) { if ($s.GetPlaybackInfo().PlaybackStatus -eq 4) { $best = $s; break } }
  if ($best -eq $null) { $best = $mgr.GetCurrentSession() }
  $best
}
$i = 0
while ($true) {
  $force = $false
  if (Test-Path $CmdFile) {
    $c = (Get-Content $CmdFile -Raw).Trim()
    Remove-Item $CmdFile -Force
    $s = Best
    if ($s -ne $null) {
      if ($c -eq 'next') { $null = Await ($s.TrySkipNextAsync()) ([bool]) }
      elseif ($c -eq 'prev') { $null = Await ($s.TrySkipPreviousAsync()) ([bool]) }
      elseif ($c -eq 'toggle') { $null = Await ($s.TryTogglePlayPauseAsync()) ([bool]) }
    }
    $force = $true
  }
  if ($force -or ($i % 4 -eq 0)) {
    try {
      $s = Best
      if ($s -ne $null) {
        $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
        $pi = $s.GetPlaybackInfo(); $tl = $s.GetTimelineProperties()
        $o = [ordered]@{ title = $p.Title; artist = $p.Artist; status = [int]$pi.PlaybackStatus; pos = [int64]$tl.Position.TotalMilliseconds; end = [int64]$tl.EndTime.TotalMilliseconds; app = $s.SourceAppUserModelId }
        Write-Output ($o | ConvertTo-Json -Compress)
      } else { Write-Output '{"none":true}' }
    } catch { Write-Output '{"none":true}' }
    [Console]::Out.Flush()
  }
  $i++
  Start-Sleep -Milliseconds 250
}
""";

    private static void startWindows() {
        POOL.execute(() -> {
            for (int attempt = 0; attempt < 4; attempt++) {
                try {
                    Files.writeString(SCRIPT, PS, StandardCharsets.UTF_8);
                    Files.deleteIfExists(CMD);
                    proc = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                            "-ExecutionPolicy", "Bypass", "-File", SCRIPT.toAbsolutePath().toString(),
                            "-CmdFile", CMD.toAbsolutePath().toString()).redirectErrorStream(false).start();
                    final Process p = proc;
                    Runtime.getRuntime().addShutdownHook(new Thread(p::destroyForcibly));
                    status = "Listening for music...";
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null) handleLine(line.trim());
                    }
                } catch (Exception e) {
                    status = "Couldn't start music detection (" + e.getClass().getSimpleName() + ")";
                }
                hasTrack = false;
                try { Thread.sleep(10_000); } catch (InterruptedException ignored) { return; }
            }
        });
    }

    private static void handleLine(String line) {
        if (line.isEmpty() || line.charAt(0) != '{') return;
        try {
            JsonObject o = JsonParser.parseString(line).getAsJsonObject();
            if (o.has("none")) { hasTrack = false; playing = false; status = "Nothing is playing on this computer"; return; }
            String t = o.has("title") && !o.get("title").isJsonNull() ? o.get("title").getAsString() : "";
            String a = o.has("artist") && !o.get("artist").isJsonNull() ? o.get("artist").getAsString() : "";
            int st = o.has("status") ? o.get("status").getAsInt() : 0;
            if (t.isBlank()) { hasTrack = false; status = "Nothing is playing on this computer"; return; }
            title = t; artist = a;
            playing = st == 4;
            progressMs = o.has("pos") ? Math.max(0, o.get("pos").getAsLong()) : 0;
            durationMs = o.has("end") ? Math.max(0, o.get("end").getAsLong()) : 0;
            progressStamp = System.currentTimeMillis();
            String app = o.has("app") && !o.get("app").isJsonNull() ? o.get("app").getAsString() : "";
            source = app.replaceAll("(?i)\\.exe$", "");
            hasTrack = true;
            status = "Playing from " + (source.isEmpty() ? "your computer" : source);
        } catch (Exception ignored) {}
    }

    // ---------------- Linux: playerctl ----------------
    private static void pollLinux() {
        try {
            Process p = new ProcessBuilder("playerctl", "metadata", "--format",
                    "{{status}}|||{{title}}|||{{artist}}|||{{position}}|||{{mpris:length}}").start();
            String out;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) { out = r.readLine(); }
            if (out == null || out.isBlank()) { hasTrack = false; playing = false; status = "Nothing is playing (needs playerctl)"; return; }
            String[] f = out.split("\\|\\|\\|", -1);
            if (f.length < 5 || f[1].isBlank()) { hasTrack = false; status = "Nothing is playing"; return; }
            playing = f[0].equalsIgnoreCase("Playing");
            title = f[1]; artist = f[2];
            progressMs = parseLong(f[3]) / 1000; durationMs = parseLong(f[4]) / 1000; progressStamp = System.currentTimeMillis();
            hasTrack = true; status = "Playing from your computer";
        } catch (Exception e) { hasTrack = false; status = "Install 'playerctl' to detect music on Linux"; }
    }

    private static long parseLong(String s) { try { return Long.parseLong(s.trim()); } catch (Exception e) { return 0; } }
}

package com.reefcore.spotify;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Talks to Spotify's Web API. You log in once in your browser (PKCE login, no password or secret
 * ever touches this mod). Your Client ID and the login token are kept in config/fishlads-spotify.json.
 */
public final class Spotify {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("fishlads-spotify.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int PORT = 8888;
    public static final String REDIRECT = "http://127.0.0.1:" + PORT + "/callback";
    private static final String SCOPES = "user-read-playback-state user-modify-playback-state user-read-currently-playing";

    private static class Saved { String clientId = ""; String refreshToken = ""; }

    private static String clientId = "", refreshToken = "";
    private static volatile String accessToken = "";
    private static volatile long expiresAt = 0;

    private static volatile String status = "Not connected";
    private static volatile String title = "", artist = "";
    private static volatile boolean playing = false, hasTrack = false;
    private static volatile long durationMs = 0, progressMs = 0, progressStamp = 0;

    private static final ScheduledExecutorService POOL = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "Fishlads-Spotify"); t.setDaemon(true); return t;
    });
    private static boolean started = false;

    private Spotify() {}

    // ---------------- what the HUD reads ----------------
    public static String status() { return status; }
    public static boolean hasTrack() { return hasTrack; }
    public static boolean playing() { return playing; }
    public static String title() { return title; }
    public static String artist() { return artist; }
    public static long durationMs() { return durationMs; }
    public static long progressNow() {
        long p = progressMs + (playing ? System.currentTimeMillis() - progressStamp : 0);
        return Math.max(0, Math.min(durationMs <= 0 ? p : durationMs, p));
    }

    // ---------------- start-up and saved settings ----------------
    public static synchronized void start() {
        if (started) return;
        started = true;
        loadFile();
        if (!refreshToken.isEmpty()) status = "Connecting...";
        POOL.scheduleWithFixedDelay(Spotify::pollSafe, 1, 2500, TimeUnit.MILLISECONDS);
    }

    private static void loadFile() {
        try {
            if (Files.exists(FILE)) {
                Saved s = GSON.fromJson(Files.readString(FILE), Saved.class);
                if (s != null) { clientId = s.clientId == null ? "" : s.clientId.trim(); refreshToken = s.refreshToken == null ? "" : s.refreshToken.trim(); }
            }
        } catch (Exception ignored) {}
    }

    private static void saveFile() {
        try {
            Saved s = new Saved(); s.clientId = clientId; s.refreshToken = refreshToken;
            Files.writeString(FILE, GSON.toJson(s));
        } catch (Exception ignored) {}
    }

    private static void ensureFile() {
        if (!Files.exists(FILE)) saveFile();
    }

    // ---------------- buttons in the menu ----------------
    public static void openSettingsFile() {
        loadFile(); ensureFile();
        openWithOs(FILE.toAbsolutePath().toString());
        status = "Paste your Client ID between the quotes, save the file, then press Connect.";
    }

    public static void disconnect() {
        refreshToken = ""; accessToken = ""; expiresAt = 0; hasTrack = false; playing = false;
        saveFile();
        status = "Not connected";
    }

    public static void next() { control("POST", "https://api.spotify.com/v1/me/player/next", false); }
    public static void previous() { control("POST", "https://api.spotify.com/v1/me/player/previous", false); }
    public static void togglePlay() {
        boolean wasPlaying = playing;
        control("PUT", wasPlaying ? "https://api.spotify.com/v1/me/player/pause" : "https://api.spotify.com/v1/me/player/play", true);
    }

    // ---------------- login (PKCE, via your own browser) ----------------
    public static void connect() {
        loadFile();
        if (clientId.isBlank()) { ensureFile(); status = "First add your Client ID: press 'Open settings file'."; return; }
        status = "Opening your browser...";
        POOL.execute(() -> {
            try {
                String verifier = randomString(64);
                String challenge = b64url(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
                String state = randomString(16);
                String url = "https://accounts.spotify.com/authorize?client_id=" + enc(clientId)
                        + "&response_type=code&redirect_uri=" + enc(REDIRECT) + "&scope=" + enc(SCOPES)
                        + "&code_challenge_method=S256&code_challenge=" + challenge + "&state=" + state;
                String code = null;
                try (ServerSocket ss = new ServerSocket(PORT, 4, InetAddress.getByName("127.0.0.1"))) {
                    ss.setSoTimeout(180_000);
                    openWithOs(url);
                    status = "Waiting for you to approve in your browser...";
                    for (int attempt = 0; attempt < 8 && code == null; attempt++) {
                        try (Socket s = ss.accept()) {
                            s.setSoTimeout(5000);
                            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                            String line = r.readLine();           // GET /callback?code=...&state=... HTTP/1.1
                            boolean isCallback = line != null && line.startsWith("GET /callback");
                            String query = "";
                            if (isCallback) {
                                int q = line.indexOf('?'), sp = line.indexOf(' ', 5);
                                if (q > 0 && sp > q) query = line.substring(q + 1, sp);
                            }
                            String got = param(query, "code"), gotState = param(query, "state"), err = param(query, "error");
                            boolean ok = got != null && state.equals(gotState);
                            String msg = ok ? "Connected! You can close this tab and go back to Minecraft."
                                    : (isCallback ? "Spotify login was cancelled or failed. You can close this tab." : "Waiting...");
                            byte[] body = ("<html><body style='font-family:sans-serif;background:#140a28;color:#f3eeff;text-align:center;padding-top:80px'><h2>Fishlads Client</h2><p>"
                                    + msg + "</p></body></html>").getBytes(StandardCharsets.UTF_8);
                            OutputStream o = s.getOutputStream();
                            o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\nContent-Length: " + body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                            o.write(body); o.flush();
                            if (ok) code = got;
                            else if (isCallback) { status = err != null ? "Spotify said: " + err : "Login failed - press Connect to try again."; return; }
                        }
                    }
                }
                if (code == null) { status = "Login did not finish - press Connect again."; return; }
                status = "Finishing login...";
                String form = "grant_type=authorization_code&code=" + enc(code) + "&redirect_uri=" + enc(REDIRECT)
                        + "&client_id=" + enc(clientId) + "&code_verifier=" + enc(verifier);
                JsonObject tok = postForm("https://accounts.spotify.com/api/token", form);
                if (tok == null || !tok.has("access_token")) { status = "Spotify refused the login. Check your Client ID and the Redirect URI."; return; }
                accessToken = tok.get("access_token").getAsString();
                expiresAt = System.currentTimeMillis() + tok.get("expires_in").getAsLong() * 1000L;
                if (tok.has("refresh_token")) refreshToken = tok.get("refresh_token").getAsString();
                saveFile();
                status = "Connected";
                pollSafe();
            } catch (SocketTimeoutException e) {
                status = "Login timed out - press Connect again.";
            } catch (java.net.BindException e) {
                status = "Port " + PORT + " is busy - close other programs using it and try again.";
            } catch (Exception e) {
                status = "Login failed: " + e.getClass().getSimpleName();
            }
        });
    }

    // ---------------- polling ----------------
    private static void pollSafe() {
        try { poll(); } catch (Throwable t) { status = "Can't reach Spotify"; }
    }

    private static boolean ensureToken() throws Exception {
        if (!accessToken.isEmpty() && System.currentTimeMillis() < expiresAt - 60_000) return true;
        if (refreshToken.isEmpty() || clientId.isEmpty()) return false;
        JsonObject tok = postForm("https://accounts.spotify.com/api/token",
                "grant_type=refresh_token&refresh_token=" + enc(refreshToken) + "&client_id=" + enc(clientId));
        if (tok == null || !tok.has("access_token")) {
            status = "Login expired - press Connect again.";
            refreshToken = ""; accessToken = ""; saveFile();
            return false;
        }
        accessToken = tok.get("access_token").getAsString();
        expiresAt = System.currentTimeMillis() + tok.get("expires_in").getAsLong() * 1000L;
        if (tok.has("refresh_token")) { refreshToken = tok.get("refresh_token").getAsString(); saveFile(); }
        return true;
    }

    private static void poll() throws Exception {
        if (refreshToken.isEmpty()) { hasTrack = false; return; }
        if (!ensureToken()) { hasTrack = false; return; }
        HttpURLConnection c = open("GET", "https://api.spotify.com/v1/me/player/currently-playing");
        int code = c.getResponseCode();
        if (code == 204) { hasTrack = false; playing = false; status = "Connected - start playing something in Spotify"; return; }
        if (code == 401) { expiresAt = 0; return; }
        if (code == 429) { status = "Spotify is rate limiting - slowing down"; return; }
        if (code != 200) { status = "Spotify error " + code; return; }
        JsonObject o = JsonParser.parseString(read(c.getInputStream())).getAsJsonObject();
        playing = o.has("is_playing") && o.get("is_playing").getAsBoolean();
        progressMs = o.has("progress_ms") && !o.get("progress_ms").isJsonNull() ? o.get("progress_ms").getAsLong() : 0;
        progressStamp = System.currentTimeMillis();
        JsonElement item = o.get("item");
        if (item != null && item.isJsonObject()) {
            JsonObject it = item.getAsJsonObject();
            title = it.has("name") ? it.get("name").getAsString() : "";
            durationMs = it.has("duration_ms") ? it.get("duration_ms").getAsLong() : 0;
            StringBuilder sb = new StringBuilder();
            if (it.has("artists") && it.get("artists").isJsonArray()) {
                JsonArray a = it.getAsJsonArray("artists");
                for (int i = 0; i < a.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(a.get(i).getAsJsonObject().get("name").getAsString());
                }
            } else if (it.has("show") && it.get("show").isJsonObject() && it.getAsJsonObject("show").has("name")) {
                sb.append(it.getAsJsonObject("show").get("name").getAsString());
            }
            artist = sb.toString();
            hasTrack = true;
        } else {
            hasTrack = false;      // an ad or something Spotify doesn't describe
        }
        status = "Connected";
    }

    private static void control(String method, String url, boolean optimisticToggle) {
        POOL.execute(() -> {
            try {
                if (refreshToken.isEmpty()) { status = "Not connected - press Connect first."; return; }
                if (!ensureToken()) return;
                HttpURLConnection c = open(method, url);
                c.setDoOutput(true);
                c.getOutputStream().close();                 // empty body, Content-Length: 0
                int code = c.getResponseCode();
                if (code == 403) status = "Spotify Premium is needed to control playback.";
                else if (code == 404) status = "No active Spotify device - open Spotify and press play once.";
                else if (code >= 200 && code < 300) {
                    if (optimisticToggle) { playing = !playing; progressStamp = System.currentTimeMillis(); }
                    status = "Connected";
                    POOL.schedule(Spotify::pollSafe, 500, TimeUnit.MILLISECONDS);
                } else status = "Spotify error " + code;
            } catch (Exception e) {
                status = "Can't reach Spotify";
            }
        });
    }

    // ---------------- small helpers ----------------
    private static HttpURLConnection open(String method, String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        c.setRequestProperty("Authorization", "Bearer " + accessToken);
        return c;
    }

    private static JsonObject postForm(String url, String form) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(8000); c.setReadTimeout(8000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        byte[] b = form.getBytes(StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(b.length);
        try (OutputStream o = c.getOutputStream()) { o.write(b); }
        int code = c.getResponseCode();
        InputStream in = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
        if (in == null) return null;
        try { return JsonParser.parseString(read(in)).getAsJsonObject(); } catch (Exception e) { return null; }
    }

    private static String read(InputStream in) throws Exception {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder(); String l;
            while ((l = r.readLine()) != null) sb.append(l);
            return sb.toString();
        }
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String b64url(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }

    private static String randomString(int n) {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~";
        SecureRandom r = new SecureRandom(); StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(chars.charAt(r.nextInt(chars.length())));
        return sb.toString();
    }

    private static String param(String query, String key) {
        for (String part : query.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0 && part.substring(0, eq).equals(key)) return URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8);
        }
        return null;
    }

    private static void openWithOs(String target) {
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            ProcessBuilder pb;
            if (os.contains("win")) pb = new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", target);
            else if (os.contains("mac")) pb = new ProcessBuilder("open", target);
            else pb = new ProcessBuilder("xdg-open", target);
            pb.start();
        } catch (Exception e) {
            status = "Couldn't open it for you. Open this by hand: " + target;
        }
    }
}

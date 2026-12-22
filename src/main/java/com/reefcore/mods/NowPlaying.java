package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import com.reefcore.spotify.Spotify;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Shows the song playing on your computer (Spotify, a browser, and so on), with a live progress bar. */
public class NowPlaying extends HudModule {
    public NowPlaying(int x, int y) {
        super("nowplaying", "Now Playing", "Whatever music is playing on your computer, with a progress bar.", Section.MUSIC, x, y, true);
        w = 150; h = 34;
    }

    @Override
    public void render(GuiGraphics ctx, Minecraft mc) {
        var f = mc.font;
        if (!Spotify.hasTrack()) {
            String t = "Music: " + Fonts.trim(f, Spotify.status(), 190);
            w = Fonts.width(f, t) + 22; h = 17;
            Gfx.panel(ctx, x, y, w, h, accent(), bg);
            Fonts.draw(ctx, f, t, x + 10, y + 4, Theme.DIM, Theme.shadow);
            return;
        }
        String title = Fonts.trim(f, Spotify.title(), 190);
        String artist = Fonts.trim(f, Spotify.artist(), 190);
        int tw = Math.max(Fonts.width(f, title), Fonts.width(f, artist));
        w = Math.max(130, tw + 38); h = 34;
        Gfx.panel(ctx, x, y, w, h, accent(), bg);

        long now = System.currentTimeMillis();       // little equaliser: moves while playing, flat when paused
        for (int i = 0; i < 3; i++) {
            int bh = Spotify.playing() ? 3 + (int) (6 * (0.5 + 0.5 * Math.sin(now / 170.0 + i * 1.7))) : 3;
            ctx.fill(x + 10 + i * 4, y + 17 - bh, x + 12 + i * 4, y + 17, accent());
        }
        Fonts.draw(ctx, f, title, x + 28, y + 5, Theme.TEXT, Theme.shadow);
        Fonts.draw(ctx, f, artist, x + 28, y + 16, Theme.DIM, false);

        long dur = Spotify.durationMs();
        float ratio = dur <= 0 ? 0f : Math.min(1f, Spotify.progressNow() / (float) dur);
        int bx = x + 10, bw = w - 20, by = y + h - 6;
        Gfx.rrect(ctx, bx, by, bw, 2, 1, 0x44FFFFFF);
        if (ratio > 0f) Gfx.rrect(ctx, bx, by, Math.max(2, (int) (bw * ratio)), 2, 1, accent());
    }
}

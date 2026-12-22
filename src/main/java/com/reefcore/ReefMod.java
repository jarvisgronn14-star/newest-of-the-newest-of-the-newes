package com.reefcore;

import com.reefcore.gui.ReefScreen;
import com.reefcore.mods.Combat;
import com.reefcore.mods.HudModule;
import com.reefcore.mods.Module;
import com.reefcore.events.Events;
import com.reefcore.look.Look;
import com.reefcore.schematic.Build;
import com.reefcore.spotify.Spotify;
import com.reefcore.tracker.Tracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.InteractionResult;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class ReefMod implements ClientModInitializer {
    public static KeyMapping menuKey;
    public static KeyMapping zoomKey;
    public static KeyMapping easyKey;
    private static KeyMapping layerUpKey, layerDownKey;
    private static KeyMapping spPrev, spPlay, spNext, gbWin, gbLoss, gbUp, gbDown;

    private static KeyMapping key(String name, int code, KeyMapping.Category cat) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping(name, InputConstants.Type.KEYSYM, code, cat));
    }

    @Override
    public void onInitializeClient() {
        Modules.init();
        Config.load();
        Spotify.start();
        Tracker.load();
        Events.load();
        // Payment messages arrive as system messages; only full matches of a payment format are counted.
        // Payment messages (DonutSMP: "Name paid you $5" / "You paid Name $5"). The reader checks they're green, i.e. real.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> { if (!overlay) Events.handle(message); });
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
            if (sender == null) Events.handle(message);      // a message with no player behind it; real player chat is never counted
        });

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("reefclient", "core"));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reefcore.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
        zoomKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reefcore.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, category));
        easyKey = key("key.reefcore.easy_place", GLFW.GLFW_KEY_R, category);
        layerUpKey = key("key.reefcore.layer_up", GLFW.GLFW_KEY_PAGE_UP, category);
        layerDownKey = key("key.reefcore.layer_down", GLFW.GLFW_KEY_PAGE_DOWN, category);
        spPrev = key("key.reefcore.sp_prev", GLFW.GLFW_KEY_LEFT_BRACKET, category);
        spPlay = key("key.reefcore.sp_play", GLFW.GLFW_KEY_BACKSLASH, category);
        spNext = key("key.reefcore.sp_next", GLFW.GLFW_KEY_RIGHT_BRACKET, category);
        gbWin = key("key.reefcore.gb_win", GLFW.GLFW_KEY_PERIOD, category);
        gbLoss = key("key.reefcore.gb_loss", GLFW.GLFW_KEY_COMMA, category);
        gbUp = key("key.reefcore.gb_up", GLFW.GLFW_KEY_EQUAL, category);
        gbDown = key("key.reefcore.gb_down", GLFW.GLFW_KEY_MINUS, category);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Events.tick();
            try { Build.tick(mc); } catch (Exception ignored) {}
            try { Look.tick(mc); } catch (Exception ignored) {}
            while (layerUpKey.consumeClick()) Build.layerUp();
            while (layerDownKey.consumeClick()) Build.layerDown();
            while (menuKey.consumeClick()) mc.setScreen(new ReefScreen());
            while (spPrev.consumeClick()) Spotify.previous();
            while (spPlay.consumeClick()) Spotify.togglePlay();
            while (spNext.consumeClick()) Spotify.next();
            while (gbWin.consumeClick()) Tracker.win();
            while (gbLoss.consumeClick()) Tracker.loss();
            while (gbUp.consumeClick()) Tracker.betUp();
            while (gbDown.consumeClick()) Tracker.betDown();
            for (Module m : Modules.all()) {
                try { m.onTick(mc); } catch (Exception ignored) {}
            }
        });

        // Screen filter (tint / vignette / bars): drawn first, so the HUD stays crisp on top of it
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("reefclient", "look"),
                (ctx, tickCounter) -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.player == null || mc.level == null) return;
                    try { Look.renderOverlay(ctx); } catch (Exception ignored) {}
                });

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("reefclient", "hud"),
                (ctx, tickCounter) -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.player == null || mc.level == null) return;
                    for (HudModule h : Modules.hud()) {
                        if (!h.enabled) continue;
                        // Draw the panel at the origin inside a scaled, moved coordinate space, then put it back.
                        int ox = h.x, oy = h.y;
                        var m = ctx.pose();
                        m.pushMatrix();
                        m.translate((float) ox, (float) oy);
                        float sc = h.eff();
                        m.scale(sc, sc);
                        h.x = 0; h.y = 0;
                        try { h.render(ctx, mc); } catch (Exception ignored) {}
                        finally { h.x = ox; h.y = oy; m.popMatrix(); }
                    }
                });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide()) {
                try { Combat.onAttack(player, entity, hit); } catch (Exception ignored) {}
            }
            return InteractionResult.PASS;
        });

        Runtime.getRuntime().addShutdownHook(new Thread(Config::save));
    }
}

package com.reefcore.mods;

import com.reefcore.Fonts;
import com.reefcore.Gfx;
import com.reefcore.Section;
import com.reefcore.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayDeque;
import java.util.Deque;

/** PvP overlays and trackers. They only read what the game already shows you. */
public final class Combat {
    private Combat() {}

    // shared state, updated by the attack event
    static int combo = 0, hits = 0, kills = 0;
    static long lastHit = 0;
    static double lastReach = -1;
    static LivingEntity lastTarget;          // for the kill counter
    static LivingEntity dmgTarget;           // for the last-damage readout
    static float dmgHp = 0, lastDamage = -1;

    public static void onAttack(Player player, Entity entity, HitResult hit) {
        if (!(entity instanceof LivingEntity le)) return;
        lastTarget = le;
        dmgTarget = le; dmgHp = le.getHealth();
        combo++; hits++;
        lastHit = System.currentTimeMillis();
        lastReach = (hit != null) ? player.getEyePosition().distanceTo(hit.getLocation()) : player.distanceTo(entity);
    }

    // ================= COMBAT =================

    public static class Cps extends TextHud {
        private final Deque<Long> left = new ArrayDeque<>(), right = new ArrayDeque<>();
        private boolean lastL, lastR;
        public Cps(int x, int y) { super("cps", "CPS", "Clicks per second (left | right).", Section.COMBAT, x, y, true); }

        @Override public void onTick(Minecraft mc) {
            long now = System.currentTimeMillis();
            boolean nl = false, nr = false;
            if (mc.screen == null) { nl = mc.options.keyAttack.isDown(); nr = mc.options.keyUse.isDown(); }
            if (nl && !lastL) left.add(now);
            if (nr && !lastR) right.add(now);
            lastL = nl; lastR = nr;
            while (!left.isEmpty() && now - left.peekFirst() > 1000) left.pollFirst();
            while (!right.isEmpty() && now - right.peekFirst() > 1000) right.pollFirst();
        }
        @Override protected String label() { return "CPS"; }
        @Override protected String value(Minecraft mc) { return left.size() + " | " + right.size(); }
    }

    public static class ComboCounter extends TextHud {
        private int lastHurt = 0;
        public ComboCounter(int x, int y) { super("combo", "Combo Counter", "Hits in a row without being hit back.", Section.COMBAT, x, y, true); }

        @Override public void onTick(Minecraft mc) {
            if (mc.player == null) return;
            int ht = mc.player.hurtTime;
            if (ht > lastHurt) combo = 0;            // you got hit: combo broken
            lastHurt = ht;
            if (System.currentTimeMillis() - lastHit > 3000) combo = 0;
        }
        @Override protected String label() { return "Combo"; }
        @Override protected String value(Minecraft mc) { return String.valueOf(combo); }
    }

    public static class ReachDisplay extends TextHud {
        public ReachDisplay(int x, int y) { super("reach", "Reach Display", "Distance of your last hit.", Section.COMBAT, x, y, true); }
        @Override protected String label() { return "Reach"; }
        @Override protected String value(Minecraft mc) { return lastReach < 0 ? "--" : String.format("%.2f", lastReach); }
    }

    public static class AttackCooldown extends HudModule {
        public AttackCooldown(int x, int y) { super("cooldown", "Attack Cooldown", "A bar that fills as your weapon recharges.", Section.COMBAT, x, y, false); w = 80; h = 14; }

        @Override public void render(GuiGraphics ctx, Minecraft mc) {
            float p = Math.max(0f, Math.min(1f, mc.player.getAttackStrengthScale(0f)));
            Gfx.panel(ctx, x, y, w, h, accent(), bg);
            Fonts.draw(ctx, mc.font, "ATK", x + 6, y + 3, accent(), Theme.shadow);
            int bx = x + 28, bw = w - 34;
            ctx.fill(bx, y + 4, bx + bw, y + 10, 0xFF10262F);
            ctx.fill(bx, y + 4, bx + (int) (bw * p), y + 10, p >= 1f ? 0xFF5AD06A : accent());
        }
    }

    public static class KillCounter extends TextHud {
        public KillCounter(int x, int y) { super("kills", "Kill Counter", "Finishing blows this session.", Section.COMBAT, x, y, false); }

        @Override public void onTick(Minecraft mc) {
            LivingEntity t = lastTarget;
            if (t != null && (t.getHealth() <= 0f || t.isRemoved())) {
                if (System.currentTimeMillis() - lastHit < 6000) kills++;
                lastTarget = null;
            }
        }
        @Override protected String label() { return "Kills"; }
        @Override protected String value(Minecraft mc) { return String.valueOf(kills); }
    }

    public static class HitCounter extends TextHud {
        public HitCounter(int x, int y) { super("hits", "Hit Counter", "Total hits you've landed this session.", Section.COMBAT, x, y, false); }
        @Override protected String label() { return "Hits"; }
        @Override protected String value(Minecraft mc) { return String.valueOf(hits); }
    }

    public static class LastDamage extends TextHud {
        public LastDamage(int x, int y) { super("lastdmg", "Damage Dealt", "How much health your last hit took off.", Section.COMBAT, x, y, false); }

        @Override public void onTick(Minecraft mc) {
            LivingEntity t = dmgTarget;
            if (t == null) return;
            float hp = t.getHealth();
            if (hp < dmgHp) lastDamage = dmgHp - hp;
            dmgHp = hp;
            if (t.isRemoved()) dmgTarget = null;
        }
        @Override protected String label() { return "Dmg"; }
        @Override protected String value(Minecraft mc) { return lastDamage < 0 ? "--" : String.format("%.1f", lastDamage); }
    }

    public static class CritIndicator extends TextHud {
        public CritIndicator(int x, int y) { super("crit", "Crit Indicator", "Shows when you're falling, so a hit would crit.", Section.COMBAT, x, y, false); }
        @Override protected String label() { return "Crit"; }
        @Override protected int accentColor() { return 0xFF2ED47A; }
        @Override protected String value(Minecraft mc) {
            var p = mc.player;
            boolean ok = !p.onGround() && p.getDeltaMovement().y < 0 && !p.onClimbable() && !p.isInWater()
                    && !p.isPassenger() && !p.getAbilities().flying;
            return ok ? "READY" : null;
        }
    }

    public static class TargetInfo extends HudModule {
        private String name; private float hp, max; private long seen;

        public TargetInfo(int x, int y) { super("target", "Target Info", "Name and health of what you're aiming at.", Section.COMBAT, x, y, false); w = 110; h = 26; }

        @Override public void render(GuiGraphics ctx, Minecraft mc) {
            long now = System.currentTimeMillis();
            Entity t = mc.crosshairPickEntity;
            if (t instanceof LivingEntity le) {
                name = le.getName().getString(); hp = le.getHealth(); max = Math.max(1f, le.getMaxHealth()); seen = now;
            }
            if (name == null || now - seen > 1500) return;
            String hpTxt = String.format("%.1f/%.0f", hp, max);
            w = Math.max(110, Fonts.width(mc.font, name) + Fonts.width(mc.font, hpTxt) + 24); h = 26;
            Gfx.panel(ctx, x, y, w, h, accent(), bg);
            Fonts.draw(ctx, mc.font, name, x + 6, y + 4, Theme.TEXT, Theme.shadow);
            Fonts.draw(ctx, mc.font, hpTxt, x + w - 6 - Fonts.width(mc.font, hpTxt), y + 4, Theme.DIM, Theme.shadow);
            float r = Math.max(0f, Math.min(1f, hp / max));
            int barW = w - 12;
            ctx.fill(x + 6, y + 16, x + 6 + barW, y + 21, 0xFF10262F);
            int col = r > 0.5f ? 0xFF5AD06A : (r > 0.25f ? 0xFFF2C94C : 0xFFEB5757);
            ctx.fill(x + 6, y + 16, x + 6 + (int) (barW * r), y + 21, col);
        }
    }

    public static class TargetRange extends TextHud {
        public TargetRange(int x, int y) { super("range", "Target Range", "Distance to what you're aiming at.", Section.COMBAT, x, y, false); }
        @Override protected String label() { return "Range"; }
        @Override protected String value(Minecraft mc) {
            Entity t = mc.crosshairPickEntity;
            return t == null ? null : String.format("%.1f", mc.player.distanceTo(t));
        }
    }

    public static class TargetArmor extends TextHud {
        public TargetArmor(int x, int y) { super("targetarmor", "Target Armor", "Armor points of what you're aiming at.", Section.COMBAT, x, y, false); }
        @Override protected String label() { return "Their armor"; }
        @Override protected String value(Minecraft mc) {
            return (mc.crosshairPickEntity instanceof LivingEntity le) ? String.valueOf(le.getArmorValue()) : null;
        }
    }

    public static class ClosestPlayer extends TextHud {
        public ClosestPlayer(int x, int y) { super("closest", "Closest Player", "The nearest other player and how far away.", Section.COMBAT, x, y, false); }
        @Override protected String label() { return "Nearest"; }
        @Override protected String value(Minecraft mc) {
            double best = 1e9; Player bp = null;
            for (Player p : mc.level.players()) {
                if (p == mc.player) continue;
                double d = mc.player.distanceTo(p);
                if (d < best) { best = d; bp = p; }
            }
            return bp == null ? null : bp.getName().getString() + "  " + String.format("%.1f", best) + "m";
        }
    }

    public static class NearbyPlayers extends TextHud {
        public NearbyPlayers(int x, int y) { super("nearby", "Nearby Players", "How many players are within 32 blocks.", Section.COMBAT, x, y, false); }
        @Override protected String label() { return "Near"; }
        @Override protected String value(Minecraft mc) {
            int n = 0;
            for (Player p : mc.level.players()) if (p != mc.player && mc.player.distanceTo(p) <= 32) n++;
            return String.valueOf(n);
        }
    }

    public static class HurtTime extends TextHud {
        public HurtTime(int x, int y) { super("hurttime", "Hurt Time", "Your damage-immunity ticks after a hit.", Section.COMBAT, x, y, false); }
        @Override protected String label() { return "Hurt"; }
        @Override protected String value(Minecraft mc) { return String.valueOf(Math.max(0, mc.player.hurtTime)); }
    }

    public static class Keystrokes extends HudModule {
        public Keystrokes(int x, int y) { super("keystrokes", "Keystrokes", "WASD, mouse buttons and jump.", Section.COMBAT, x, y, true); w = 60; h = 74; }

        private void key(GuiGraphics ctx, Minecraft mc, int kx, int ky, int kw, int kh, String label, KeyMapping kb) {
            boolean down = kb.isDown();
            Gfx.rrect(ctx, kx, ky, kw, kh, 3, down ? accent() : Theme.panelBg());
            int tw = Fonts.width(mc.font, label);
            Fonts.draw(ctx, mc.font, label, kx + (kw - tw) / 2, ky + (kh - 8) / 2 + 1, down ? 0xFF0B0D12 : Theme.TEXT, false);
        }

        @Override public void render(GuiGraphics ctx, Minecraft mc) {
            var o = mc.options;
            key(ctx, mc, x + 21, y,      18, 18, "W", o.keyUp);
            key(ctx, mc, x,      y + 20, 18, 18, "A", o.keyLeft);
            key(ctx, mc, x + 21, y + 20, 18, 18, "S", o.keyDown);
            key(ctx, mc, x + 42, y + 20, 18, 18, "D", o.keyRight);
            key(ctx, mc, x,      y + 40, 29, 16, "LMB", o.keyAttack);
            key(ctx, mc, x + 31, y + 40, 29, 16, "RMB", o.keyUse);
            key(ctx, mc, x,      y + 58, 60, 14, "SPACE", o.keyJump);
        }
    }

    // ================= GEAR =================

    public static class ArmorStatus extends HudModule {
        static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

        public ArmorStatus(int x, int y) { super("armor", "Armor Status", "Your armor with durability bars.", Section.GEAR, x, y, true); w = 18; h = 72; }

        @Override public void render(GuiGraphics ctx, Minecraft mc) {
            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack s = mc.player.getItemBySlot(SLOTS[i]);
                if (s.isEmpty()) continue;
                ctx.renderItem(s, x, y + i * 18);
                ctx.renderItemDecorations(mc.font, s, x, y + i * 18);
            }
        }
    }

    public static class PvpItems extends HudModule {
        private ItemStack[] icons;

        public PvpItems(int x, int y) { super("pvpitems", "PvP Items", "Totems, gapples, pearls, splash potions, crystals.", Section.GEAR, x, y, false); w = 122; h = 30; }

        private static int count(Minecraft mc, ItemStack ref, boolean gapple) {
            int n = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty()) continue;
                boolean match = gapple ? (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE)) : s.is(ref.getItem());
                if (match) n += s.getCount();
            }
            return n;
        }

        @Override public void render(GuiGraphics ctx, Minecraft mc) {
            if (icons == null) {
                icons = new ItemStack[] {
                    new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.ENDER_PEARL),
                    new ItemStack(Items.SPLASH_POTION), new ItemStack(Items.END_CRYSTAL) };
            }
            Gfx.panel(ctx, x, y, w, h, accent(), bg);
            for (int i = 0; i < icons.length; i++) {
                int n = count(mc, icons[i], i == 1);
                int ix = x + 5 + i * 23;
                ctx.renderItem(icons[i], ix, y + 1);
                String t = String.valueOf(n);
                Fonts.draw(ctx, mc.font, t, ix + 8 - Fonts.width(mc.font, t) / 2, y + 19, n > 0 ? Theme.TEXT : Theme.DIM, Theme.shadow);
            }
        }
    }

    public static class ArrowCounter extends TextHud {
        public ArrowCounter(int x, int y) { super("arrows", "Arrow Counter", "How many arrows you're carrying.", Section.GEAR, x, y, false); }
        @Override protected String label() { return "Arrows"; }
        @Override protected String value(Minecraft mc) {
            int n = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack s = inv.getItem(i);
                if (s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW)) n += s.getCount();
            }
            return String.valueOf(n);
        }
    }

    public static class BowCharge extends TextHud {
        public BowCharge(int x, int y) { super("bowcharge", "Bow Charge", "How far your bow or crossbow is drawn.", Section.GEAR, x, y, false); }
        @Override protected String label() { return "Draw"; }
        @Override protected String value(Minecraft mc) {
            if (!mc.player.isUsingItem()) return null;
            ItemStack a = mc.player.getUseItem();
            boolean bow = a.is(Items.BOW), xbow = a.is(Items.CROSSBOW);
            if (!bow && !xbow) return null;
            float p = Math.min(1f, mc.player.getTicksUsingItem() / (bow ? 20f : 25f));
            return (int) (p * 100) + "%";
        }
    }
}

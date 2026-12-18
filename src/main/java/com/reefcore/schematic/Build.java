package com.reefcore.schematic;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Schematic placing helper. You load a .litematic, set where it goes, and then place each block YOURSELF by aiming at
 * the spot it belongs. Sparkles mark the blocks still missing. Placing only ever happens at spots the schematic asks for,
 * within normal reach, and only when you hold the matching block.
 */
public final class Build {
    public static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("schematics");
    private static final int[] RADII = { 4, 6, 8, 10 };
    private static final int[] SPEEDS = { 2, 3, 4, 6, 8 };

    public static Schematic schem;
    public static BlockPos origin = BlockPos.ZERO;
    public static int rot = 0;
    public static boolean overlay = true, airPlace = true, rightClick = true;
    public static int radiusIdx = 1, speedIdx = 2, layerMode = 0, layer = 0;
    public static volatile String status = "No schematic loaded";
    public static int done = 0, total = 0;
    public static List<String> materials = new ArrayList<>();

    public record Target(BlockPos cell, Block block) {}
    public static Target target = null;

    private static int tickCount = 0, cooldown = 0;
    private static long cursor = 0;
    private static int scanDone = 0;
    private static final Map<Block, Integer> scanMissing = new HashMap<>();

    private Build() {}

    // ---------------- files ----------------
    public static List<String> files() {
        List<String> out = new ArrayList<>();
        try {
            Files.createDirectories(DIR);
            try (Stream<Path> s = Files.list(DIR)) {
                s.map(p -> p.getFileName().toString()).filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".litematic"))
                        .sorted(String.CASE_INSENSITIVE_ORDER).forEach(out::add);
            }
        } catch (IOException ignored) {}
        return out;
    }

    public static void openFolder() {
        try {
            Files.createDirectories(DIR);
            String os = System.getProperty("os.name", "").toLowerCase();
            String t = DIR.toAbsolutePath().toString();
            ProcessBuilder pb = os.contains("win") ? new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", t)
                    : os.contains("mac") ? new ProcessBuilder("open", t) : new ProcessBuilder("xdg-open", t);
            pb.start();
        } catch (Exception e) { status = "The folder is: " + DIR.toAbsolutePath(); }
    }

    public static void load(String file) {
        Minecraft mc = Minecraft.getInstance();
        try {
            Schematic s = Schematic.load(DIR.resolve(file));
            schem = s; rot = 0; layer = 0; layerMode = 0;
            if (mc.player != null) origin = mc.player.blockPosition();
            resetScan();
            status = "Loaded " + s.name + "  (" + s.total + " blocks, " + s.sx + " x " + s.sy + " x " + s.sz + ")";
        } catch (Exception e) {
            status = "Couldn't read " + file + " (" + e.getClass().getSimpleName() + ")";
        }
    }

    public static void unload() { schem = null; target = null; done = 0; total = 0; materials = new ArrayList<>(); status = "No schematic loaded"; }

    // ---------------- position, rotation, layers ----------------
    public static void setOriginHere() {
        var p = Minecraft.getInstance().player;
        if (p != null) { origin = p.blockPosition(); resetScan(); }
    }
    public static void nudge(int dx, int dy, int dz) { origin = origin.offset(dx, dy, dz); resetScan(); }
    public static void rotate() { rot = (rot + 1) % 4; resetScan(); }
    public static void layerUp() { if (schem != null) layer = Math.min(schem.sy - 1, layer + 1); }
    public static void layerDown() { layer = Math.max(0, layer - 1); }
    public static void cycleLayerMode() { layerMode = (layerMode + 1) % 3; }
    public static String layerLabel() {
        return layerMode == 0 ? "All layers" : (layerMode == 1 ? "Only layer " + (layer + 1) : "Layers up to " + (layer + 1));
    }

    // ---------------- settings ----------------
    public static String radiusLabel() { return RADII[radiusIdx] + " blocks"; }
    public static void cycleRadius() { radiusIdx = (radiusIdx + 1) % RADII.length; }
    public static String speedLabel() { return "every " + SPEEDS[speedIdx] + " ticks  (" + String.format(Locale.ROOT, "%.1f", 20.0 / SPEEDS[speedIdx]) + " per second)"; }
    public static void cycleSpeed() { speedIdx = (speedIdx + 1) % SPEEDS.length; }

    // ---------------- coordinates ----------------
    private static BlockPos toWorld(int lx, int ly, int lz) {
        int dx, dz;
        if (rot == 1) { dx = -lz; dz = lx; }
        else if (rot == 2) { dx = -lx; dz = -lz; }
        else if (rot == 3) { dx = lz; dz = -lx; }
        else { dx = lx; dz = lz; }
        return origin.offset(dx, ly, dz);
    }

    private static int[] toLocal(BlockPos p) {
        int dx = p.getX() - origin.getX(), dy = p.getY() - origin.getY(), dz = p.getZ() - origin.getZ();
        int lx, lz;
        if (rot == 1) { lx = dz; lz = -dx; }
        else if (rot == 2) { lx = -dx; lz = -dz; }
        else if (rot == 3) { lx = -dz; lz = dx; }
        else { lx = dx; lz = dz; }
        return new int[] { lx, dy, lz };
    }

    /** The block the schematic wants at this world position (respecting the layer filter), or null. */
    private static Block wanted(BlockPos p) {
        if (schem == null) return null;
        int[] l = toLocal(p);
        if (l[0] < 0 || l[1] < 0 || l[2] < 0 || l[0] >= schem.sx || l[1] >= schem.sy || l[2] >= schem.sz) return null;
        if (layerMode == 1 && l[1] != layer) return null;
        if (layerMode == 2 && l[1] > layer) return null;
        return schem.blockAt(l[0], l[1], l[2]);
    }

    // ---------------- every tick ----------------
    public static void tick(Minecraft mc) {
        if (cooldown > 0) cooldown--;
        target = null;
        if (schem == null || mc.player == null || mc.level == null) return;
        tickCount++;
        scanStep(mc);
        target = computeTarget(mc);
        if (overlay) {
            if (tickCount % 6 == 0) sparkles(mc);
            if (target != null && tickCount % 3 == 0) {
                BlockPos c = target.cell();
                mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 0, 0, 0);
            }
        }
    }

    private static Target computeTarget(Minecraft mc) {
        var p = mc.player;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double reach = p.blockInteractionRange(), limit = reach;
        HitResult hr = mc.hitResult;
        if (hr != null && hr.getType() == HitResult.Type.BLOCK) limit = Math.min(reach, eye.distanceTo(hr.getLocation()) + 0.05);
        BlockPos last = null;
        for (double t = 0.6; t <= limit; t += 0.1) {
            BlockPos c = BlockPos.containing(eye.add(look.scale(t)));
            if (c.equals(last)) continue;
            last = c;
            Block w = wanted(c);
            if (w == null) continue;
            BlockState ws = mc.level.getBlockState(c);
            if (ws.getBlock() == w) continue;                       // already built
            if (!ws.canBeReplaced()) continue;                      // something else is in the way
            if (p.getBoundingBox().intersects(new AABB(c))) continue;
            return new Target(c, w);
        }
        return null;
    }

    private static void sparkles(Minecraft mc) {
        int r = RADII[radiusIdx];
        BlockPos pc = mc.player.blockPosition();
        int count = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos c = pc.offset(dx, dy, dz);
                    Block w = wanted(c);
                    if (w == null) continue;
                    BlockState ws = mc.level.getBlockState(c);
                    if (ws.getBlock() == w || !ws.canBeReplaced()) continue;
                    mc.level.addParticle(ParticleTypes.END_ROD, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 0, 0, 0);
                    if (++count >= 160) return;
                }
            }
        }
    }

    // ---------------- progress (scanned a little each tick, so it never causes lag) ----------------
    private static void resetScan() { cursor = 0; scanDone = 0; scanMissing.clear(); }

    private static void scanStep(Minecraft mc) {
        long volume = (long) schem.sx * schem.sy * schem.sz;
        if (volume <= 0) return;
        int budget = 20000;
        while (budget-- > 0 && cursor < volume) {
            int lx = (int) (cursor % schem.sx);
            long q = cursor / schem.sx;
            int lz = (int) (q % schem.sz), ly = (int) (q / schem.sz);
            cursor++;
            Block b = schem.blockAt(lx, ly, lz);
            if (b == null) continue;
            if (mc.level.getBlockState(toWorld(lx, ly, lz)).getBlock() == b) scanDone++;
            else scanMissing.merge(b, 1, Integer::sum);
        }
        if (cursor >= volume) {
            done = scanDone; total = schem.total;
            List<String> m = new ArrayList<>();
            scanMissing.entrySet().stream().sorted(Map.Entry.<Block, Integer>comparingByValue(Comparator.reverseOrder())).limit(8)
                    .forEach(e -> m.add(e.getKey().getName().getString() + "  x" + e.getValue()));
            materials = m;
            resetScan();
        }
    }

    // ---------------- placing (you press the button; this places ONE block at the aimed schematic spot) ----------------
    public static void place(Minecraft mc) {
        Target t = target;
        if (t == null || cooldown > 0 || mc.player == null || mc.gameMode == null) return;
        var p = mc.player;
        if (p.getMainHandItem().getItem() != t.block().asItem()) return;
        BlockPos cell = t.cell();
        Vec3 look = p.getLookAngle();
        Direction best = null;
        double bestScore = -9;
        for (Direction d : Direction.values()) {
            BlockPos n = cell.relative(d);
            BlockState ns = mc.level.getBlockState(n);
            if (ns.isAir() || ns.canBeReplaced()) continue;
            if (!ns.isFaceSturdy(mc.level, n, d.getOpposite())) continue;
            double score = d.getStepX() * look.x + d.getStepY() * look.y + d.getStepZ() * look.z;
            if (score > bestScore) { bestScore = score; best = d; }
        }
        BlockHitResult hit = null;
        if (best != null) {                                           // normal placement against a neighbouring block
            BlockPos support = cell.relative(best);
            Direction face = best.getOpposite();
            Vec3 loc = Vec3.atCenterOf(support).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
            hit = new BlockHitResult(loc, face, support, false);
        } else if (airPlace) {                                        // nothing next to it: place it right where the schematic is
            hit = new BlockHitResult(Vec3.atCenterOf(cell), Direction.UP, cell, false);
        }
        if (hit == null) return;
        mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit);
        p.swing(InteractionHand.MAIN_HAND);
        cooldown = SPEEDS[speedIdx];
    }

    public static String hint() {
        if (schem == null) return "load a schematic";
        Target t = target;
        if (t == null) return "aim at the schematic";
        var p = Minecraft.getInstance().player;
        String name = t.block().getName().getString();
        return p != null && p.getMainHandItem().getItem() == t.block().asItem() ? "ready: " + name : "hold " + name;
    }
}

package com.reefcore.schematic;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A loaded .litematic: which block belongs at each position (orientation is ignored). */
public final class Schematic {
    private static final class Region {
        int ox, oy, oz, w, h, l;
        Block[] palette;   // null = air / unknown
        int[] data;
    }

    public final String name;
    public int sx, sy, sz;       // overall size
    public int total;            // number of non-air blocks
    private final List<Region> regions = new ArrayList<>();

    private Schematic(String name) { this.name = name; }

    private static int i(Object o) { return ((Number) o).intValue(); }

    private static Block resolve(String name) {
        try {
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id == null) return null;
            Block b = BuiltInRegistries.BLOCK.getValue(id);
            if (b == null || b.defaultBlockState().isAir()) return null;
            return b;
        } catch (Exception e) { return null; }
    }

    @SuppressWarnings("unchecked")
    public static Schematic load(Path p) throws Exception {
        String fn = p.getFileName().toString();
        Schematic s = new Schematic(fn.endsWith(".litematic") ? fn.substring(0, fn.length() - 10) : fn);
        Map<String, Object> root = (Map<String, Object>) Nbt.read(p);
        Map<String, Object> regs = (Map<String, Object>) root.get("Regions");
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Object ro : regs.values()) {
            Map<String, Object> r = (Map<String, Object>) ro;
            Map<String, Object> pos = (Map<String, Object>) r.get("Position");
            Map<String, Object> size = (Map<String, Object>) r.get("Size");
            int sxr = i(size.get("x")), syr = i(size.get("y")), szr = i(size.get("z"));
            Region g = new Region();
            g.w = Math.abs(sxr); g.h = Math.abs(syr); g.l = Math.abs(szr);
            g.ox = i(pos.get("x")) + (sxr < 0 ? sxr + 1 : 0);
            g.oy = i(pos.get("y")) + (syr < 0 ? syr + 1 : 0);
            g.oz = i(pos.get("z")) + (szr < 0 ? szr + 1 : 0);
            List<Object> pal = (List<Object>) r.get("BlockStatePalette");
            g.palette = new Block[pal.size()];
            for (int k = 0; k < pal.size(); k++) {
                Map<String, Object> ent = (Map<String, Object>) pal.get(k);
                g.palette[k] = resolve((String) ent.get("Name"));
            }
            long[] states = (long[]) r.get("BlockStates");
            long vol = (long) g.w * g.h * g.l;
            if (vol <= 0 || vol > 60_000_000L) continue;
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, pal.size() - 1)));
            long mask = (1L << bits) - 1;
            g.data = new int[(int) vol];
            for (int idx = 0; idx < vol; idx++) {
                long start = (long) idx * bits;
                int li = (int) (start >>> 6), off = (int) (start & 63);
                long v = states[li] >>> off;
                if (off + bits > 64 && li + 1 < states.length) v |= states[li + 1] << (64 - off);
                int pi = (int) (v & mask);
                g.data[idx] = pi < g.palette.length ? pi : 0;
                if (g.palette[g.data[idx]] != null) s.total++;
            }
            minX = Math.min(minX, g.ox); minY = Math.min(minY, g.oy); minZ = Math.min(minZ, g.oz);
            maxX = Math.max(maxX, g.ox + g.w); maxY = Math.max(maxY, g.oy + g.h); maxZ = Math.max(maxZ, g.oz + g.l);
            s.regions.add(g);
        }
        if (s.regions.isEmpty()) throw new IllegalStateException("empty schematic");
        for (Region g : s.regions) { g.ox -= minX; g.oy -= minY; g.oz -= minZ; }
        s.sx = maxX - minX; s.sy = maxY - minY; s.sz = maxZ - minZ;
        return s;
    }

    /** The block that belongs at this position (0,0,0 = corner of the schematic), or null for air/outside. */
    public Block blockAt(int x, int y, int z) {
        for (Region g : regions) {
            int lx = x - g.ox, ly = y - g.oy, lz = z - g.oz;
            if (lx < 0 || ly < 0 || lz < 0 || lx >= g.w || ly >= g.h || lz >= g.l) continue;
            Block b = g.palette[g.data[(ly * g.l + lz) * g.w + lx]];
            if (b != null) return b;
        }
        return null;
    }
}

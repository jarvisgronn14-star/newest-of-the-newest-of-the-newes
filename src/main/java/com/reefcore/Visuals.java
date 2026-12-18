package com.reefcore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.Pack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Everything the Visuals and Packs pages do to the game's own settings. */
public final class Visuals {
    private Visuals() {}

    public static void save() { Minecraft.getInstance().options.save(); }

    private static String pretty(String s) {
        String t = s.toLowerCase().replace('_', ' ');
        return t.substring(0, 1).toUpperCase() + t.substring(1);
    }

    public static String enumName(OptionInstance<?> o) {
        Object v = o.get();
        return v instanceof Enum<?> e ? pretty(e.name()) : String.valueOf(v);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void cycle(OptionInstance opt) {
        Object v = opt.get();
        if (v instanceof Enum e) {
            Object[] all = e.getDeclaringClass().getEnumConstants();
            opt.set(all[(e.ordinal() + 1) % all.length]);
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static void setEnum(OptionInstance opt, String name) {
        Object v = opt.get();
        if (v instanceof Enum e) {
            for (Object c : e.getDeclaringClass().getEnumConstants()) {
                if (((Enum) c).name().equalsIgnoreCase(name)) { opt.set(c); return; }
            }
        }
    }

    /** 0 = Performance, 1 = Balanced, 2 = Cinematic */
    public static void preset(int n) {
        var o = Minecraft.getInstance().options;
        if (n == 0) {
            setEnum(o.particles(), "MINIMAL");
            o.renderDistance().set(8);
            o.entityShadows().set(false);
            o.bobView().set(false);
            o.biomeBlendRadius().set(1);
            o.framerateLimit().set(260);
        } else if (n == 1) {
            setEnum(o.particles(), "ALL");
            o.renderDistance().set(12);
            o.entityShadows().set(true);
            o.bobView().set(true);
            o.biomeBlendRadius().set(2);
            o.framerateLimit().set(144);
        } else {
            setEnum(o.particles(), "ALL");
            o.renderDistance().set(24);
            o.entityShadows().set(true);
            o.bobView().set(true);
            o.biomeBlendRadius().set(5);
            o.fovEffectScale().set(1.0);
            o.screenEffectScale().set(1.0);
        }
    }

    // ---------------- resource packs ----------------
    public static List<Pack> packs() {
        PackRepository m = Minecraft.getInstance().getResourcePackRepository();
        List<Pack> out = new ArrayList<>();
        for (Pack p : m.getAvailablePacks()) {
            if (!p.isRequired() && !p.isFixedPosition()) out.add(p);
        }
        out.sort(Comparator.comparing((Pack p) -> p.getTitle().getString().toLowerCase()));
        return out;
    }

    public static boolean packOn(String id) {
        PackRepository m = Minecraft.getInstance().getResourcePackRepository();
        for (Pack p : m.getSelectedPacks()) {
            if (p.getId().equals(id)) return true;
        }
        return false;
    }

    public static void setPack(String id, boolean on) {
        Minecraft mc = Minecraft.getInstance();
        PackRepository m = mc.getResourcePackRepository();
        List<String> ids = new ArrayList<>();
        for (Pack p : m.getSelectedPacks()) ids.add(p.getId());
        ids.remove(id);
        if (on) ids.add(id);          // last in the list = highest priority
        m.setSelected(ids);
        mc.options.updateResourcePacks(m);   // saves the choice and reloads the game's resources
    }

    public static void rescan() {
        Minecraft.getInstance().getResourcePackRepository().reload();
    }
}

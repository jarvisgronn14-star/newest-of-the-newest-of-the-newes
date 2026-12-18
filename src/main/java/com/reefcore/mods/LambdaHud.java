package com.reefcore.mods;

import com.reefcore.Section;
import net.minecraft.client.Minecraft;

import java.util.function.Function;

/** Lets simple modules be declared in one line. Errors inside the lambda just hide the panel. */
public class LambdaHud extends TextHud {
    private final String label;
    private final Function<Minecraft, String> fn;

    public LambdaHud(String id, String name, String desc, Section s, int x, int y, boolean on,
                     String label, Function<Minecraft, String> fn) {
        super(id, name, desc, s, x, y, on);
        this.label = label; this.fn = fn;
    }

    @Override protected String label() { return label; }

    @Override protected String value(Minecraft mc) {
        try { return fn.apply(mc); } catch (Exception e) { return null; }
    }
}

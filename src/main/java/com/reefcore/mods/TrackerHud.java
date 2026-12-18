package com.reefcore.mods;

import com.reefcore.Section;
import net.minecraft.client.Minecraft;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** A one-line gambling stat panel whose text and colour come from the tracker. */
public class TrackerHud extends TextHud {
    private final Supplier<String> label, value;
    private final IntSupplier color;   // 0 = use the normal accent

    public TrackerHud(String id, String name, String desc, int x, int y, boolean on,
                      Supplier<String> label, Supplier<String> value, IntSupplier color) {
        super(id, name, desc, Section.TRACKER, x, y, on);
        this.label = label; this.value = value; this.color = color;
    }

    @Override protected String label() { return label.get(); }
    @Override protected String value(Minecraft mc) { return value.get(); }
    @Override protected int accentColor() { int c = color.getAsInt(); return c != 0 ? c : accent(); }
}

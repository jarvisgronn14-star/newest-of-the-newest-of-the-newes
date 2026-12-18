package com.reefcore.mods;

import com.reefcore.Section;
import net.minecraft.client.Minecraft;

public abstract class Module {
    public final String id, name, description;
    public final Section section;
    public boolean enabled;

    protected Module(String id, String name, String description, Section section, boolean on) {
        this.id = id; this.name = name; this.description = description; this.section = section; this.enabled = on;
    }

    /** Called every client tick, even when disabled, so modules can clean up. */
    public void onTick(Minecraft mc) {}
}

package com.reefcore.mods;

import com.reefcore.ReefMod;
import com.reefcore.Section;
import com.reefcore.schematic.Build;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;

/**
 * Easy Place (Litematica style): aim at where a schematic block belongs and place it yourself, even in mid-air.
 * Hold the Easy Place key, or just right-click while aiming at empty air.
 */
public class EasyPlace extends TextHud {
    public EasyPlace(int x, int y) {
        super("easyplace", "Easy Place", "Place schematic blocks where they belong, even in the air.", Section.BUILD, x, y, false);
    }

    @Override
    public void onTick(Minecraft mc) {
        if (!enabled || mc.player == null || mc.level == null || mc.gameMode == null || mc.screen != null) return;
        boolean key = ReefMod.easyKey != null && ReefMod.easyKey.isDown();
        boolean use = Build.rightClick && mc.options.keyUse.isDown() && mc.hitResult != null
                && mc.hitResult.getType() == HitResult.Type.MISS;
        if (key || use) Build.place(mc);
    }

    @Override protected String label() { return "Easy Place"; }
    @Override protected String value(Minecraft mc) { return Build.hint(); }
}

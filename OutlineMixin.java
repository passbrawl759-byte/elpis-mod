package com.elpisclient.mixin;

import com.elpisclient.ElpisModule;
import com.elpisclient.ModRegistry;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(WorldRenderer.class)
public class OutlineMixin {
    @ModifyVariable(method = "drawBlockOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private int elpis$color(int color) {
        if (!ModRegistry.isOn("block_outline")) return color;
        ElpisModule m = ModRegistry.get("block_outline");
        int c = m.s("rainbow").bool() ? java.awt.Color.HSBtoRGB(System.currentTimeMillis() % 4000 / 4000f, 0.8f, 1f) : m.s("color").color();
        return (int) (m.s("alpha").value * 2.55) << 24 | c & 0xFFFFFF;
    }
}

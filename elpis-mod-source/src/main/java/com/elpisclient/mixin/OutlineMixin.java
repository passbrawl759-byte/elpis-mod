package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(WorldRenderer.class)
public class OutlineMixin {
    @ModifyVariable(method = "drawBlockOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private int elpis$color(int color) {
        return ModRegistry.isOn("block_outline") ? ModRegistry.get("block_outline").s("color").color() : color;
    }
}

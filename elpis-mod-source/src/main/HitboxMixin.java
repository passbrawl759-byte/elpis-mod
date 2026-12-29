package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.client.render.debug.EntityHitboxDebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(EntityHitboxDebugRenderer.class)
public class HitboxMixin {
    @ModifyArg(method = "drawHitbox", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/DrawStyle;stroked(I)Lnet/minecraft/client/render/DrawStyle;", ordinal = 0), require = 0)
    private int elpis$color(int color) {
        return ModRegistry.isOn("hitboxes") ? ModRegistry.get("hitboxes").s("color").color() : color;
    }
}

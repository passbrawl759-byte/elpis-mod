package com.elpisclient.mixin;

import com.elpisclient.ElpisModule;
import com.elpisclient.ModRegistry;
import net.minecraft.client.render.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(CloudRenderer.class)
public class CloudMixin {
    @ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private int elpis$color(int color) {
        ElpisModule m = ModRegistry.get("clouds");
        if (!m.enabled || !m.s("tint").bool()) return color;
        // Garde la lumiere du moment (nuit, orage)
        float light = Math.max(color >> 16 & 255, Math.max(color >> 8 & 255, color & 255)) / 255f;
        int want = m.s("color").color();
        return color & 0xFF000000 | (int) ((want >> 16 & 255) * light) << 16 | (int) ((want >> 8 & 255) * light) << 8 | (int) ((want & 255) * light);
    }

    @ModifyVariable(method = "renderClouds", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private float elpis$height(float height) {
        ElpisModule m = ModRegistry.get("clouds");
        return m.enabled ? height + m.s("height").floatValue() : height;
    }
}

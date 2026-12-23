package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(FogRenderer.class)
public class FogMixin {
    @ModifyVariable(method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private float elpis$envStart(float value) {
        return elpis$far(value, 0, 1000000f);
    }

    @ModifyVariable(method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private float elpis$envEnd(float value) {
        return elpis$far(value, 1, 2000000f);
    }

    @ModifyVariable(method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 2, require = 0)
    private float elpis$renderStart(float value) {
        return elpis$far(value, 2, 1000000f);
    }

    @ModifyVariable(method = "applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V", at = @At("HEAD"), argsOnly = true, ordinal = 3, require = 0)
    private float elpis$renderEnd(float value) {
        return elpis$far(value, 3, 2000000f);
    }

    @Unique
    private static float elpis$far(float value, int index, float far) {
        MinecraftClient mc = MinecraftClient.getInstance();
        // Appele aussi pendant le demarrage, avant que le rendu existe
        if (mc == null || mc.gameRenderer == null || mc.gameRenderer.getCamera() == null) return value;
        boolean water = mc.gameRenderer.getCamera().getSubmersionType() == CameraSubmersionType.WATER;
        // 0 et 1 : brouillard du milieu (eau comprise), 2 et 3 : distance d'affichage
        if (water) return index < 2 && ModRegistry.isOn("clear_water") ? far : value;
        boolean air = mc.gameRenderer.getCamera().getSubmersionType() == CameraSubmersionType.NONE;
        return air && ModRegistry.isOn("fog_remover") ? far : value;
    }
}

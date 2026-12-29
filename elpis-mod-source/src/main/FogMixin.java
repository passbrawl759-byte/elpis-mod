package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import com.elpisclient.Visuals;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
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
        if (water) return index < 2 && ModRegistry.isOn("clear_water") ? elpis$more("clear_water", value, far) : value;
        boolean air = mc.gameRenderer.getCamera().getSubmersionType() == CameraSubmersionType.NONE;
        return air && ModRegistry.isOn("fog_remover") ? elpis$more("fog_remover", value, far) : value;
    }

    /** Distance multipliee, ou sans limite au maximum du reglage. */
    @Unique
    private static float elpis$more(String id, float value, float far) {
        float x = ModRegistry.get(id).s("distance").floatValue();
        return x >= 10 ? far : value * x;
    }

    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true, require = 0)
    private void elpis$horizon(Camera camera, float tickProgress, ClientWorld world, int viewDistance, float skyDarkness, CallbackInfoReturnable<Vector4f> info) {
        if (!ModRegistry.isOn("sky_color") || !ModRegistry.get("sky_color").s("horizon").bool()
                || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        Vector4f v = info.getReturnValue();
        int c = Visuals.sky(0xFF000000 | (int) (v.x * 255) << 16 | (int) (v.y * 255) << 8 | (int) (v.z * 255));
        info.setReturnValue(new Vector4f((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, v.w));
    }
}

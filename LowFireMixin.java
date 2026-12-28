package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameOverlayRenderer.class)
public class LowFireMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), require = 0)
    private static void elpis$lower(MatrixStack matrices, VertexConsumerProvider consumers, Sprite sprite, CallbackInfo ci) {
        matrices.push();
        if (ModRegistry.isOn("low_fire")) matrices.translate(0.0, -ModRegistry.get("low_fire").s("lower").value / 100, 0.0);
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"), require = 0)
    private static void elpis$restore(MatrixStack matrices, VertexConsumerProvider consumers, Sprite sprite, CallbackInfo ci) {
        matrices.pop();
    }

    @Redirect(method = "renderFloatingItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;scale(FFF)V"), require = 0)
    private void elpis$totem(MatrixStack matrices, float x, float y, float z) {
        float s = ModRegistry.isOn("totem_animation") ? ModRegistry.get("totem_animation").s("size").floatValue() / 100f : 1f;
        matrices.scale(x * s, y * s, z * s);
    }
}

package com.elpisclient.mixin;

import com.elpisclient.ExtraMods3;
import com.elpisclient.Zoom;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class LookMixin {
    @ModifyVariable(method = "changeLookDirection", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private double elpis$zoomX(double dx) {
        return (Object) this == MinecraftClient.getInstance().player ? dx * Zoom.mouseFactor() : dx;
    }

    @ModifyVariable(method = "changeLookDirection", at = @At("HEAD"), argsOnly = true, ordinal = 1, require = 0)
    private double elpis$zoomY(double dy) {
        return (Object) this == MinecraftClient.getInstance().player ? dy * Zoom.mouseFactor() : dy;
    }

    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true, require = 0)
    private void elpis$freelook(double dx, double dy, CallbackInfo ci) {
        if (!ExtraMods3.freelook || (Object) this != MinecraftClient.getInstance().player) return;
        ExtraMods3.yaw += (float) dx * 0.15f;
        ExtraMods3.pitch = Math.max(-90f, Math.min(90f, ExtraMods3.pitch + (float) dy * 0.15f));
        ci.cancel();
    }
}

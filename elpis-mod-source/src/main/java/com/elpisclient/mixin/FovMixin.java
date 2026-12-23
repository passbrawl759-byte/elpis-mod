package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class FovMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void elpis$fov(Camera camera, float tickProgress, boolean changingFov, CallbackInfoReturnable<Float> info) {
        if (!changingFov || !ModRegistry.isOn("fov")) return;
        float extra = ModRegistry.get("fov").s("extra").floatValue();
        info.setReturnValue(Math.max(10f, Math.min(170f, info.getReturnValue() + extra)));
    }
}

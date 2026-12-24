package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import com.elpisclient.Zoom;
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
        if (!changingFov) return;
        float fov = info.getReturnValue();
        if (ModRegistry.isOn("fov")) {
            float extra = ModRegistry.get("fov").s("extra").floatValue();
            fov = Math.max(10f, Math.min(170f, fov + extra));
        }
        // Calcule a chaque image : le zoom reste fluide
        info.setReturnValue(fov * Zoom.update());
    }
}

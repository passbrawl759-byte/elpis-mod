package com.elpisclient.mixin;

import com.elpisclient.ExtraMods3;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Camera.class)
public class FreeCameraMixin {
    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"), index = 0, require = 0)
    private float elpis$yaw(float yaw) {
        return ExtraMods3.freelook ? ExtraMods3.yaw : yaw;
    }

    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"), index = 1, require = 0)
    private float elpis$pitch(float pitch) {
        return ExtraMods3.freelook ? ExtraMods3.pitch : pitch;
    }
}

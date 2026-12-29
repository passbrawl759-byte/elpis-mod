package com.elpisclient.mixin;

import com.elpisclient.ElpisModule;
import com.elpisclient.ModRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class SwingMixin {
    @Inject(method = "getHandSwingDuration", at = @At("RETURN"), cancellable = true, require = 0)
    private void elpis$swing(CallbackInfoReturnable<Integer> info) {
        ElpisModule m = ModRegistry.get("swing_speed");
        if (m == null || !m.enabled || (Object) this != MinecraftClient.getInstance().player) return;
        float speed = m.s("speed").floatValue() / 100f;
        info.setReturnValue(Math.max(1, Math.round(info.getReturnValue() / speed)));
    }
}

package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public class NametagMixin {
    @Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void elpis$nametag(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> info) {
        if (entity instanceof PlayerEntity && ModRegistry.isOn("nametag_style")
                && ModRegistry.get("nametag_style").s("mode").intValue() == 0) info.setReturnValue(false);
    }
}

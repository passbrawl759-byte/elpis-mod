package com.elpisclient.mixin;

import com.elpisclient.ElpisModule;
import com.elpisclient.ModRegistry;
import net.minecraft.client.MinecraftClient;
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
        ElpisModule m = ModRegistry.get("nametag_style");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!m.enabled || !(entity instanceof PlayerEntity)) return;
        if (entity == mc.player) {
            if (m.s("own").bool() && !mc.options.hudHidden && !mc.options.getPerspective().isFirstPerson() && mc.currentScreen == null) info.setReturnValue(true);
        } else if (m.s("mode").intValue() == 0 || distance > m.s("range").value * m.s("range").value) {
            info.setReturnValue(false);
        }
    }
}

package com.elpisclient.mixin;

import com.elpisclient.ElpisModule;
import com.elpisclient.ModRegistry;
import com.elpisclient.Visuals;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HandMixin {
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), require = 0)
    private void elpis$move(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing, ItemStack item, float equip,
            MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        matrices.push();
        ElpisModule m = ModRegistry.get("hand_position");
        if (m != null && m.enabled) {
            float side = hand == Hand.MAIN_HAND ? 1f : -1f;
            matrices.translate(side * m.s("x").floatValue() / 100f, m.s("y").floatValue() / 100f, -m.s("z").floatValue() / 100f);
            float size = m.s("size").floatValue() / 100f;
            // Autour de la main, sinon la taille rapprocherait aussi l'objet
            matrices.translate(side * 0.56f, -0.52f, -0.72f);
            matrices.scale(size, size, size);
            matrices.translate(side * -0.56f, 0.52f, 0.72f);
        }
        Visuals.block(matrices, hand, item);
        if (ModRegistry.isOn("shield_style") && item.isOf(Items.SHIELD)) {
            matrices.translate(0f, -ModRegistry.get("shield_style").s("lower").floatValue() / 100f, 0f);
        }
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"), require = 0)
    private void elpis$restore(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing, ItemStack item, float equip,
            MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        matrices.pop();
    }

    /** Ancien style : la main ne descend plus apres un coup. */
    @Redirect(method = "updateHeldItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getHandEquippingProgress(F)F"), require = 0)
    private float elpis$noDip(ClientPlayerEntity player, float base) {
        return ModRegistry.isOn("old_animations") && ModRegistry.get("old_animations").s("cooldown").bool() ? 1f : player.getHandEquippingProgress(base);
    }
}

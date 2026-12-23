package com.elpisclient.mixin;

import com.elpisclient.ElpisModule;
import com.elpisclient.ModRegistry;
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
        }
        if (ModRegistry.isOn("shield_style") && item.isOf(Items.SHIELD)) {
            matrices.translate(0f, -ModRegistry.get("shield_style").s("lower").floatValue() / 100f, 0f);
        }
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"), require = 0)
    private void elpis$restore(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand, float swing, ItemStack item, float equip,
            MatrixStack matrices, OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        matrices.pop();
    }
}

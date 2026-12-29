package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class TotemMixin {
    @Inject(method = "showFloatingItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void elpis$totem(ItemStack stack, CallbackInfo ci) {
        if (ModRegistry.isOn("totem_animation") && ModRegistry.get("totem_animation").s("size").intValue() == 0 && stack.isOf(Items.TOTEM_OF_UNDYING)) ci.cancel();
    }
}

package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
abstract class MinecraftClientMixin {
    @Shadow public Screen currentScreen;
    @Unique private Screen elpis$from;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen elpis$title(Screen next) {
        elpis$from = currentScreen;
        return Skin.swap(next);
    }

    @Inject(method = "setScreen", at = @At(value = "FIELD", target = "Lnet/minecraft/client/MinecraftClient;currentScreen:Lnet/minecraft/client/gui/screen/Screen;", opcode = 181 /* ecriture */, shift = At.Shift.AFTER))
    private void elpis$opened(Screen next, CallbackInfo ci) {
        Skin.opening(elpis$from, currentScreen);
        elpis$from = null;
    }
}
package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin {
    @Inject(method = "drawLoadingBar", at = @At("HEAD"), cancellable = true)
    private void elpis$bar(DrawContext ctx, int x, int y, int w, int h, float progress, CallbackInfo ci) {
        if (!Skin.on()) return;
        Skin.bar(ctx, x, y, w, h + 2, progress);
        ci.cancel();
    }
}
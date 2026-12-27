package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Meme fond et meme arrivee pour tous les ecrans. */
@Mixin(Screen.class)
abstract class ScreenMixin {
    @Shadow public int width;
    @Shadow public int height;

    @Inject(method = "renderWithTooltip", at = @At("HEAD"))
    private void elpis$begin(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Skin.begin();
    }

    @Inject(method = "renderWithTooltip", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V"))
    private void elpis$before(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Skin.beforeContent(ctx, (Screen) (Object) this);
    }

    @Inject(method = "renderWithTooltip", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;render(Lnet/minecraft/client/gui/DrawContext;IIF)V", shift = At.Shift.AFTER))
    private void elpis$after(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Skin.afterContent(ctx);
    }

    @Inject(method = "renderWithTooltip", at = @At("RETURN"))
    private void elpis$end(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Skin.end();
    }

    @Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true)
    private void elpis$panorama(DrawContext ctx, float delta, CallbackInfo ci) {
        if (!Skin.landscape()) return;
        Skin.background(ctx, width, height);
        ctx.createNewRootLayer(); // le flou ne touche que les couches precedentes
        ci.cancel();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"))
    private void elpis$inGame(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (net.minecraft.client.MinecraftClient.getInstance().world == null || !Skin.landscape()) return;
        Skin.background(ctx, width, height);
        ctx.createNewRootLayer();
    }
}
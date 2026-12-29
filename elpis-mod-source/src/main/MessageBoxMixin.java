package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.NarratedMultilineTextWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Cadre des messages : "Saving world", avertissements, telemetrie... */
@Mixin(NarratedMultilineTextWidget.class)
abstract class MessageBoxMixin {
    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;fill(IIIII)V"))
    private void elpis$box(DrawContext ctx, int x1, int y1, int x2, int y2, int color) {
        if (Skin.on()) Skin.list(ctx, x1, y1, x2, y2);
        else ctx.fill(x1, y1, x2, y2, color);
    }

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawStrokedRectangle(IIIII)V"))
    private void elpis$border(DrawContext ctx, int x, int y, int w, int h, int color) {
        if (!Skin.on()) ctx.drawStrokedRectangle(x, y, w, h, color);
    }
}
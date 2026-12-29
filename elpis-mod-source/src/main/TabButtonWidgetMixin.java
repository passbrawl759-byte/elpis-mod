package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TabButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TabButtonWidget.class)
abstract class TabButtonWidgetMixin {
    @Inject(method = "drawCurrentTabLine", at = @At("HEAD"), cancellable = true)
    private void elpis$line(DrawContext ctx, TextRenderer tr, int color, CallbackInfo ci) {
        if (Skin.on()) ci.cancel();
    }
}
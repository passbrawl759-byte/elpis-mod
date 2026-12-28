package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import com.elpisclient.Visuals;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(InGameHud.class)
public class HeartMixin {
    @Redirect(method = "drawHeart", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"), require = 0)
    private void elpis$heart(DrawContext c, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        if (!ModRegistry.isOn("health_color") || !Visuals.heart(c, sprite, x, y, w, h)) c.drawGuiTexture(pipeline, sprite, x, y, w, h);
    }
}

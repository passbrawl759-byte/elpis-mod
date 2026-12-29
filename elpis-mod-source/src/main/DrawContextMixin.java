package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les images d'interface du jeu sont redessinees au style Elpis, et tout suit le fondu d'arrivee. */
@Mixin(DrawContext.class)
abstract class DrawContextMixin {
    private static final String SPRITE = "drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIIII)V";

    @Inject(method = SPRITE, at = @At("HEAD"), cancellable = true)
    private void elpis$sprite(RenderPipeline pipeline, Identifier id, int x, int y, int w, int h, int color, CallbackInfo ci) {
        if (Skin.sprite((DrawContext) (Object) this, id, x, y, w, h, color)) ci.cancel();
    }

    @ModifyVariable(method = SPRITE, at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int elpis$tint(int color, RenderPipeline pipeline, Identifier id) {
        return Skin.tint(id, color);
    }

    @Inject(method = "drawTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIFFIIII)V", at = @At("HEAD"), cancellable = true)
    private void elpis$texture(RenderPipeline pipeline, Identifier id, int x, int y, float u, float v, int w, int h, int tw, int th, CallbackInfo ci) {
        if (Skin.hidden(id) || Skin.frame((DrawContext) (Object) this, id, x, y, w, h)) ci.cancel();
    }

    @ModifyVariable(method = "fill(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/client/texture/TextureSetup;IIIIILjava/lang/Integer;)V", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int elpis$fill(int color) {
        return Skin.faded(color);
    }

    @ModifyVariable(method = "fill(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/client/texture/TextureSetup;IIIIILjava/lang/Integer;)V", at = @At("HEAD"), argsOnly = true)
    private Integer elpis$fillEnd(Integer color) {
        return color == null ? null : (Integer) Skin.faded(color);
    }

    @ModifyVariable(method = "drawTexturedQuad(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lcom/mojang/blaze3d/textures/GpuTextureView;Lnet/minecraft/client/gl/GpuSampler;IIIIFFFFI)V", at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private int elpis$quad(int color) {
        return Skin.faded(color);
    }

    @ModifyVariable(method = "drawTiledTexturedQuad", at = @At("HEAD"), argsOnly = true, ordinal = 6)
    private int elpis$tiled(int color) {
        return Skin.faded(color);
    }

    @ModifyVariable(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/OrderedText;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int elpis$text(int color) {
        return Skin.label(color);
    }

    @ModifyVariable(method = "getTransformationForCurrentState", at = @At("HEAD"), argsOnly = true)
    private float elpis$label(float opacity) {
        return opacity * Skin.fade;
    }
}
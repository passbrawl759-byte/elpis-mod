package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Survol et clic animes. */
@Mixin(ClickableWidget.class)
abstract class ClickableWidgetMixin {
    @Shadow public boolean active;
    @Shadow protected boolean hovered;
    @Unique private final Skin.Anim elpis$anim = new Skin.Anim();
    @Unique private Skin.Anim elpis$outer;

    @Inject(method = "render", at = @At("HEAD"))
    private void elpis$enter(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        elpis$outer = Skin.enter(elpis$anim, active && hovered);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void elpis$leave(DrawContext ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Skin.leave(elpis$outer);
        elpis$outer = null;
    }

    @Inject(method = "playDownSound", at = @At("HEAD"))
    private void elpis$click(SoundManager sounds, CallbackInfo ci) {
        Skin.click(elpis$anim);
    }
}
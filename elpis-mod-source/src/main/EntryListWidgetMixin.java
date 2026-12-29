package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ContainerWidget;
import net.minecraft.client.gui.widget.EntryListWidget;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntryListWidget.class)
abstract class EntryListWidgetMixin extends ContainerWidget {
    @Shadow public abstract int getRowLeft();
    @Shadow public abstract int getRowRight();
    @Shadow protected abstract int getScrollbarX();
    @Shadow protected abstract boolean isEntrySelectionAllowed();

    private EntryListWidgetMixin() {
        super(0, 0, 0, 0, Text.empty());
    }

    @Inject(method = "drawMenuListBackground", at = @At("HEAD"), cancellable = true)
    private void elpis$panel(DrawContext ctx, CallbackInfo ci) {
        if (!Skin.on()) return;
        int right = overflows() ? Math.max(getRowRight() + 10, getScrollbarX() + 12) : getRowRight() + 10;
        Skin.list(ctx, Math.max(getX() + 1, getRowLeft() - 10), getY(), Math.min(getRight() - 1, right), getBottom());
        ci.cancel();
    }

    @Inject(method = "drawSelectionHighlight", at = @At("HEAD"), cancellable = true)
    private void elpis$selected(DrawContext ctx, @Coerce Widget e, int color, CallbackInfo ci) {
        if (!Skin.on()) return;
        Skin.row(ctx, e.getX(), e.getY(), e.getWidth(), e.getHeight(), true);
        ci.cancel();
    }

    @Inject(method = "renderEntry", at = @At("HEAD"))
    private void elpis$hover(DrawContext ctx, int mouseX, int mouseY, float delta, @Coerce Widget e, CallbackInfo ci) {
        boolean over = isMouseOver(mouseX, mouseY) && mouseY >= e.getY() && mouseY < e.getY() + e.getHeight();
        if (over && isEntrySelectionAllowed() && Skin.on()) Skin.row(ctx, e.getX(), e.getY(), e.getWidth(), e.getHeight(), false);
    }
}
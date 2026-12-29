package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.EntryListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les listes de statistiques n'ont pas de fond dans le jeu : le meme panneau que les autres. */
@Mixin(targets = {
        "net.minecraft.client.gui.screen.StatsScreen$GeneralStatsListWidget",
        "net.minecraft.client.gui.screen.StatsScreen$ItemStatsListWidget",
        "net.minecraft.client.gui.screen.StatsScreen$EntityStatsListWidget"})
abstract class StatsListMixin {
    @Inject(method = "drawMenuListBackground", at = @At("HEAD"))
    private void elpis$panel(DrawContext ctx, CallbackInfo ci) {
        EntryListWidget<?> l = (EntryListWidget<?>) (Object) this;
        if (Skin.on()) Skin.list(ctx, l.getRowLeft() - 10, l.getY(), l.getRowRight() + 20, l.getBottom());
    }
}

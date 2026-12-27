package com.elpisclient.mixin.skin;

import com.elpisclient.Skin;
import net.minecraft.client.gui.tab.Tab;
import net.minecraft.client.gui.tab.TabManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TabManager.class)
abstract class TabManagerMixin {
    @Inject(method = "setCurrentTab", at = @At("HEAD"))
    private void elpis$tab(Tab tab, boolean sound, CallbackInfo ci) {
        Skin.tab();
    }
}
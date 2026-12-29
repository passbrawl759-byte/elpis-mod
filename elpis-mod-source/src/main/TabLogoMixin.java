package com.elpisclient.mixin;

import com.elpisclient.UsersManager;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerListHud.class)
public class TabLogoMixin {
    @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true)
    private void elpis$logo(PlayerListEntry entry, CallbackInfoReturnable<Text> info) {
        if (UsersManager.isElpis(entry.getProfile().name())) info.setReturnValue(UsersManager.withLogo(info.getReturnValue()));
    }
}

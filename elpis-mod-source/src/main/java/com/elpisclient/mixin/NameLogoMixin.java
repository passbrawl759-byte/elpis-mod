package com.elpisclient.mixin;

import com.elpisclient.UsersManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public class NameLogoMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void elpis$logo(CallbackInfoReturnable<Text> info) {
        // Seulement cote client, pour ne rien changer aux messages d'un monde ouvert en LAN
        if ((Object) this instanceof AbstractClientPlayerEntity player
                && UsersManager.isElpis(player.getGameProfile().name())) {
            info.setReturnValue(UsersManager.withLogo(info.getReturnValue()));
        }
    }
}

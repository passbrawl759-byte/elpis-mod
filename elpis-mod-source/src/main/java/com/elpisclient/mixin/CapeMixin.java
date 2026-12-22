package com.elpisclient.mixin;

import com.elpisclient.CapeManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayerEntity.class)
public class CapeMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void elpis$cape(CallbackInfoReturnable<SkinTextures> info) {
        AbstractClientPlayerEntity player = (AbstractClientPlayerEntity) (Object) this;
        AssetInfo.TextureAsset cape = CapeManager.capeFor(player.getGameProfile().name());
        if (cape == null) return;
        SkinTextures skin = info.getReturnValue();
        info.setReturnValue(new SkinTextures(skin.body(), cape, cape, skin.model(), skin.secure()));
    }
}

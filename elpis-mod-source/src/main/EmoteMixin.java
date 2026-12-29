package com.elpisclient.mixin;

import com.elpisclient.Emotes;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pose de l'emote en cours, pour le corps, l'armure et la cape. */
@Mixin(PlayerEntityModel.class)
public class EmoteMixin {
    @Inject(method = "setAngles(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)V", at = @At("TAIL"))
    private void elpis$emote(PlayerEntityRenderState state, CallbackInfo ci) {
        Emotes.pose((PlayerEntityModel) (Object) this, state.id);
    }
}

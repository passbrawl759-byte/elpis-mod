package com.elpisclient.mixin;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.texture.NativeImageBackedTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Petite image ou le jeu lit la couleur du flash de coup. */
@Mixin(OverlayTexture.class)
public interface OverlayAccessor {
    @Accessor("texture")
    NativeImageBackedTexture elpis$texture();
}

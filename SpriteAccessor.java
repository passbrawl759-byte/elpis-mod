package com.elpisclient.mixin;

import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lit les pixels d'une texture de bloc, pour la mini-carte. */
@Mixin(SpriteContents.class)
public interface SpriteAccessor {
    @Accessor("image")
    NativeImage elpis$image();
}
package com.elpisclient.mixin;

import com.elpisclient.Zoom;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mouse.class)
public class MouseMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void elpis$zoom(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (Zoom.scrolled(vertical)) ci.cancel();
    }
}

package com.elpisclient.mixin;

import com.elpisclient.ModRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.TextVisitFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(TextVisitFactory.class)
public class NickMixin {
    @ModifyVariable(method = "visitFormatted(Ljava/lang/String;ILnet/minecraft/text/Style;Lnet/minecraft/text/Style;Lnet/minecraft/text/CharacterVisitor;)Z",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private static String elpis$hide(String text) {
        if (!ModRegistry.isOn("nick_hider")) return text;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getSession() == null || text == null) return text;
        String name = mc.getSession().getUsername();
        return text.contains(name) ? text.replace(name, ModRegistry.get("nick_hider").s("nick").text.isBlank() ? "Player" : ModRegistry.get("nick_hider").s("nick").text) : text;
    }
}

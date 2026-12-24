package com.elpisclient.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.SocialInteractionsManager;
import net.minecraft.client.session.ProfileKeys;
import net.minecraft.client.session.Session;
import net.minecraft.client.session.report.AbuseReportContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

/** Permet de changer de compte sans relancer le jeu. */
@Mixin(MinecraftClient.class)
public interface SessionAccessor {
    @Mutable @Accessor("session")
    void elpis$session(Session session);

    @Mutable @Accessor("gameProfileFuture")
    void elpis$gameProfileFuture(CompletableFuture<ProfileResult> future);

    @Mutable @Accessor("userApiService")
    void elpis$userApiService(UserApiService service);

    @Mutable @Accessor("userPropertiesFuture")
    void elpis$userPropertiesFuture(CompletableFuture<UserApiService.UserProperties> future);

    @Mutable @Accessor("socialInteractionsManager")
    void elpis$socialInteractionsManager(SocialInteractionsManager manager);

    @Mutable @Accessor("profileKeys")
    void elpis$profileKeys(ProfileKeys keys);

    @Mutable @Accessor("abuseReportContext")
    void elpis$abuseReportContext(AbuseReportContext context);
}

package com.elpisclient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import org.lwjgl.glfw.GLFW;

public class ElpisClient implements ClientModInitializer {
    private static boolean keyWasDown;

    @Override
    public void onInitializeClient() {
        ExtraMods.register();
        ExtraMods2.register();
        ExtraMods3.register();
        ExtraMods4.register();
        HudWidgets.register();
        Visuals.register();
        MapData.register();
        MiniMap.register();
        Map3D.register();
        HudDraw.preload();
        InfoBar.register();
        MusicWidget.register();
        ModRegistry.addKeys();
        ElpisConfig.load();
        PresetManager.load();
        WaypointManager.load();
        HudRenderer.register();
        CapeManager.start();
        UsersManager.start();
        CosmeticManager.start();
        ClientTickEvents.END_CLIENT_TICK.register(ElpisClient::tick);
    }

    private static void tick(MinecraftClient mc) {
        if (mc.getWindow() == null) return;

        // Remplace le menu principal de Minecraft par celui d'Elpis
        if (mc.currentScreen != null && mc.currentScreen.getClass() == TitleScreen.class) {
            mc.setScreen(new ElpisTitleScreen());
        }

        Look.tick(mc);
        CosmeticManager.tick(mc);
        MapData.tick(mc);
        Map3D.housekeeping(mc);
        ModRegistry.toggleKeys(mc);
        ModRegistry.tickAll(mc);

        // Touche du mod menu (Right Shift par defaut)
        boolean down = GLFW.glfwGetKey(mc.getWindow().getHandle(), ElpisConfig.menuKey) == GLFW.GLFW_PRESS;
        if (down && !keyWasDown && mc.currentScreen == null && mc.player != null) {
            mc.setScreen(new ModsScreen(null));
        }
        keyWasDown = down;
    }
}

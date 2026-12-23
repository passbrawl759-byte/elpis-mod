package com.elpisclient;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import org.lwjgl.glfw.GLFW;

/** Troisieme lot : mods qui passent par des mixins. */
public final class ExtraMods3 {
    public static boolean freelook;
    public static float yaw;
    public static float pitch;
    private static Perspective before;

    private static ElpisModule mod(String id) {
        return ModRegistry.get(id);
    }

    public static void register() {
        mod("freelook").set(Setting.key("key", "Hold to look around", GLFW.GLFW_KEY_LEFT_ALT)).tick(mc -> { });
        ClientTickEvents.END_CLIENT_TICK.register(ExtraMods3::freelookTick);
        mod("fov").set(Setting.slider("extra", "Extra FOV", -30, 60, 5, 20, "")).tick(mc -> { });
        mod("hand_position").set(Setting.slider("x", "Left / right", -50, 50, 5, 0, ""),
            Setting.slider("y", "Up / down", -50, 50, 5, 0, ""),
            Setting.slider("z", "Near / far", -50, 50, 5, 0, "")).tick(mc -> { });
        mod("shield_style").set(Setting.slider("lower", "Lower shield", 0, 60, 5, 30, "")).tick(mc -> { });
        mod("block_outline").set(Setting.color("color", "Outline color", Ui.ACCENT)).tick(mc -> { });
        mod("nametag_style").set(Setting.choice("mode", "Player nametags", 0, "Hidden", "Visible")).tick(mc -> { });
        mod("nick_hider").tick(mc -> { });
        mod("fog_remover").tick(mc -> { });
        mod("clear_water").tick(mc -> { });
    }

    private static void freelookTick(MinecraftClient mc) {
        boolean want = mc.player != null && mc.currentScreen == null && ModRegistry.isOn("freelook")
            && GLFW.glfwGetKey(mc.getWindow().getHandle(), mod("freelook").s("key").intValue()) == GLFW.GLFW_PRESS;
        if (want && !freelook) {
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
            before = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            freelook = true;
        } else if (!want && freelook) {
            mc.options.setPerspective(before);
            freelook = false;
        }
    }
}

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
    private static boolean wasDown;
    private static boolean stay;

    private static ElpisModule mod(String id) {
        return ModRegistry.get(id);
    }

    public static void register() {
        mod("freelook").set(Setting.key("key", "Hold to look around", GLFW.GLFW_KEY_LEFT_ALT), Setting.choice("mode", "Key mode", 0, "Hold", "Press once"),
            Setting.choice("view", "View", 0, "From behind", "From the front", "First person")).tick(mc -> { });
        ClientTickEvents.END_CLIENT_TICK.register(ExtraMods3::freelookTick);
        mod("fov").set(Setting.slider("extra", "Extra FOV", -30, 60, 5, 20, "")).tick(mc -> { });
        mod("hand_position").set(Setting.slider("x", "Left / right", -50, 50, 5, 0, ""),
            Setting.slider("y", "Up / down", -50, 50, 5, 0, ""),
            Setting.slider("z", "Near / far", -50, 50, 5, 0, ""), Setting.slider("size", "Size", 30, 200, 5, 100, "%")).tick(mc -> { });
        mod("shield_style").set(Setting.slider("lower", "Lower shield", 0, 60, 5, 30, "")).tick(mc -> { });
        mod("block_outline").set(Setting.color("color", "Outline color", Ui.ACCENT), Setting.slider("alpha", "Opacity", 10, 100, 5, 100, "%"), Setting.bool("rainbow", "Rainbow", false)).tick(mc -> { });
        mod("nametag_style").set(Setting.choice("mode", "Player nametags", 0, "Hidden", "Visible"), Setting.slider("range", "Visible up to", 5, 64, 1, 64, "m"), Setting.bool("own", "Show my own name (third person)", false)).tick(mc -> { });
        mod("nick_hider").set(Setting.text("nick", "Name to show", "Player")).tick(mc -> { });
        mod("fog_remover").set(Setting.slider("distance", "Fog distance (10 = no fog)", 1, 10, 0.5, 10, "x")).tick(mc -> { });
        mod("clear_water").set(Setting.slider("distance", "Water clarity (10 = max)", 1, 10, 0.5, 10, "x")).tick(mc -> { });
    }

    private static void freelookTick(MinecraftClient mc) {
        if (Emotes.holdsCamera()) return; // la camera suit deja une emote
        ElpisModule m = mod("freelook");
        int key = m.s("key").intValue();
        boolean down = key >= 32 && GLFW.glfwGetKey(mc.getWindow().getHandle(), key) == GLFW.GLFW_PRESS;
        if (down && !wasDown && mc.currentScreen == null) stay = !freelook;
        wasDown = down;
        boolean want = mc.player != null && m.enabled && mc.currentScreen == null && (m.s("mode").intValue() == 1 ? stay : down);
        if (want && !freelook) {
            yaw = mc.player.getYaw();
            pitch = mc.player.getPitch();
            before = mc.options.getPerspective();
            mc.options.setPerspective(new Perspective[] {Perspective.THIRD_PERSON_BACK, Perspective.THIRD_PERSON_FRONT, Perspective.FIRST_PERSON}[m.s("view").intValue()]);
            freelook = true;
        } else if (!want && freelook) {
            mc.options.setPerspective(before);
            freelook = false;
        }
    }
}

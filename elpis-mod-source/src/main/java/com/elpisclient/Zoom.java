package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

/** Zoom mis a jour a chaque image (et non 20 fois par seconde). Ne modifie jamais le reglage FOV du joueur. */
public final class Zoom {
    private static float current = 1f;
    private static long last;

    private Zoom() {}

    /** Avance l'animation et renvoie le multiplicateur de FOV (1 = pas de zoom). */
    public static float update() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ElpisModule m = ModRegistry.get("zoom");
        if (m == null || mc.getWindow() == null) return 1f;
        boolean want = m.enabled && mc.player != null && mc.currentScreen == null
            && GLFW.glfwGetKey(mc.getWindow().getHandle(), m.s("key").intValue()) == GLFW.GLFW_PRESS;
        float target = want ? 1f / m.s("level").floatValue() : 1f;

        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1_000_000_000f);
        last = now;

        if (!m.s("smooth").bool()) {
            current = target;
        } else {
            current += (target - current) * (float) (1.0 - Math.exp(-dt * 14.0));
            if (Math.abs(target - current) < 0.001f) current = target;
        }
        return current;
    }

    public static float factor() {
        return current;
    }

    public static float mouseFactor() {
        ElpisModule m = ModRegistry.get("zoom");
        return m != null && m.s("slow_mouse").bool() ? current : 1f;
    }
}

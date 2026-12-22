package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;

public class CpsTracker {
    private static final ArrayDeque<Long> LEFT = new ArrayDeque<>();
    private static final ArrayDeque<Long> RIGHT = new ArrayDeque<>();
    private static boolean lDown;
    private static boolean rDown;

    public static void poll(MinecraftClient mc) {
        if (mc.getWindow() == null) return;
        long w = mc.getWindow().getHandle();
        boolean l = GLFW.glfwGetMouseButton(w, 0) == GLFW.GLFW_PRESS;
        boolean r = GLFW.glfwGetMouseButton(w, 1) == GLFW.GLFW_PRESS;
        long now = System.currentTimeMillis();
        if (l && !lDown) LEFT.add(now);
        if (r && !rDown) RIGHT.add(now);
        lDown = l;
        rDown = r;
    }

    private static int count(ArrayDeque<Long> q) {
        long now = System.currentTimeMillis();
        while (!q.isEmpty() && now - q.peekFirst() > 1000) q.pollFirst();
        return q.size();
    }

    public static int left() {
        return count(LEFT);
    }

    public static int right() {
        return count(RIGHT);
    }

    public static boolean leftDown() {
        return lDown;
    }

    public static boolean rightDown() {
        return rDown;
    }
}

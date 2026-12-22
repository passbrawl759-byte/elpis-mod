package com.elpisclient;

import org.lwjgl.glfw.GLFW;

/** Lecture du clavier image par image (sans dependre des evenements du jeu). */
public final class Keys {
    private static final int N = GLFW.GLFW_KEY_LAST + 1;
    private static final boolean[] cur = new boolean[N];
    private static final boolean[] prev = new boolean[N];
    private static final long[] since = new long[N];
    private static final long[] lastRepeat = new long[N];

    private Keys() {}

    public static void init(long win) {
        for (int k = 32; k < N; k++) {
            cur[k] = GLFW.glfwGetKey(win, k) == GLFW.GLFW_PRESS;
            prev[k] = cur[k];
            since[k] = 0;
        }
    }

    public static void update(long win) {
        long now = System.currentTimeMillis();
        for (int k = 32; k < N; k++) {
            prev[k] = cur[k];
            cur[k] = GLFW.glfwGetKey(win, k) == GLFW.GLFW_PRESS;
            if (cur[k] && !prev[k]) {
                since[k] = now;
                lastRepeat[k] = now;
            }
        }
    }

    public static boolean down(int k) {
        return k >= 32 && k < N && cur[k];
    }

    public static boolean pressed(int k) {
        return k >= 32 && k < N && cur[k] && !prev[k];
    }

    /** Vrai a l'appui, puis en boucle quand la touche reste enfoncee. */
    public static boolean typed(int k) {
        if (k < 32 || k >= N || !cur[k]) return false;
        if (!prev[k]) return true;
        long now = System.currentTimeMillis();
        if (now - since[k] > 420 && now - lastRepeat[k] > 38) {
            lastRepeat[k] = now;
            return true;
        }
        return false;
    }

    public static boolean shift() {
        return down(GLFW.GLFW_KEY_LEFT_SHIFT) || down(GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    /** Premiere touche appuyee cette image (pour changer une touche), ou -1. */
    public static int firstPressed() {
        for (int k = 32; k < N; k++) {
            if (pressed(k)) return k;
        }
        return -1;
    }

    /** Caractere ecrit par une touche, selon la disposition du clavier (AZERTY, QWERTY...). */
    public static char charFor(int key, boolean shift) {
        if (key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_9) return (char) ('0' + (key - GLFW.GLFW_KEY_KP_0));
        if (key == GLFW.GLFW_KEY_SPACE) return ' ';
        String n;
        try {
            n = GLFW.glfwGetKeyName(key, 0);
        } catch (Throwable t) {
            n = null;
        }
        if (n == null || n.length() != 1) return 0;
        char c = n.charAt(0);
        if (Character.isLetter(c)) return shift ? Character.toUpperCase(c) : Character.toLowerCase(c);
        if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) {
            if (Character.isDigit(c)) return shift ? 0 : c;
            return shift ? (char) key : c;
        }
        return c;
    }
}

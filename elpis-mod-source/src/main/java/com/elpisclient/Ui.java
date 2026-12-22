package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Couleurs et petits outils de dessin (rectangles arrondis, interrupteurs, logo...). */
public final class Ui {
    // Rouge cerise
    public static final int ACCENT = 0xFFE4163A;
    public static final int ACCENT_LIGHT = 0xFFFF5A73;
    public static final int ACCENT_DARK = 0xFF8A0F25;
    public static final int PANEL = 0xE60F0A0E;
    public static final int SIDE = 0xF5090609;
    public static final int CARD = 0xB8211319;
    public static final int CARD_HOVER = 0xD02B1820;
    public static final int FIELD = 0xFF0A0609;
    public static final int BORDER = 0x30FFFFFF;
    public static final int BORDER_HOVER = 0x70FFFFFF;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int DIM = 0xFF9C8A91;
    public static final int OFF = 0xFF3A2D33;

    public static final Identifier LOGO = Identifier.of("elpis", "textures/gui/logo.png");
    public static final int LOGO_W = 141;
    public static final int LOGO_H = 185;

    private Ui() {}

    public static TextRenderer tr() {
        return MinecraftClient.getInstance().textRenderer;
    }

    public static int tw(String s) {
        return tr().getWidth(s);
    }

    public static void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(tr(), s, x, y, color, false);
    }

    public static void textShadow(DrawContext c, String s, int x, int y, int color) {
        c.drawText(tr(), s, x, y, color, true);
    }

    public static void ctext(DrawContext c, String s, int cx, int y, int color) {
        c.drawText(tr(), s, cx - tw(s) / 2, y, color, false);
    }

    public static String fit(String s, int maxW) {
        if (s == null) return "";
        if (tw(s) <= maxW) return s;
        String e = "...";
        int ew = tw(e);
        while (s.length() > 1 && tw(s) + ew > maxW) s = s.substring(0, s.length() - 1);
        return s + e;
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (int) (((a >>> 24) & 255) * (1 - t) + ((b >>> 24) & 255) * t);
        int ar = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int ag = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int ab = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (aa << 24) | (ar << 16) | (ag << 8) | ab;
    }

    public static int alpha(int color, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (color & 0xFFFFFF);
    }

    // ---------- Rectangles arrondis ----------

    private static int inset(int r, int i) {
        double dy = r - i - 0.5;
        double dx = Math.sqrt(Math.max(0, r * r - dy * dy));
        return (int) Math.round(r - dx);
    }

    private static int rowInset(int r, int h, int row) {
        if (r <= 0) return 0;
        if (row < r) return inset(r, row);
        if (row >= h - r) return inset(r, h - 1 - row);
        return 0;
    }

    public static void rrect(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            c.fill(x, y, x + w, y + h, color);
            return;
        }
        c.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            int in = inset(r, i);
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, color);
        }
    }

    public static void rborder(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 2 || h <= 2 || (color >>> 24) == 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 1) {
            c.fill(x, y, x + w, y + 1, color);
            c.fill(x, y + h - 1, x + w, y + h, color);
            c.fill(x, y + 1, x + 1, y + h - 1, color);
            c.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
            return;
        }
        for (int row = 0; row < r; row++) {
            borderRow(c, x, y, w, h, r, row, color);
            borderRow(c, x, y, w, h, r, h - 1 - row, color);
        }
        int mid0 = r;
        int mid1 = h - r;
        if (mid1 > mid0) {
            c.fill(x, y + mid0, x + 1, y + mid1, color);
            c.fill(x + w - 1, y + mid0, x + w, y + mid1, color);
        }
    }

    private static void borderRow(DrawContext c, int x, int y, int w, int h, int r, int row, int color) {
        int a = rowInset(r, h, row);
        if (row == 0 || row == h - 1) {
            c.fill(x + a, y + row, x + w - a, y + row + 1, color);
            return;
        }
        int b = 1 + rowInset(r - 1, h - 2, row - 1);
        int end = Math.max(a + 1, b);
        c.fill(x + a, y + row, x + end, y + row + 1, color);
        c.fill(x + w - end, y + row, x + w - a, y + row + 1, color);
    }

    // ---------- Composants ----------

    /** Interrupteur 22x11. t = 0 (eteint) a 1 (allume). */
    public static void toggle(DrawContext c, int x, int y, float t) {
        rrect(c, x, y, 22, 11, 5, mix(OFF, ACCENT, t));
        int kx = x + 2 + Math.round(t * 11);
        rrect(c, kx, y + 2, 7, 7, 3, 0xFFFFFFFF);
    }

    public static void logo(DrawContext c, int x, int y, int h) {
        int w = Math.round(h * (float) LOGO_W / LOGO_H);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 0f, 0f, w, h, w, h);
    }

    public static int logoWidth(int h) {
        return Math.round(h * (float) LOGO_W / LOGO_H);
    }

    public static void tooltip(DrawContext c, String s, int mx, int my, int sw, int sh) {
        int w = tw(s) + 10;
        int x = Math.min(mx + 8, sw - w - 2);
        int y = Math.min(my + 10, sh - 16);
        rrect(c, x, y, w, 14, 3, 0xF0140C10);
        rborder(c, x, y, w, 14, 3, BORDER_HOVER);
        text(c, s, x + 5, y + 3, TEXT);
    }

    /** Icones simples dessinees avec des rectangles. kind : mods, pin, gear, hud, plus, back. */
    public static void icon(DrawContext c, String kind, int x, int y, int col) {
        switch (kind) {
            case "mods":
                c.fill(x, y + 1, x + 2, y + 3, col);
                c.fill(x + 3, y + 1, x + 9, y + 3, col);
                c.fill(x, y + 4, x + 2, y + 6, col);
                c.fill(x + 3, y + 4, x + 9, y + 6, col);
                c.fill(x, y + 7, x + 2, y + 9, col);
                c.fill(x + 3, y + 7, x + 9, y + 9, col);
                break;
            case "pin":
                c.fill(x + 3, y, x + 6, y + 1, col);
                c.fill(x + 2, y + 1, x + 7, y + 5, col);
                c.fill(x + 3, y + 5, x + 6, y + 7, col);
                c.fill(x + 4, y + 7, x + 5, y + 9, col);
                break;
            case "gear":
                c.fill(x, y + 1, x + 9, y + 2, col);
                c.fill(x, y + 4, x + 9, y + 5, col);
                c.fill(x, y + 7, x + 9, y + 8, col);
                c.fill(x + 6, y, x + 8, y + 3, col);
                c.fill(x + 2, y + 3, x + 4, y + 6, col);
                c.fill(x + 5, y + 6, x + 7, y + 9, col);
                break;
            case "hud":
                c.fill(x, y, x + 4, y + 4, col);
                c.fill(x + 5, y, x + 9, y + 4, col);
                c.fill(x, y + 5, x + 4, y + 9, col);
                c.fill(x + 5, y + 5, x + 9, y + 9, col);
                break;
            case "plus":
                c.fill(x + 4, y + 1, x + 5, y + 8, col);
                c.fill(x + 1, y + 4, x + 8, y + 5, col);
                break;
            case "back":
                c.fill(x + 4, y, x + 6, y + 1, col);
                c.fill(x + 3, y + 1, x + 5, y + 2, col);
                c.fill(x + 2, y + 2, x + 4, y + 3, col);
                c.fill(x + 1, y + 3, x + 3, y + 4, col);
                c.fill(x + 1, y + 4, x + 3, y + 5, col);
                c.fill(x + 2, y + 5, x + 4, y + 6, col);
                c.fill(x + 3, y + 6, x + 5, y + 7, col);
                c.fill(x + 4, y + 7, x + 6, y + 8, col);
                break;
            default:
                break;
        }
    }

    public static String keyName(int key) {
        switch (key) {
            case GLFW.GLFW_KEY_LEFT_SHIFT: return "Left Shift";
            case GLFW.GLFW_KEY_RIGHT_SHIFT: return "Right Shift";
            case GLFW.GLFW_KEY_LEFT_CONTROL: return "Left Ctrl";
            case GLFW.GLFW_KEY_RIGHT_CONTROL: return "Right Ctrl";
            case GLFW.GLFW_KEY_LEFT_ALT: return "Left Alt";
            case GLFW.GLFW_KEY_RIGHT_ALT: return "Right Alt";
            case GLFW.GLFW_KEY_TAB: return "Tab";
            case GLFW.GLFW_KEY_CAPS_LOCK: return "Caps Lock";
            case GLFW.GLFW_KEY_SPACE: return "Space";
            case GLFW.GLFW_KEY_ENTER: return "Enter";
            case GLFW.GLFW_KEY_INSERT: return "Insert";
            case GLFW.GLFW_KEY_DELETE: return "Delete";
            case GLFW.GLFW_KEY_HOME: return "Home";
            case GLFW.GLFW_KEY_END: return "End";
            case GLFW.GLFW_KEY_PAGE_UP: return "Page Up";
            case GLFW.GLFW_KEY_PAGE_DOWN: return "Page Down";
            default: break;
        }
        if (key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F12) return "F" + (key - GLFW.GLFW_KEY_F1 + 1);
        String n = null;
        try {
            n = GLFW.glfwGetKeyName(key, 0);
        } catch (Throwable t) {
            // ignore
        }
        if (n != null && !n.isEmpty()) return n.toUpperCase();
        return "Key " + key;
    }
}

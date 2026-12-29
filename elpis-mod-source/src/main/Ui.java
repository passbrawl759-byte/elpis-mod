package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Couleurs et petits outils de dessin (rectangles arrondis, interrupteurs, logo...). */
public final class Ui {
    // Recalcules par theme() : rouge cerise par defaut
    public static int ACCENT;
    public static int ACCENT_LIGHT;
    public static int ACCENT_DARK;
    public static int PANEL;
    public static int SIDE;
    public static int CARD;
    public static int CARD_HOVER;
    public static int FIELD;
    public static int BTN;
    public static int ICON_BOX;
    public static int GLASS;
    public static int OFF;
    public static final int BORDER = 0x26FFFFFF;
    public static final int BORDER_HOVER = 0x70FFFFFF;
    public static final int SOFT = 0xFFD8CCD1;
    public static final int FAINT = 0xFF8A7C84;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int DIM = 0xFFA8989F;

    /** Transparence et arrondi de tout ce qui est dessine : regles par l'ecran en cours. */
    static float fade = 1f;
    static float round = 1f;

    static {
        theme(0xFFE4163A, 0.85f);
    }

    public static final Identifier LOGO = Identifier.of("elpis", "textures/gui/logo.png");
    public static final int LOGO_W = 141;
    public static final int LOGO_H = 185;

    private Ui() {}

    static void theme(int accent, float panel) {
        ACCENT = accent;
        ACCENT_LIGHT = mix(accent, 0xFFFFFFFF, 0.32f);
        ACCENT_DARK = mix(accent, 0xFF000000, 0.42f);
        PANEL = alpha(mix(0xFF0C0A0D, accent, 0.045f), (int) (255 * panel));
        SIDE = alpha(mix(0xFF060507, accent, 0.03f), (int) (190 * panel));
        CARD = alpha(mix(0xFF211C21, accent, 0.07f), 0xB0);
        CARD_HOVER = alpha(mix(0xFF2E272D, accent, 0.12f), 0xD0);
        FIELD = mix(0xFF0A080B, accent, 0.03f);
        BTN = mix(0xFF151115, accent, 0.05f);
        ICON_BOX = mix(0xFF141014, accent, 0.09f);
        GLASS = alpha(mix(0xFF141014, accent, 0.07f), 0x9C);
        OFF = mix(0xFF3A353B, accent, 0.06f);
    }

    static int faded(int color) {
        return fade >= 1f ? color : alpha(color, Math.round((color >>> 24) * Math.max(0f, fade)));
    }

    public static void fill(DrawContext c, int x0, int y0, int x1, int y1, int color) {
        c.fill(x0, y0, x1, y1, faded(color));
    }

    public static TextRenderer tr() {
        return MinecraftClient.getInstance().textRenderer;
    }

    public static int tw(String s) {
        return tr().getWidth(s);
    }

    public static void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(tr(), s, x, y, faded(color), false);
    }

    public static void textShadow(DrawContext c, String s, int x, int y, int color) {
        c.drawText(tr(), s, x, y, faded(color), true);
    }

    public static void ctext(DrawContext c, String s, int cx, int y, int color) {
        c.drawText(tr(), s, cx - tw(s) / 2, y, faded(color), false);
    }

    public static String fit(String s, int maxW) {
        if (s == null) return "";
        if (tw(s) <= maxW) return s;
        String e = "...";
        int ew = tw(e);
        while (s.length() > 1 && tw(s) + ew > maxW) s = s.substring(0, s.length() - 1);
        return s + e;
    }

    /** Coupe un texte en lignes de maxW pixels. Renvoie toujours au moins une ligne. */
    public static List<String> wrap(String s, int maxW) {
        List<String> out = new ArrayList<>();
        String cur = "";
        for (String word : s.split(" ")) {
            String t = cur.isEmpty() ? word : cur + " " + word;
            if (tw(t) > maxW && !cur.isEmpty()) {
                out.add(cur);
                cur = word;
            } else {
                cur = t;
            }
        }
        out.add(cur);
        return out;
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

    // ---------- Formes lisses, dessinees au pixel reel de l'ecran ----------

    /** Un quart de forme (coin haut gauche) fabrique une fois par taille. */
    private interface Shape {
        double alpha(double distance);
    }

    private static final Map<String, Identifier> SHAPES = new HashMap<>();

    private static Identifier shape(String key, int size, Shape f) {
        return SHAPES.computeIfAbsent(key, k -> {
            NativeImage img = new NativeImage(size, size, false);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    double a = f.alpha(Math.hypot(size - x - 0.5, size - y - 0.5));
                    img.setColorArgb(x, y, (int) Math.round(255 * Math.max(0, Math.min(1, a))) << 24 | 0xFFFFFF);
                }
            }
            Identifier id = Identifier.of("elpis", "shape/" + k);
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> k, img));
            return id;
        });
    }

    /** Les quatre coins d'un rectangle, avec la meme image retournee. */
    private static void corners(DrawContext c, Identifier id, int x0, int y0, int x1, int y1, int r, int size, int color) {
        for (int i = 0; i < 4; i++) {
            boolean right = (i & 1) == 1;
            boolean low = i > 1;
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, right ? x1 - r : x0, low ? y1 - r : y0,
                    right ? size : 0, low ? size : 0, r, r, right ? -size : size, low ? -size : size, size, size, color);
        }
    }

    static float scale() {
        return MinecraftClient.getInstance().getWindow().getScaleFactor();
    }

    private static void box(DrawContext c, int x, int y, int w, int h, int r, int color, boolean ring) {
        color = faded(color);
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        Matrix3x2fStack m = c.getMatrices();
        float g = scale();
        float s = m.m00 * g;
        int x0 = Math.round(x * s + m.m20 * g);
        int y0 = Math.round(y * s + m.m21 * g);
        int x1 = Math.round((x + w) * s + m.m20 * g);
        int y1 = Math.round((y + h) * s + m.m21 * g);
        int line = Math.max(1, Math.round(s / 2));
        int q = Math.max(0, Math.min(Math.round(r * round * s), Math.min(x1 - x0, y1 - y0) / 2));
        if (ring && q <= line) q = 0;
        int rad = q;
        m.pushMatrix();
        m.identity().scale(1f / g);
        if (rad > 0) {
            Identifier id = ring
                    ? shape("r" + rad + "_" + line, rad, d -> Math.min(1, rad - d + 0.5) * (1 - Math.max(0, Math.min(1, rad - line - d + 0.5))))
                    : shape("f" + rad, rad, d -> rad - d + 0.5);
            corners(c, id, x0, y0, x1, y1, rad, rad, color);
        }
        if (ring) {
            int side = Math.max(rad, line);
            c.fill(x0 + rad, y0, x1 - rad, y0 + line, color);
            c.fill(x0 + rad, y1 - line, x1 - rad, y1, color);
            c.fill(x0, y0 + side, x0 + line, y1 - side, color);
            c.fill(x1 - line, y0 + side, x1, y1 - side, color);
        } else {
            c.fill(x0 + rad, y0, x1 - rad, y1, color);
            c.fill(x0, y0 + rad, x0 + rad, y1 - rad, color);
            c.fill(x1 - rad, y0 + rad, x1, y1 - rad, color);
        }
        m.popMatrix();
    }

    public static void rrect(DrawContext c, int x, int y, int w, int h, int r, int color) {
        box(c, x, y, w, h, r, color, false);
    }

    public static void rborder(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w > 2 && h > 2) box(c, x, y, w, h, r, color, true);
    }

    /** Lueur ou ombre douce qui deborde de spread pixels autour d'un rectangle. */
    public static void glow(DrawContext c, int x, int y, int w, int h, int spread, int color) {
        color = faded(color);
        if ((color >>> 24) == 0) return;
        int n = 64;
        Identifier id = shape("glow", n, d -> Math.pow(Math.max(0, 1 - d / n), 1.6));
        Matrix3x2fStack m = c.getMatrices();
        float g = scale();
        int in = Math.min(6, Math.min(w, h) / 2);
        int x0 = Math.round((x - spread + m.m20) * g);
        int y0 = Math.round((y - spread + m.m21) * g);
        int x1 = Math.round((x + w + spread + m.m20) * g);
        int y1 = Math.round((y + h + spread + m.m21) * g);
        int r = Math.round((spread + in) * g);
        m.pushMatrix();
        m.identity().scale(1f / g);
        corners(c, id, x0, y0, x1, y1, r, n, color);
        int mw = x1 - x0 - 2 * r;
        int mh = y1 - y0 - 2 * r;
        if (mw > 0) {
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x0 + r, y0, n - 1, 0, mw, r, 1, n, n, n, color);
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x0 + r, y1 - r, n - 1, n, mw, r, 1, -n, n, n, color);
        }
        if (mh > 0) {
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x0, y0 + r, 0, n - 1, r, mh, n, 1, n, n, color);
            c.drawTexture(RenderPipelines.GUI_TEXTURED, id, x1 - r, y0 + r, n, n - 1, r, mh, -n, 1, n, n, color);
        }
        if (mw > 0 && mh > 0) c.fill(x0 + r, y0 + r, x1 - r, y1 - r, color);
        m.popMatrix();
    }

    /** Petale lisse, pose avec la matrice en cours (elle peut tourner). */
    static void petal(DrawContext c, int size, int color) {
        Identifier id = SHAPES.computeIfAbsent("petal", k -> {
            int n = 48;
            NativeImage img = new NativeImage(n, n, false);
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    double u = (x + 0.5) / n * 2 - 1, v = (y + 0.5) / n;
                    double half = 0.62 * Math.sin(Math.PI * Math.pow(v, 0.75)) + 0.02;
                    double notch = v < 0.16 ? Math.max(0, 0.16 - v - Math.abs(u) * 0.8) * 9 : 0;
                    double a = Math.max(0, Math.min(1, (half - Math.abs(u)) * n / 3)) * (1 - Math.min(1, notch));
                    int light = (int) (205 + 50 * (1 - v));
                    img.setColorArgb(x, y, (int) (255 * a) << 24 | light << 16 | light << 8 | light);
                }
            }
            Identifier tex = Identifier.of("elpis", "shape/petal");
            MinecraftClient.getInstance().getTextureManager().registerTexture(tex, new Look.Smooth(img));
            return tex;
        });
        c.drawTexture(RenderPipelines.GUI_TEXTURED, id, -size / 2, -size / 2, 0f, 0f, size, size, 48, 48, 48, 48, faded(color));
    }

    /** Icone d'objet Minecraft : grandit pendant le fondu, car le jeu ne sait pas la rendre transparente. */
    public static void item(DrawContext c, ItemStack stack, int x, int y) {
        if (fade < 0.05f) return;
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x + 8, y + 8);
        c.getMatrices().scale(Math.min(1f, fade));
        c.drawItem(stack, -8, -8);
        c.getMatrices().popMatrix();
    }

    /** Verre : fond translucide, reflet en haut, contour fin. */
    public static void glass(DrawContext c, int x, int y, int w, int h, int r, int color, int border) {
        rrect(c, x, y, w, h, r, color);
        rrect(c, x + 2, y + 1, w - 4, h / 2 - 1, Math.max(1, r - 2), 0x12FFFFFF);
        rborder(c, x, y, w, h, r, border);
    }

    // ---------- Composants ----------

    /** Interrupteur 22x11. t = 0 (eteint) a 1 (allume). */
    public static void toggle(DrawContext c, int x, int y, float t) {
        if (t > 0) glow(c, x, y, 22, 11, 5, alpha(ACCENT, (int) (0x50 * t)));
        rrect(c, x, y, 22, 11, 99, mix(OFF, ACCENT, t));
        // Le bouton s'etire un peu pendant le trajet
        int stretch = Math.round(3 * (1 - Math.abs(2 * t - 1)));
        int kx = x + 2 + Math.round(t * (11 - stretch));
        rrect(c, kx, y + 2, 7 + stretch, 7, 99, 0xFFFFFFFF);
    }

    public static void logo(DrawContext c, int x, int y, int h) {
        int w = Math.round(h * (float) LOGO_W / LOGO_H);
        c.drawTexture(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 0f, 0f, w, h, w, h, w, h, faded(0xFFFFFFFF));
    }

    public static int logoWidth(int h) {
        return Math.round(h * (float) LOGO_W / LOGO_H);
    }

    public static void tooltip(DrawContext c, String s, int mx, int my, int sw, int sh) {
        int w = tw(s) + 10;
        int x = Math.min(mx + 8, sw - w - 2);
        int y = Math.min(my + 10, sh - 16);
        glow(c, x, y, w, 14, 6, 0x60000000);
        rrect(c, x, y, w, 14, 4, alpha(BTN, 0xF4));
        rborder(c, x, y, w, 14, 4, BORDER_HOVER);
        text(c, s, x + 5, y + 3, TEXT);
    }

    /** Icones simples dessinees avec des rectangles. kind : mods, pin, gear, hud, plus, back. */
    public static void icon(DrawContext c, String kind, int x, int y, int col) {
        switch (kind) {
            case "mods":
                fill(c, x, y + 1, x + 2, y + 3, col);
                fill(c, x + 3, y + 1, x + 9, y + 3, col);
                fill(c, x, y + 4, x + 2, y + 6, col);
                fill(c, x + 3, y + 4, x + 9, y + 6, col);
                fill(c, x, y + 7, x + 2, y + 9, col);
                fill(c, x + 3, y + 7, x + 9, y + 9, col);
                break;
            case "pin":
                fill(c, x + 3, y, x + 6, y + 1, col);
                fill(c, x + 2, y + 1, x + 7, y + 5, col);
                fill(c, x + 3, y + 5, x + 6, y + 7, col);
                fill(c, x + 4, y + 7, x + 5, y + 9, col);
                break;
            case "gear":
                fill(c, x, y + 1, x + 9, y + 2, col);
                fill(c, x, y + 4, x + 9, y + 5, col);
                fill(c, x, y + 7, x + 9, y + 8, col);
                fill(c, x + 6, y, x + 8, y + 3, col);
                fill(c, x + 2, y + 3, x + 4, y + 6, col);
                fill(c, x + 5, y + 6, x + 7, y + 9, col);
                break;
            case "hud":
                fill(c, x, y, x + 4, y + 4, col);
                fill(c, x + 5, y, x + 9, y + 4, col);
                fill(c, x, y + 5, x + 4, y + 9, col);
                fill(c, x + 5, y + 5, x + 9, y + 9, col);
                break;
            case "plus":
                fill(c, x + 4, y + 1, x + 5, y + 8, col);
                fill(c, x + 1, y + 4, x + 8, y + 5, col);
                break;
            case "back":
                fill(c, x + 4, y, x + 6, y + 1, col);
                fill(c, x + 3, y + 1, x + 5, y + 2, col);
                fill(c, x + 2, y + 2, x + 4, y + 3, col);
                fill(c, x + 1, y + 3, x + 3, y + 4, col);
                fill(c, x + 1, y + 4, x + 3, y + 5, col);
                fill(c, x + 2, y + 5, x + 4, y + 6, col);
                fill(c, x + 3, y + 6, x + 5, y + 7, col);
                fill(c, x + 4, y + 7, x + 6, y + 8, col);
                break;
            case "star":
                bitmap(c, x, y, col, "....#....", "...###...", "...###...", "#########", ".#######.", "..#####..", "..#####..", ".###.###.", ".#.....#.");
                break;
            case "look":
                bitmap(c, x, y, col, "....#....", "...###...", "...###...", "..#####..", ".#######.", ".#######.", ".#######.", ".#######.", "..#####..");
                break;
            case "Grid":
                bitmap(c, x, y, col, "####.####", "####.####", "####.####", ".........", ".........", "####.####", "####.####", "####.####");
                break;
            case "Compact":
                bitmap(c, x, y, col, "####.####", "####.####", ".........", "####.####", "####.####", ".........", "####.####", "####.####");
                break;
            case "List":
                bitmap(c, x, y, col, "#########", "#########", ".........", "#########", "#########", ".........", "#########", "#########");
                break;
            default:
                break;
        }
    }

    static void bitmap(DrawContext c, int x, int y, int col, String... rows) {
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                int start = i;
                while (i < rows[j].length() && rows[j].charAt(i) == '#') i++;
                if (i > start) fill(c, x + start, y + j, x + i, y + j + 1, col);
            }
        }
    }

    public static String keyName(int key) {
        if (key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_9) return "Num " + (key - GLFW.GLFW_KEY_KP_0);
        if (key == GLFW.GLFW_KEY_KP_ADD) return "Num +";
        if (key == GLFW.GLFW_KEY_KP_SUBTRACT) return "Num -";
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
            case GLFW.GLFW_KEY_UP: return "Up arrow";
            case GLFW.GLFW_KEY_DOWN: return "Down arrow";
            case GLFW.GLFW_KEY_LEFT: return "Left arrow";
            case GLFW.GLFW_KEY_RIGHT: return "Right arrow";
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

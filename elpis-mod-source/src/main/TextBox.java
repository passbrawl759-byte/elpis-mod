package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

/** Petite zone de texte (nom de preset, recherche, nom de waypoint). */
public class TextBox {
    public String text = "";
    public String hint;
    public boolean focused;
    public int max = 24;
    /** L'ecran transmet les vrais caracteres avec type() : on ne lit alors que Retour arriere et Entree. */
    boolean chars;

    void type(String s) {
        if (focused && text.length() + s.length() <= max) text += s;
    }

    public TextBox(String hint) {
        this.hint = hint;
    }

    /** A appeler une fois par image. Renvoie vrai si Entree vient d'etre appuyee. */
    public boolean update() {
        if (!focused) return false;
        boolean shift = Keys.shift();
        for (int k = 32; k <= 96 && !chars; k++) {
            if (Keys.typed(k)) add(Keys.charFor(k, shift));
        }
        for (int k = GLFW.GLFW_KEY_KP_0; k <= GLFW.GLFW_KEY_KP_9 && !chars; k++) {
            if (Keys.typed(k)) add(Keys.charFor(k, shift));
        }
        if (Keys.typed(GLFW.GLFW_KEY_BACKSPACE) && !text.isEmpty()) {
            text = text.substring(0, text.length() - 1);
        }
        return Keys.pressed(GLFW.GLFW_KEY_ENTER) || Keys.pressed(GLFW.GLFW_KEY_KP_ENTER);
    }

    private void add(char c) {
        if (c < 32 || text.length() >= max) return;
        text += c;
    }

    public void draw(DrawContext ctx, int x, int y, int w, int h) {
        Ui.rrect(ctx, x, y, w, h, 4, Ui.FIELD);
        Ui.rborder(ctx, x, y, w, h, 4, focused ? Ui.ACCENT : 0x40FFFFFF);
        int ty = y + (h - 8) / 2;
        if (text.isEmpty() && !focused) {
            Ui.text(ctx, Ui.fit(hint, w - 10), x + 5, ty, Ui.DIM);
            return;
        }
        String shown = text;
        while (shown.length() > 1 && Ui.tw(shown) > w - 14) shown = shown.substring(1);
        Ui.text(ctx, shown, x + 5, ty, 0xFFFFFFFF);
        if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
            ctx.fill(x + 6 + Ui.tw(shown), ty - 1, x + 7 + Ui.tw(shown), ty + 9, 0xFFFFFFFF);
        }
    }
}

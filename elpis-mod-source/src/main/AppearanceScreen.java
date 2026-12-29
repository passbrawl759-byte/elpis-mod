package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.util.List;

/** Reglages d'apparence des menus, plus la photo de fond prise en jeu. */
public class AppearanceScreen extends ModSettingsScreen {
    private static final String HELP = "Stand in front of a nice view with your shaders on, then press Capture. "
            + "The HUD hides by itself and the picture goes behind the main menu.";

    public AppearanceScreen(Screen parent) {
        super(parent, Look.MOD);
    }

    @Override
    protected String page() {
        return "look";
    }

    @Override
    protected void header(DrawContext ctx) {
        Ui.textShadow(ctx, "Appearance", cx, cy + 1, Ui.TEXT);
        Ui.text(ctx, "Make the menus yours", cx, cy + 12, Ui.DIM);
        if (button(ctx, "Resource packs", cx + cw - 96, cy + 1, 88, 18, false)) pending = () -> mc.setScreen(new PacksScreen(this));
    }

    @Override
    protected int extraH() {
        return Ui.wrap(HELP, cw - 110).size() * 10 + 26;
    }

    @Override
    protected void extra(DrawContext ctx, int x, int y, int w, boolean inArea) {
        List<String> lines = Ui.wrap(HELP, cw - 110);
        int h = extraH() - 4;
        Ui.rrect(ctx, x, y, w, h, 5, Ui.CARD);
        Ui.rborder(ctx, x, y, w, h, 5, Ui.BORDER);
        Ui.text(ctx, "Your own view", x + 8, y + 6, Ui.TEXT);
        for (int i = 0; i < lines.size(); i++) Ui.text(ctx, lines.get(i), x + 8, y + 18 + i * 10, Ui.DIM);
        boolean playing = mc.world != null;
        int bx = x + w - 82;
        int by = y + (h - 18) / 2;
        if (button(ctx, playing ? "Capture" : "In game only", bx, by, 74, 18, playing) && inArea && playing) {
            pending = Look::capture;
        }
    }
}

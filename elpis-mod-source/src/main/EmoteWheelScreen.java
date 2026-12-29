package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import org.lwjgl.glfw.GLFW;

/** Roue d'emotes en jeu : garder la touche, viser avec la souris, relacher. Un appui court la laisse ouverte. */
public class EmoteWheelScreen extends ElpisScreen {
    private final int key;
    private final Wheel wheel = new Wheel();
    boolean held = true;

    public EmoteWheelScreen(int key) {
        super("Emotes");
        this.key = key;
        Doll.refresh();
        if (!Shop.ready) Shop.refresh();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Le jeu reste net derriere la roue
    }

    @Override
    protected void frame(DrawContext ctx) {
        float open = appear(0, 0.26f);
        int cx = width / 2, cy = height / 2 - 8;
        float r = Math.min(width, height) * 0.37f;
        Ui.fade = open;
        Ui.glow(ctx, cx - 10, cy - 10, 20, 20, Math.round(r * 1.5f), 0xC0000000);
        if (scroll != 0) wheel.turnPage(scroll > 0 ? -1 : 1);
        int at = wheel.at(cx, cy, r, mx, my, held);
        Emote aimed = at < 0 ? null : Emotes.slot(wheel.page * Emotes.SLOTS + at);
        wheel.draw(this, ctx, cx, cy, r, open, at, -1);

        boolean center = at < 0 && Math.hypot(mx - cx, my - cy) < r * 0.3;
        String title = aimed != null ? aimed.name : at >= 0 ? "Empty" : Emotes.dancing() ? "Stop" : "Emotes";
        String sub = aimed != null ? Shop.owns(aimed) ? aimed.rarity : "Not owned" : at >= 0 ? "Click to choose" : (wheel.page + 1) + " / " + Emotes.PAGES;
        int w = Math.round(r * 0.62f);
        Ui.glow(ctx, cx - w / 2, cy - 12, w, 24, 10, 0xA0000000);
        java.util.List<String> lines = Ui.wrap(title, w);
        int y = cy - 3 - lines.size() * 5;
        for (String line : lines) Ui.textShadow(ctx, line, cx - Ui.tw(line) / 2, (y += 10) - 10, center && Emotes.dancing() ? Ui.ACCENT_LIGHT : Ui.TEXT);
        Ui.ctext(ctx, sub, cx, y + 1, aimed == null ? Ui.SOFT : WardrobeScreen.rarity(aimed.rarity));

        int by = Math.min(height - 22, cy + Math.round(r * 1.12f) + 6);
        wheel.dots(ctx, cx, by - 8);
        if (button(ctx, "Customize", cx - 40, by, 80, 18, false)) {
            pending = () -> mc.setScreen(new WardrobeScreen(null, "emotes"));
            return;
        }
        if (rpressed) {
            pending = this::close;
            return;
        }
        boolean let = held && GLFW.glfwGetKey(mc.getWindow().getHandle(), key) != GLFW.GLFW_PRESS;
        if (let && at < 0 && age < 0.3f) {
            held = false; // appui court : la roue reste ouverte, on choisit d'un clic
            return;
        }
        if (!let && Keys.pressed(key)) pending = this::close;
        if (!let && !pressed) return;
        if (pressed && at < 0 && !center) return;
        if (at >= 0 && aimed == null) pending = pressed ? () -> mc.setScreen(new WardrobeScreen(null, "emotes")) : this::close;
        else pending = () -> {
            close();
            if (aimed != null) Emotes.play(aimed);
            else if (pressed) Emotes.stop();
        };
    }
}

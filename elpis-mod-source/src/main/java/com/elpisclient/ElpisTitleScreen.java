package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;

/** Menu principal d'Elpis : logo E, boutons arrondis, paysage anime. */
public class ElpisTitleScreen extends ElpisScreen {
    public ElpisTitleScreen() {
        super("Elpis");
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    protected void frame(DrawContext ctx) {
        landscape(ctx);
        int cxm = width / 2;

        int logoH = 78;
        int bw = 190;
        int bh = 20;
        int gap = 4;
        int total = logoH + 22 + 5 * bh + 4 * gap;
        int top = Math.max(6, (height - total) / 2 - 6);
        Ui.logo(ctx, cxm - Ui.logoWidth(logoH) / 2, top, logoH);

        int y = top + logoH + 22;
        int x = cxm - bw / 2;
        if (menuButton(ctx, "Singleplayer", x, y, bw, bh, false)) {
            pending = () -> mc.setScreen(new SelectWorldScreen(this));
        }
        y += bh + gap;
        if (menuButton(ctx, "Multiplayer", x, y, bw, bh, false)) {
            pending = () -> mc.setScreen(new MultiplayerScreen(this));
        }
        y += bh + gap;
        if (menuButton(ctx, "Mods", x, y, bw, bh, true)) {
            pending = () -> mc.setScreen(new ModsScreen(this));
        }
        y += bh + gap;
        if (menuButton(ctx, "Options", x, y, bw, bh, false)) {
            pending = () -> mc.setScreen(new OptionsScreen(this, mc.options));
        }
        y += bh + gap;
        if (menuButton(ctx, "Quit Game", x, y, bw, bh, false)) {
            pending = () -> mc.scheduleStop();
        }

        Ui.text(ctx, "ElpisClient - 1.21.11", 5, height - 20, Ui.DIM);
        Ui.text(ctx, "Not affiliated with Mojang or Microsoft.", 5, height - 10, 0xFF6F6168);
    }

    private static final net.minecraft.util.Identifier BG =
            net.minecraft.util.Identifier.of("elpis", "textures/gui/title_bg.png");

    /** Paysage avec zoom lent, voile sombre et petales. */
    private void landscape(DrawContext ctx) {
        double t = (System.currentTimeMillis() % 3_600_000L) / 1000.0;
        float zoom = 1.08f + 0.06f * (float) Math.sin(t * 0.12);
        float scale = Math.max(width / 1308f, height / 736f) * zoom;
        float slide = (float) Math.sin(t * 0.07) * width * 0.015f;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((width - 1308 * scale) / 2f + slide, (height - 736 * scale) / 2f);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, BG,
                0, 0, 0f, 0f, 1308, 736, 1308, 736);
        ctx.getMatrices().popMatrix();

        ctx.fillGradient(0, 0, width, height, 0x35000000, 0x90100508);

        int[] colors = {0xD0F4B6E8, 0xD0C79BF2, 0xD0FFFFFF};
        for (int i = 0; i < 36; i++) {
            double speed = 9 + (i * 7) % 13;
            int y = (int) ((i * 53 + t * speed) % (height + 10)) - 5;
            int x = (int) ((i * 97 + t * speed * 0.6 + Math.sin(t + i) * 8) % (width + 10)) - 5;
            int size = 1 + i % 2;
            ctx.fill(x, y, x + size + 1, y + size, colors[i % 3]);
        }
    }

    private boolean menuButton(DrawContext ctx, String label, int x, int y, int w, int h, boolean accent) {
        boolean hover = hov(x, y, w, h);
        int bg = accent ? (hover ? Ui.ACCENT_LIGHT : Ui.ACCENT) : (hover ? 0xF02A141C : 0xF0180B10);
        Ui.rrect(ctx, x, y, w, h, 5, bg);
        Ui.rborder(ctx, x, y, w, h, 5, accent ? Ui.alpha(0xFFFFFF, 0x40) : (hover ? 0x90FFFFFF : 0x50FFFFFF));
        Ui.ctext(ctx, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        return pressed && hover;
    }
}

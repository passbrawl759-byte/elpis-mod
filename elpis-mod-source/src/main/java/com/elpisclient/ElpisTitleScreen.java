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

    private final float[] anim = new float[10];

    @Override
    protected void frame(DrawContext ctx) {
        landscape(ctx);
        int cxm = width / 2;
        int bw = 190, bh = 20, gap = 4;
        int logoH = Math.max(32, Math.min(70, height - 6 * (bh + gap) - 70));
        int top = Math.max(26, (height - (logoH + 20 + 6 * (bh + gap))) / 2);
        Ui.logo(ctx, cxm - Ui.logoWidth(logoH) / 2, top, logoH);
        Ui.ctext(ctx, "ELPIS CLIENT", cxm, top + logoH + 6, Ui.TEXT);

        int x = cxm - bw / 2;
        int y = top + logoH + 20;
        if (glass(ctx, 0, "Singleplayer", x, y, bw, bh)) pending = () -> mc.setScreen(new SelectWorldScreen(this));
        y += bh + gap;
        if (glass(ctx, 1, "Multiplayer", x, y, bw, bh)) pending = () -> mc.setScreen(new MultiplayerScreen(this));
        y += bh + gap;
        int half = (bw - gap) / 2;
        if (glass(ctx, 2, "Elpis Mods", x, y, half, bh)) pending = () -> mc.setScreen(new ModsScreen(this));
        if (glass(ctx, 3, "+ Add Mods", x + half + gap, y, half, bh)) pending = () -> openFolder("mods");
        if (hov(x + half + gap, y, half, bh)) tooltip = "Drop .jar files in the folder, then restart";
        y += bh + gap;
        if (glass(ctx, 4, "Resource Packs", x, y, bw, bh)) pending = this::openPacks;
        y += bh + gap;
        if (glass(ctx, 5, "Options", x, y, bw, bh)) pending = () -> mc.setScreen(new OptionsScreen(this, mc.options));
        y += bh + gap;
        if (glass(ctx, 6, "Quit Game", x, y, bw, bh)) pending = () -> mc.scheduleStop();

        // Barre du compte, en haut a droite
        String name = mc.getSession().getUsername();
        int nw = Ui.tw(name) + 16;
        int rx = width - 6 - 48;
        if (glass(ctx, 7, "Cape", rx, 6, 48, 18)) pending = () -> mc.setScreen(new CapeScreen(this));
        if (glass(ctx, 8, "Account", rx -= 52 + gap, 6, 52, 18)) pending = () -> openLauncher("account");
        if (hov(rx, 6, 52, 18)) tooltip = "Closes the game and opens the launcher";
        if (glass(ctx, 9, "Skin", rx -= 36 + gap, 6, 36, 18)) pending = () -> openLauncher("skin");
        if (hov(rx, 6, 36, 18)) tooltip = "Closes the game and opens the launcher";
        Ui.rrect(ctx, rx - gap - nw, 6, nw, 18, 6, 0x55180A10);
        Ui.rborder(ctx, rx - gap - nw, 6, nw, 18, 6, 0x40FFFFFF);
        Ui.ctext(ctx, name, rx - gap - nw / 2, 11, Ui.TEXT);

        Ui.text(ctx, "ElpisClient - 1.21.11", 5, height - 20, Ui.DIM);
        Ui.text(ctx, "Not affiliated with Mojang or Microsoft.", 5, height - 10, 0xFF6F6168);
    }

    /** Demande une page au launcher : il la lit quand le jeu se ferme. */
    private void openLauncher(String page) {
        try {
            java.nio.file.Files.writeString(mc.runDirectory.toPath().resolve("elpis-action.txt"), page);
            mc.scheduleStop();
        } catch (java.io.IOException ignored) {
        }
    }

    private void openFolder(String folder) {
        java.nio.file.Path dir = mc.runDirectory.toPath().resolve(folder);
        try {
            java.nio.file.Files.createDirectories(dir);
        } catch (java.io.IOException ignored) {
        }
        net.minecraft.util.Util.getOperatingSystem().open(dir);
    }

    private void openPacks() {
        mc.setScreen(new net.minecraft.client.gui.screen.pack.PackScreen(
                mc.getResourcePackManager(),
                manager -> {
                    mc.options.refreshResourcePacks(manager);
                    mc.setScreen(this);
                },
                mc.getResourcePackDir(),
                net.minecraft.text.Text.translatable("resourcePack.title")));
    }

    /** Bouton en verre : translucide, reflet en haut, fondu cerise au survol. */
    boolean glass(DrawContext ctx, int id, String label, int x, int y, int w, int h) {
        boolean hover = hov(x, y, w, h);
        anim[id] += ((hover ? 1f : 0f) - anim[id]) * Math.min(1f, dt * 12f);
        float t = anim[id];
        Ui.rrect(ctx, x, y, w, h, 6, Ui.mix(0x55180A10, 0xB0E4163A, t));
        Ui.rrect(ctx, x + 2, y + 1, w - 4, h / 2 - 1, 4, Ui.mix(0x14FFFFFF, 0x30FFFFFF, t));
        Ui.rborder(ctx, x, y, w, h, 6, Ui.mix(0x40FFFFFF, 0xC0FF8A9C, t));
        Ui.ctext(ctx, label, x + w / 2, y + (h - 8) / 2, Ui.TEXT);
        return pressed && hover;
    }

    private static final net.minecraft.util.Identifier BG =
            net.minecraft.util.Identifier.of("elpis", "textures/gui/title_bg.png");

    /** Paysage avec zoom lent, voile sombre et petales. */
    void landscape(DrawContext ctx) {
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

}

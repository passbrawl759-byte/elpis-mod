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
        if (glass(ctx, 3, "+ Add Mods", x + half + gap, y, half, bh)) pending = () -> mc.setScreen(new AddModsScreen(this));
        if (hov(x + half + gap, y, half, bh)) tooltip = "Search and install mods from Modrinth";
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
        if (glass(ctx, 8, "Account", rx -= 52 + gap, 6, 52, 18)) pending = () -> mc.setScreen(new AccountScreen(this));
        if (glass(ctx, 9, "Skin", rx -= 36 + gap, 6, 36, 18)) pending = () -> mc.setScreen(new SkinScreen(this));
        Ui.rrect(ctx, rx - gap - nw, 6, nw, 18, 6, 0x55180A10);
        Ui.rborder(ctx, rx - gap - nw, 6, nw, 18, 6, 0x40FFFFFF);
        Ui.ctext(ctx, name, rx - gap - nw / 2, 11, Ui.TEXT);

        Ui.text(ctx, "ElpisClient - 1.21.11", 5, height - 20, Ui.DIM);
        Ui.text(ctx, "Not affiliated with Mojang or Microsoft.", 5, height - 10, 0xFF6F6168);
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

}

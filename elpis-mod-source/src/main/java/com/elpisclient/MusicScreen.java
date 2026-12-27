package com.elpisclient;

import net.minecraft.client.gui.DrawContext;

/** Libere la souris pour utiliser le lecteur Spotify, sans cacher le jeu. Le widget lit lui-meme les clics. */
final class MusicScreen extends ElpisScreen {
    MusicScreen() {
        super("Spotify");
    }

    @Override
    protected void frame(DrawContext ctx) {
        if (Keys.pressed(MusicWidget.openKey())) pending = this::close;
        if (scroll != 0) MusicWidget.changeVolume((int) Math.signum(scroll) * 5);
        String hint = "Click the player  -  scroll to change the volume  -  Esc to go back";
        int w = Ui.tw(hint) + 12;
        Ui.rrect(ctx, (width - w) / 2, height - 60, w, 14, 4, Ui.alpha(Ui.BTN, 0xB0));
        Ui.ctext(ctx, hint, width / 2, height - 57, Ui.SOFT);
    }

    /** Le jeu reste visible, sans flou. */
    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    /** La partie continue pendant qu'on choisit sa musique. */
    @Override
    public boolean shouldPause() {
        return false;
    }
}

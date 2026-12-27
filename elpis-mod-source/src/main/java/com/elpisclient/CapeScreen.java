package com.elpisclient;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

import java.util.List;

/** Choix de la cape depuis le menu principal. */
public class CapeScreen extends ElpisScreen {
    private final ElpisTitleScreen parent;
    private int first; // premiere ligne visible

    public CapeScreen(ElpisTitleScreen parent) {
        super("Capes");
        this.parent = parent;
    }

    @Override
    public void close() {
        mc.setScreen(parent);
    }

    @Override
    protected void frame(DrawContext ctx) {
        List<CapeManager.Entry> capes = CapeManager.entries();
        int cols = 5, cw = 56, ch = 54, gap = 4;
        int all = (capes.size() + 1 + cols - 1) / cols;
        int rows = Math.max(1, Math.min(all, (height - 28 - 28) / (ch + gap)));
        first = Math.max(0, Math.min(all - rows, first - (int) Math.signum(scroll)));
        int pw = cols * (cw + gap) + 12;
        int ph = rows * (ch + gap) + 28;
        int px = (width - pw) / 2;
        int py = Math.max(2, (height - ph - 24) / 2);
        Ui.glow(ctx, px, py, pw, ph, 16, 0x60000000);
        Ui.rrect(ctx, px, py, pw, ph, 9, Ui.PANEL);
        Ui.rborder(ctx, px, py, pw, ph, 9, 0x38FFFFFF);
        Ui.ctext(ctx, "Capes", width / 2, py + 9, Ui.TEXT);

        if (all > rows) { // barre de defilement
            int track = ph - 34, bar = Math.max(10, track * rows / all);
            Ui.rrect(ctx, px + pw - 5, py + 26 + (track - bar) * first / (all - rows), 3, bar, 1, Ui.alpha(Ui.ACCENT_LIGHT, 0xA0));
        }
        for (int k = first * cols; k <= capes.size() && k < (first + rows) * cols; k++) {
            int i = k - first * cols;
            String n = k == 0 ? "none" : capes.get(k - 1).id();
            int x = px + 8 + (i % cols) * (cw + gap);
            int y = py + 24 + (i / cols) * (ch + gap);
            boolean selected = n.equals(CapeManager.mine());
            boolean hover = hov(x, y, cw, ch);
            Ui.rrect(ctx, x, y, cw, ch, 5, selected ? Ui.alpha(Ui.ACCENT, 0xC0) : hover ? Ui.CARD_HOVER : 0x50000000);
            Ui.rborder(ctx, x, y, cw, ch, 5, hover || selected ? Ui.alpha(Ui.ACCENT_LIGHT, 0xC0) : 0x30FFFFFF);
            Identifier texture = k == 0 ? null : CapeManager.texture(n);
            if (texture != null) {
                ctx.drawTexture(RenderPipelines.GUI_TEXTURED, texture,
                        x + (cw - 20) / 2, y + 5, 1f, 1f, 20, 32, 10, 16, 64, 32);
            }
            Ui.ctext(ctx, Ui.fit(k == 0 ? "None" : capes.get(k - 1).label(), cw - 4), x + cw / 2, y + ch - 12, Ui.TEXT);
            if (clicked(x, y, cw, ch)) CapeManager.select(n);
        }
        if (button(ctx, "Back", width / 2 - 40, Math.min(height - 20, py + ph + 4), 80, 18, false)) pending = this::close;
    }
}

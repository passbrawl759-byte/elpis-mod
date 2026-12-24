package com.elpisclient;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/** Choix de la cape depuis le menu principal. */
public class CapeScreen extends ElpisScreen {
    private final ElpisTitleScreen parent;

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
        parent.landscape(ctx);
        String[] names = CapeManager.NAMES;
        int cols = 5, cw = 56, ch = 54, gap = 4;
        int rows = (names.length + 1 + cols - 1) / cols;
        int pw = cols * (cw + gap) + 12;
        int ph = rows * (ch + gap) + 28;
        int px = (width - pw) / 2;
        int py = Math.max(2, (height - ph - 24) / 2);
        Ui.rrect(ctx, px, py, pw, ph, 8, 0x90180A10);
        Ui.rborder(ctx, px, py, pw, ph, 8, 0x50FFFFFF);
        Ui.ctext(ctx, "Capes", width / 2, py + 9, Ui.TEXT);

        for (int i = 0; i <= names.length; i++) {
            String n = i == 0 ? "none" : names[i - 1];
            int x = px + 8 + (i % cols) * (cw + gap);
            int y = py + 24 + (i / cols) * (ch + gap);
            boolean selected = n.equals(CapeManager.mine());
            boolean hover = hov(x, y, cw, ch);
            Ui.rrect(ctx, x, y, cw, ch, 5, selected ? 0xC0E4163A : hover ? 0x80501020 : 0x50000000);
            Ui.rborder(ctx, x, y, cw, ch, 5, hover || selected ? 0xC0FF8A9C : 0x30FFFFFF);
            if (i > 0) {
                ctx.drawTexture(RenderPipelines.GUI_TEXTURED, Identifier.of("elpis", "textures/cape/" + n + ".png"),
                        x + (cw - 20) / 2, y + 5, 1f, 1f, 20, 32, 10, 16, 64, 32);
            }
            Ui.ctext(ctx, Ui.fit(i == 0 ? "None" : n.replace('_', ' '), cw - 4), x + cw / 2, y + ch - 12, Ui.TEXT);
            if (clicked(x, y, cw, ch)) CapeManager.select(n);
        }
        if (button(ctx, "Back", width / 2 - 40, Math.min(height - 20, py + ph + 4), 80, 18, false)) pending = this::close;
    }
}

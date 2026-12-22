package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

/** Reglages generaux du client : touche du menu, remises a zero. */
public class SettingsScreen extends FrameScreen {
    private boolean listening;

    public SettingsScreen(Screen parent) {
        super("Settings", parent);
    }

    @Override
    protected String page() {
        return "settings";
    }

    @Override
    protected boolean contentBlocksEsc() {
        return listening;
    }

    @Override
    protected boolean escapeContent() {
        if (listening) {
            listening = false;
            return true;
        }
        return false;
    }

    @Override
    protected void content(DrawContext ctx) {
        Ui.textShadow(ctx, "Settings", cx, cy + 1, 0xFFFFFFFF);
        Ui.text(ctx, "Elpis Client", cx, cy + 12, Ui.DIM);

        if (listening) {
            int k = Keys.firstPressed();
            if (k == 256) {
                listening = false;
            } else if (k >= 0) {
                ElpisConfig.menuKey = k;
                ElpisConfig.save();
                listening = false;
            }
        }

        int rw = cw - 8;
        int rowH = 24;
        int gap = 5;
        int y = cy + 30;

        // Touche du menu
        card(ctx, y, rw, rowH);
        Ui.text(ctx, "Menu key", cx + 8, y + 8, 0xFFFFFFFF);
        int bw = 96;
        int bx = cx + rw - 8 - bw;
        boolean hover = hov(bx, y + 3, bw, rowH - 6);
        Ui.rrect(ctx, bx, y + 3, bw, rowH - 6, 4, listening ? Ui.alpha(Ui.ACCENT, 0x55) : (hover ? Ui.CARD_HOVER : 0xFF140A0E));
        Ui.rborder(ctx, bx, y + 3, bw, rowH - 6, 4, listening ? Ui.ACCENT : Ui.BORDER);
        Ui.ctext(ctx, listening ? "> Press a key <" : Ui.keyName(ElpisConfig.menuKey), bx + bw / 2, y + 8, 0xFFFFFFFF);
        if (pressed && hover && !listening) listening = true;
        y += rowH + gap;
        Ui.text(ctx, "Click the key button, then press the key you want. Esc cancels.", cx + 2, y, 0xFF6F6168);
        y += 16;

        // Actions
        y = action(ctx, "Reset menu key", "Back to Right Shift", y, rw, rowH, () -> {
            ElpisConfig.menuKey = 344;
            ElpisConfig.save();
        }) + gap;
        y = action(ctx, "Reset HUD positions", "Put every widget back where it started", y, rw, rowH, () -> {
            for (ElpisModule m : ModRegistry.ALL) {
                if (m.isHud()) m.resetPosition();
            }
            ElpisConfig.save();
        }) + gap;
        y = action(ctx, "Reset all mod settings", "Colors, sizes and options of every mod", y, rw, rowH, () -> {
            for (ElpisModule m : ModRegistry.ALL) m.resetSettings();
            ElpisConfig.save();
        }) + gap;
        action(ctx, "Disable all mods", "Turn every mod off", y, rw, rowH, () -> {
            for (ElpisModule m : ModRegistry.ALL) ModRegistry.set(m, false, mc, false);
            ElpisConfig.save();
        });
    }

    private void card(DrawContext ctx, int y, int rw, int h) {
        Ui.rrect(ctx, cx, y, rw, h, 5, Ui.CARD);
        Ui.rborder(ctx, cx, y, rw, h, 5, Ui.BORDER);
    }

    private int action(DrawContext ctx, String label, String sub, int y, int rw, int h, Runnable run) {
        card(ctx, y, rw, h);
        Ui.text(ctx, label, cx + 8, y + 4, 0xFFFFFFFF);
        Ui.text(ctx, sub, cx + 8, y + 14, Ui.DIM);
        int bw = 56;
        int bx = cx + rw - 8 - bw;
        if (button(ctx, "Apply", bx, y + 3, bw, h - 6, false)) run.run();
        return y + h;
    }
}

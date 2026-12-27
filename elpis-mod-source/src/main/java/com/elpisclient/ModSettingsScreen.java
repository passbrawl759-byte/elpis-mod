package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

/** Reglages d'un mod : interrupteur, curseurs, couleurs, choix, touches, position du widget. */
public class ModSettingsScreen extends FrameScreen {
    private final ElpisModule mod;
    private float scrollY;
    private float scrollTarget;
    private Setting dragging;
    private int dragX;
    private int dragW;
    private Setting listening;

    public ModSettingsScreen(Screen parent, ElpisModule mod) {
        super(mod.name, parent);
        this.mod = mod;
    }

    @Override
    protected String page() {
        return "mods";
    }

    @Override
    protected boolean contentBlocksEsc() {
        return listening != null;
    }

    @Override
    protected boolean escapeContent() {
        if (listening != null) {
            listening = null;
            return true;
        }
        return false;
    }

    protected void header(DrawContext ctx) {
        // En-tete : retour, icone, nom, interrupteur
        boolean backHover = hov(cx, cy, 24, 20);
        Ui.rrect(ctx, cx, cy, 24, 20, 5, backHover ? Ui.CARD_HOVER : Ui.BTN);
        Ui.rborder(ctx, cx, cy, 24, 20, 5, backHover ? Ui.BORDER_HOVER : Ui.BORDER);
        Ui.icon(ctx, "back", cx + 8, cy + 6, 0xFFFFFFFF);
        if (pressed && backHover) pending = () -> mc.setScreen(new ModsScreen(parent));

        Ui.rrect(ctx, cx + 30, cy - 1, 22, 22, 5, Ui.ICON_BOX);
        Ui.item(ctx, mod.stack(), cx + 33, cy + 2);
        int tx = cx + cw - 30;
        Ui.textShadow(ctx, Ui.fit(mod.name, tx - cx - 62), cx + 58, cy + 2, 0xFFFFFFFF);
        String d = (mod.working() ? "" : "[soon] ") + mod.desc;
        Ui.text(ctx, Ui.fit(d, tx - cx - 62), cx + 58, cy + 13, Ui.DIM);

        float target = mod.enabled ? 1f : 0f;
        if (mod.anim < 0) mod.anim = target;
        mod.anim = to(mod.anim, target, 14f);
        Ui.toggle(ctx, tx, cy + 5, mod.anim);
        if (clicked(tx - 3, cy, 28, 22)) ModRegistry.toggle(mod);
    }

    /** Bloc en plus, sous les reglages. */
    protected int extraH() {
        return 0;
    }

    protected void extra(DrawContext ctx, int x, int y, int w, boolean inArea) {
    }

    @Override
    protected void content(DrawContext ctx) {
        header(ctx);

        int gy = cy + 32;
        int gh = cy + ch - gy;

        if (!mod.working()) {
            Ui.ctext(ctx, "This mod is not available yet.", cx + cw / 2, gy + 30, 0xFFFFFFFF);
            Ui.ctext(ctx, "It is planned for a future update.", cx + cw / 2, gy + 44, Ui.DIM);
            return;
        }

        // Hauteur totale du contenu
        int rowH = 22;
        int gap = 4;
        int previewH = mod.isHud() ? Math.max(34, Math.round(mod.lastH * mod.scale()) + 16) : 0;
        int n = mod.settings.size();
        int contentH = 0;
        if (previewH > 0) contentH += previewH + gap;
        contentH += n * (rowH + gap) + extraH();
        if (mod.isHud()) contentH += 22 + gap;
        if (n > 0) contentH += 22 + gap;
        if (n == 0 && previewH == 0) contentH = 30;
        int maxScroll = Math.max(0, contentH - gh);

        if (hov(cx, gy, cw, gh) && scroll != 0) scrollTarget -= (float) scroll * 24f;
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        scrollY = to(scrollY, scrollTarget, 16f);
        if (Math.abs(scrollTarget - scrollY) < 0.3f) scrollY = scrollTarget;

        // Touche en cours de choix
        if (listening != null) {
            int k = Keys.firstPressed();
            if (k == 256) {
                listening = null;
            } else if (k >= 0) {
                listening.set(k);
                listening = null;
                ElpisConfig.save();
            }
        }

        // Curseur en cours de deplacement
        if (dragging != null) {
            if (down) {
                double f = (mx - dragX) / (double) dragW;
                f = Math.max(0, Math.min(1, f));
                dragging.set(dragging.min + f * (dragging.max - dragging.min));
            } else {
                dragging = null;
                ElpisConfig.save();
            }
        }

        int rw = cw - 8;
        int y = gy - Math.round(scrollY);
        boolean inArea = hov(cx, gy, cw, gh);
        ctx.enableScissor(cx, gy, cx + cw, gy + gh);

        if (previewH > 0) {
            Ui.rrect(ctx, cx, y, rw, previewH, 5, Ui.CARD);
            Ui.rborder(ctx, cx, y, rw, previewH, 5, Ui.BORDER);
            Ui.text(ctx, "Preview", cx + rw - Ui.tw("Preview") - 6, y + 5, Ui.FAINT);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(cx + 10f, y + 8f);
            ctx.getMatrices().scale(mod.scale(), mod.scale());
            try {
                HudRenderer.drawContent(ctx, mc, mod, true, true);
            } catch (Exception e) {
                // apercu indisponible
            }
            ctx.getMatrices().popMatrix();
            y += previewH + gap;
        }

        for (Setting s : mod.settings) {
            row(ctx, s, cx, y, rw, rowH, inArea);
            y += rowH + gap;
        }

        if (extraH() > 0) {
            extra(ctx, cx, y, rw, inArea);
            y += extraH();
        }
        if (mod.isHud()) {
            int bw = (rw - gap) / 2;
            if (inArea && button(ctx, "Edit position", cx, y, bw, 20, true)) {
                pending = () -> mc.setScreen(new HudEditorScreen(parent));
            } else if (!inArea) {
                button(ctx, "Edit position", cx, y, bw, 20, true);
            }
            if (inArea && button(ctx, "Reset position", cx + bw + gap, y, bw, 20, false)) {
                mod.resetPosition();
                ElpisConfig.save();
            } else if (!inArea) {
                button(ctx, "Reset position", cx + bw + gap, y, bw, 20, false);
            }
            y += 22 + gap;
        }
        if (n > 0) {
            if (button(ctx, "Reset settings", cx, y, rw, 20, false) && inArea) {
                mod.resetSettings();
                ElpisConfig.save();
            }
            y += 22 + gap;
        }
        if (n == 0 && previewH == 0) {
            Ui.text(ctx, "This mod has no settings.", cx + 4, y + 6, Ui.DIM);
        }
        ctx.disableScissor();

        scrollbar(ctx, gy, gh, contentH, maxScroll, scrollY);
    }

    private void row(DrawContext ctx, Setting s, int x, int y, int w, int h, boolean inArea) {
        Ui.rrect(ctx, x, y, w, h, 5, Ui.CARD);
        Ui.rborder(ctx, x, y, w, h, 5, Ui.BORDER);
        Ui.text(ctx, Ui.fit(s.label, w / 2 - 6), x + 8, y + (h - 8) / 2, 0xFFFFFFFF);
        int right = x + w - 8;
        int cyMid = y + h / 2;

        switch (s.type) {
            case BOOL: {
                Ui.toggle(ctx, right - 22, cyMid - 5, hover("set:" + s.id, s.bool()));
                if (inArea && clicked(right - 26, y, 30, h)) {
                    s.set(s.bool() ? 0 : 1);
                    ElpisConfig.save();
                }
                break;
            }
            case SLIDER: {
                int trackW = Math.min(96, w / 2 - 50);
                int trackX = right - trackW;
                double f = (s.value - s.min) / (s.max - s.min);
                Ui.rrect(ctx, trackX, cyMid - 2, trackW, 4, 2, Ui.OFF);
                Ui.rrect(ctx, trackX, cyMid - 2, Math.max(4, (int) (trackW * f)), 4, 2, Ui.ACCENT);
                int kx = trackX + (int) (trackW * f) - 3;
                float grab = hover("knob:" + s.id, dragging == s || inArea && hov(trackX - 4, y, trackW + 8, h));
                Ui.glow(ctx, kx, cyMid - 4, 8, 8, 5, Ui.alpha(Ui.ACCENT, (int) (0x90 * grab)));
                Ui.rrect(ctx, kx, cyMid - 4, 8, 8, 99, 0xFFFFFFFF);
                String v = s.display();
                Ui.text(ctx, v, trackX - 8 - Ui.tw(v), y + (h - 8) / 2, Ui.DIM);
                if (inArea && clicked(trackX - 4, y, trackW + 8, h)) {
                    dragging = s;
                    dragX = trackX;
                    dragW = trackW;
                }
                break;
            }
            case COLOR: {
                int sz = 10;
                int g = 2;
                int totalW = s.palette.length * (sz + g) - g;
                int sx = right - totalW;
                for (int i = 0; i < s.palette.length; i++) {
                    int c = s.palette[i];
                    int bx = sx + i * (sz + g);
                    boolean sel = s.color() == c;
                    Ui.rrect(ctx, bx, cyMid - 5, sz, sz, 3, c);
                    if (sel) Ui.rborder(ctx, bx - 1, cyMid - 6, sz + 2, sz + 2, 3, 0xFFFFFFFF);
                    else Ui.rborder(ctx, bx, cyMid - 5, sz, sz, 3, 0x40FFFFFF);
                    if (inArea && s.palette == Look.COLORS && hov(bx, cyMid - 5, sz, sz)) tooltip = Look.NAMES[i];
                    if (inArea && clicked(bx, cyMid - 5, sz, sz)) {
                        s.set((double) (c & 0xFFFFFFFFL));
                        ElpisConfig.save();
                    }
                }
                break;
            }
            case CHOICE: {
                int vw = 74;
                int bx = right - vw - 28;
                boolean h1 = hov(bx, y + 3, 13, h - 6);
                boolean h2 = hov(right - 13, y + 3, 13, h - 6);
                Ui.rrect(ctx, bx, y + 3, 13, h - 6, 3, h1 ? Ui.CARD_HOVER : Ui.BTN);
                Ui.rrect(ctx, right - 13, y + 3, 13, h - 6, 3, h2 ? Ui.CARD_HOVER : Ui.BTN);
                Ui.ctext(ctx, "<", bx + 6, y + (h - 8) / 2, 0xFFFFFFFF);
                Ui.ctext(ctx, ">", right - 6, y + (h - 8) / 2, 0xFFFFFFFF);
                Ui.ctext(ctx, s.choice(), bx + 13 + (vw + 2) / 2, y + (h - 8) / 2, Ui.ACCENT_LIGHT);
                if (inArea && pressed && (h1 || h2)) {
                    s.set(s.intValue() + (h2 ? 1 : -1));
                    ElpisConfig.save();
                }
                break;
            }
            case KEY: {
                int bw = 84;
                int bx = right - bw;
                boolean hover = hov(bx, y + 3, bw, h - 6);
                boolean listen = listening == s;
                Ui.rrect(ctx, bx, y + 3, bw, h - 6, 4, listen ? Ui.alpha(Ui.ACCENT, 0x55) : (hover ? Ui.CARD_HOVER : Ui.BTN));
                Ui.rborder(ctx, bx, y + 3, bw, h - 6, 4, listen ? Ui.ACCENT : Ui.BORDER);
                Ui.ctext(ctx, listen ? "> Press a key <" : Ui.fit(s.display(), bw - 6), bx + bw / 2, y + (h - 8) / 2, 0xFFFFFFFF);
                if (inArea && pressed && hover) listening = s;
                break;
            }
            default:
                break;
        }
    }
}

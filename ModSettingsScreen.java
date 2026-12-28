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
    private Setting writing;
    private Setting picking; // couleur ouverte dans le nuancier
    private final TextBox box = new TextBox("");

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
        return listening != null || writing != null;
    }

    @Override
    protected boolean escapeContent() {
        if (listening != null) {
            listening.set(0); // Echap : plus aucune touche
            listening = null;
            ElpisConfig.save();
            return true;
        }
        if (writing != null) {
            writing = null;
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
        int previewH = mod.isHud() ? Math.max(34, Math.min(180, Math.round(mod.lastH * mod.scale()) + 16)) : mod.previewFn != null ? 44 : 0;
        int n = mod.settings.size();
        int contentH = 0;
        if (previewH > 0) contentH += previewH + gap;
        contentH += n * (rowH + gap) + extraH() + (picking != null ? PICKER : 0);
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
            if (k >= 0 && k != 256) {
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
            float fit = mod.isHud() ? Math.min(1f, Math.min((previewH - 16f) / (mod.lastH * mod.scale()), (rw - 20f) / (mod.lastW * mod.scale()))) * mod.scale() : 1f;
            ctx.getMatrices().scale(fit, fit);
            try {
                if (mod.isHud()) HudRenderer.drawContent(ctx, mc, mod, true, true);
                else mod.previewFn.draw(ctx, mc, mod);
            } catch (Exception e) {
                // apercu indisponible
            }
            ctx.getMatrices().popMatrix();
            y += previewH + gap;
        }

        for (Setting s : mod.settings) {
            row(ctx, s, cx, y, rw, rowH, inArea);
            y += rowH + gap;
            if (s == picking) {
                picker(ctx, s, cx, y - gap + 2, rw, inArea);
                y += PICKER;
            }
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
                boolean free = s.palette == Setting.PALETTE;
                int sx = right - totalW - (free ? sz + g : 0);
                if (free) {
                    // Derniere case : n'importe quelle couleur
                    int bx = right - sz;
                    for (int i = 0; i < sz; i++) ctx.fill(bx + i, cyMid - 5, bx + i + 1, cyMid + 5, 0xFF000000 | java.awt.Color.HSBtoRGB(i / (float) sz, 0.75f, 1f));
                    boolean own = java.util.Arrays.stream(s.palette).noneMatch(c -> c == s.color());
                    if (own) ctx.fill(bx + 2, cyMid - 3, bx + sz - 2, cyMid + 3, s.color());
                    Ui.rborder(ctx, bx - 1, cyMid - 6, sz + 2, sz + 2, 3, own || picking == s ? 0xFFFFFFFF : 0x40FFFFFF);
                    if (inArea && hov(bx, cyMid - 5, sz, sz)) tooltip = "Any color";
                    if (inArea && clicked(bx, cyMid - 5, sz, sz)) picking = picking == s ? null : s;
                }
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
                Ui.ctext(ctx, listen ? "Key, or Esc: none" : Ui.fit(s.display(), bw - 6), bx + bw / 2, y + (h - 8) / 2, 0xFFFFFFFF);
                if (inArea && pressed && hover) listening = s;
                break;
            }
            case TEXT: {
                int bw = Math.min(170, w / 2 - 10);
                int bx = right - bw;
                box.focused = writing == s;
                box.max = 80;
                box.chars = true;
                if (writing == s) {
                    boolean enter = box.update();
                    s.text = box.text;
                    box.draw(ctx, bx, y + 3, bw, h - 6);
                    if (enter || pressed && !hov(bx, y, bw, h)) {
                        writing = null;
                        ElpisConfig.save();
                    }
                } else {
                    box.text = s.text;
                    box.draw(ctx, bx, y + 3, bw, h - 6);
                    if (inArea && clicked(bx, y, bw, h)) {
                        writing = s;
                        box.text = s.text;
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharInput input) {
        if (writing == null || !input.isValidChar()) return super.charTyped(input);
        box.type(input.asString());
        return true;
    }

    /** Ouvre le nuancier d'une couleur (tests). */
    void pick(String id) {
        picking = mod.s(id);
    }

    private static final int PICKER = 66;
    private boolean pickHue;
    private boolean pickTone;
    private float hue;
    private Setting hueOf;

    /** Nuancier : teinte dans la barre, clarte et intensite dans le carre. */
    private void picker(DrawContext ctx, Setting s, int x, int y, int w, boolean inArea) {
        float[] hsb = java.awt.Color.RGBtoHSB(s.color() >> 16 & 255, s.color() >> 8 & 255, s.color() & 255, null);
        if (hueOf != s) {
            hueOf = s;
            hue = hsb[0];
        }
        Ui.rrect(ctx, x, y, w, PICKER - 6, 5, Ui.CARD);
        int bx = x + 8, by = y + 6, bw = w - 40, bh = 34, hy = by + bh + 5;
        for (int i = 0; i < bw; i += 2) {
            int top = 0xFF000000 | java.awt.Color.HSBtoRGB(hue, i / (float) bw, 1f);
            ctx.fillGradient(bx + i, by, Math.min(bx + bw, bx + i + 2), by + bh, top, 0xFF000000);
            ctx.fill(bx + i, hy, Math.min(bx + bw, bx + i + 2), hy + 7, 0xFF000000 | java.awt.Color.HSBtoRGB(i / (float) bw, 0.85f, 1f));
        }
        if (inArea && clicked(bx, by, bw, bh)) pickTone = true;
        if (inArea && clicked(bx, hy - 1, bw, 9)) pickHue = true;
        float fx = Math.max(0, Math.min(1, (mx - bx) / (float) bw)), fy = Math.max(0, Math.min(1, (my - by) / (float) bh));
        if (pickTone) {
            hsb[1] = fx;
            hsb[2] = 1 - fy;
        } else if (pickHue) {
            hue = Math.min(0.999f, fx);
        }
        if (pickTone || pickHue) {
            s.set((double) ((0xFF000000 | java.awt.Color.HSBtoRGB(hue, hsb[1], hsb[2])) & 0xFFFFFFFFL));
            if (!down) {
                pickTone = false;
                pickHue = false;
                ElpisConfig.save();
            }
        }
        int px = bx + Math.round(hsb[1] * bw), py = by + Math.round((1 - hsb[2]) * bh);
        Ui.rborder(ctx, px - 3, py - 3, 6, 6, 3, 0xFFFFFFFF);
        ctx.fill(bx + Math.round(hue * bw) - 1, hy - 1, bx + Math.round(hue * bw) + 1, hy + 8, 0xFFFFFFFF);
        Ui.rrect(ctx, x + w - 26, by, 18, bh + 12, 4, s.color());
    }
}

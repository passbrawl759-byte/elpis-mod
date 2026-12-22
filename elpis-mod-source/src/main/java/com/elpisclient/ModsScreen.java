package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.List;

/** Liste des mods (grille ou liste), filtres par categorie et recherche. */
public class ModsScreen extends FrameScreen {
    private static ModCategory filter = null;
    private static boolean grid = true;
    private static final TextBox SEARCH = new TextBox("Search...");

    private float scrollY;
    private float scrollTarget;

    public ModsScreen(Screen parent) {
        super("Elpis Mods", parent);
        SEARCH.focused = false;
    }

    @Override
    protected String page() {
        return "mods";
    }

    @Override
    protected boolean contentBlocksEsc() {
        return SEARCH.focused;
    }

    @Override
    protected boolean escapeContent() {
        if (SEARCH.focused) {
            SEARCH.focused = false;
            return true;
        }
        return false;
    }

    private List<ElpisModule> visible() {
        List<ElpisModule> out = new ArrayList<>();
        String q = SEARCH.text.trim().toLowerCase();
        for (ElpisModule m : ModRegistry.ALL) {
            if (filter != null && m.category != filter) continue;
            if (!q.isEmpty() && !m.name.toLowerCase().contains(q) && !m.desc.toLowerCase().contains(q)) continue;
            out.add(m);
        }
        return out;
    }

    @Override
    protected void content(DrawContext ctx) {
        List<ElpisModule> mods = visible();

        // En-tete
        String title = filter == null ? "All mods" : filter.label + " mods";
        Ui.textShadow(ctx, title, cx, cy + 1, 0xFFFFFFFF);
        Ui.text(ctx, mods.size() + " mods", cx, cy + 12, Ui.DIM);

        int sw = 118;
        int sx = cx + cw - sw;
        boolean searchHover = hov(sx, cy, sw, 16);
        if (pressed) SEARCH.focused = searchHover;
        SEARCH.update();
        SEARCH.draw(ctx, sx, cy, sw, 16);

        // Grille / Liste
        int gx = sx - 8 - 62;
        Ui.rrect(ctx, gx, cy, 62, 16, 4, 0xFF140A0E);
        Ui.rborder(ctx, gx, cy, 62, 16, 4, Ui.BORDER);
        if (viewButton(ctx, "Grid", gx + 2, cy + 2, 29, grid)) grid = true;
        if (viewButton(ctx, "List", gx + 31, cy + 2, 29, !grid)) grid = false;

        // Filtres
        int fy = cy + 26;
        int fx = cx;
        ModCategory[] cats = {null, ModCategory.HUD, ModCategory.GAMEPLAY, ModCategory.VISUAL};
        for (ModCategory c : cats) {
            String label = (c == null ? "All" : c.label + " " + ModRegistry.count(c));
            int w = Ui.tw(label) + 14;
            boolean active = filter == c;
            boolean hover = hov(fx, fy, w, 14);
            if (active) {
                Ui.rrect(ctx, fx, fy, w, 14, 7, Ui.alpha(Ui.ACCENT, 0x30));
                Ui.rborder(ctx, fx, fy, w, 14, 7, Ui.ACCENT);
            }
            Ui.text(ctx, label, fx + 7, fy + 3, active || hover ? 0xFFFFFFFF : Ui.DIM);
            if (pressed && hover) {
                filter = c;
                scrollTarget = 0;
                scrollY = 0;
            }
            fx += w + 6;
        }

        // Zone des cartes
        int gy = cy + 46;
        int gh = cy + ch - gy;
        int cols = grid ? (cw >= 340 ? 3 : 2) : 1;
        int gap = 6;
        int cardH = grid ? 34 : 24;
        int cardW = (cw - 8 - gap * (cols - 1)) / cols;
        int rows = (mods.size() + cols - 1) / cols;
        int contentH = rows * (cardH + gap);
        int maxScroll = Math.max(0, contentH - gh);

        if (hov(cx, gy, cw, gh) && scroll != 0) scrollTarget -= (float) scroll * 28f;
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        scrollY += (scrollTarget - scrollY) * Math.min(1f, dt * 16f);
        if (Math.abs(scrollTarget - scrollY) < 0.3f) scrollY = scrollTarget;

        ctx.enableScissor(cx, gy, cx + cw, gy + gh);
        boolean inArea = hov(cx, gy, cw, gh);
        for (int i = 0; i < mods.size(); i++) {
            ElpisModule m = mods.get(i);
            int col = i % cols;
            int row = i / cols;
            int x = cx + col * (cardW + gap);
            int y = gy + row * (cardH + gap) - Math.round(scrollY);
            if (y + cardH < gy || y > gy + gh) {
                animate(m, 0f);
                continue;
            }
            card(ctx, m, x, y, cardW, cardH, inArea);
        }
        ctx.disableScissor();

        if (mods.isEmpty()) {
            Ui.ctext(ctx, "No mod found.", cx + cw / 2, gy + 30, Ui.DIM);
        }

        // Barre de defilement
        if (maxScroll > 0) {
            int trackH = gh;
            int barH = Math.max(18, trackH * gh / contentH);
            int barY = gy + Math.round((trackH - barH) * (scrollY / maxScroll));
            Ui.rrect(ctx, cx + cw - 3, barY, 3, barH, 1, Ui.alpha(Ui.ACCENT, 0xC0));
        }
    }

    private boolean viewButton(DrawContext ctx, String label, int x, int y, int w, boolean active) {
        boolean hover = hov(x, y, w, 12);
        if (active) Ui.rrect(ctx, x, y, w, 12, 3, Ui.ACCENT);
        Ui.ctext(ctx, label, x + w / 2, y + 2, active || hover ? 0xFFFFFFFF : Ui.DIM);
        return pressed && hover;
    }

    private void animate(ElpisModule m, float target) {
        if (m.anim < 0) m.anim = m.enabled ? 1f : 0f;
    }

    private void card(DrawContext ctx, ElpisModule m, int x, int y, int w, int h, boolean inArea) {
        float target = m.enabled ? 1f : 0f;
        if (m.anim < 0) m.anim = target;
        m.anim += (target - m.anim) * Math.min(1f, dt * 16f);

        boolean hover = inArea && hov(x, y, w, h);
        int tx = x + w - 28;
        int ty = y + (h - 11) / 2;
        boolean overToggle = inArea && hov(tx - 3, y, w - (tx - 3 - x), h);

        Ui.rrect(ctx, x, y, w, h, 5, hover ? Ui.CARD_HOVER : Ui.CARD);
        int border = m.enabled ? Ui.alpha(Ui.ACCENT, hover ? 0xFF : 0xB0) : (hover ? Ui.BORDER_HOVER : Ui.BORDER);
        Ui.rborder(ctx, x, y, w, h, 5, border);

        int iconBox = h - 10;
        Ui.rrect(ctx, x + 5, y + 5, iconBox, iconBox, 4, 0xFF150A0F);
        ctx.drawItem(m.stack(), x + 5 + (iconBox - 16) / 2, y + 5 + (iconBox - 16) / 2);

        int textX = x + 5 + iconBox + 6;
        int maxW = tx - textX - 4;
        if (grid) {
            Ui.text(ctx, Ui.fit(m.name, maxW), textX, y + 8, 0xFFFFFFFF);
            String d = (m.working() ? "" : "[soon] ") + m.desc;
            Ui.text(ctx, Ui.fit(d, maxW), textX, y + 19, Ui.DIM);
        } else {
            Ui.text(ctx, Ui.fit(m.name, maxW / 2), textX, y + 8, 0xFFFFFFFF);
            String d = (m.working() ? "" : "[soon] ") + m.desc;
            int dx = textX + Math.min(Ui.tw(m.name), maxW / 2) + 8;
            Ui.text(ctx, Ui.fit(d, tx - dx - 6), dx, y + 8, Ui.DIM);
        }
        Ui.toggle(ctx, tx, ty, m.anim);

        if (hover) {
            tooltip = overToggle ? (m.enabled ? "Click to disable" : "Click to enable") : m.name + " - " + m.desc + "  (click for settings)";
            if (pressed) {
                if (overToggle) {
                    ModRegistry.toggle(m);
                } else {
                    pending = () -> mc.setScreen(new ModSettingsScreen(parent, m));
                }
            }
        }
    }
}

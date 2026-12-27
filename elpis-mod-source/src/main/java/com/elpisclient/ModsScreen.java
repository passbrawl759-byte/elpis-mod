package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.List;

/** Liste des mods (grille, compact ou liste), favoris, filtres par categorie et recherche. */
public class ModsScreen extends FrameScreen {
    private static final String[] LAYOUTS = {"Grid", "Compact", "List"};
    private static final ModCategory[] CATS = {null, ModCategory.HUD, ModCategory.GAMEPLAY, ModCategory.VISUAL};
    private static final TextBox SEARCH = new TextBox("Search...");
    private static ModCategory filter = null;
    private static boolean onlyFavorites;

    private float scrollY;
    private float scrollTarget;
    private float pillX = -1f;
    private float pillW;
    private float layoutX = -1f;
    private float shownAt; // les cartes arrivent une par une a partir de ce moment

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
            if (onlyFavorites && !m.favorite) continue;
            if (filter != null && m.category != filter) continue;
            if (!q.isEmpty() && !m.name.toLowerCase().contains(q) && !m.desc.toLowerCase().contains(q)) continue;
            out.add(m);
        }
        out.sort((a, b) -> Boolean.compare(b.favorite, a.favorite));
        return out;
    }

    private void show() {
        scrollTarget = 0;
        scrollY = 0;
        shownAt = age;
    }

    @Override
    protected void content(DrawContext ctx) {
        // En-tete
        String title = onlyFavorites ? "Favorites" : filter == null ? "All mods" : filter.label + " mods";
        Ui.textShadow(ctx, title, cx, cy + 1, Ui.TEXT);

        int sw = Math.min(118, cw / 3);
        int sx = cx + cw - sw;
        if (pressed) SEARCH.focused = hov(sx, cy, sw, 16);
        String before = SEARCH.text;
        SEARCH.update();
        if (!before.equals(SEARCH.text)) show();
        SEARCH.draw(ctx, sx, cy, sw, 16);

        List<ElpisModule> mods = visible();
        Ui.text(ctx, mods.size() + (mods.size() == 1 ? " mod" : " mods"), cx, cy + 12, Ui.DIM);
        layouts(ctx, sx - 8);
        filters(ctx);

        // Zone des cartes
        int layout = Look.MOD.s("layout").intValue();
        int gy = cy + 46;
        int gh = cy + ch - gy;
        int cols = layout == 2 ? 1 : cw >= 340 ? 3 : cw >= 220 ? 2 : 1;
        int gap = 6;
        int cardH = new int[] {54, 30, 24}[layout];
        int cardW = (cw - 8 - gap * (cols - 1)) / cols;
        int rows = (mods.size() + cols - 1) / cols;
        int contentH = rows * (cardH + gap) - gap;
        int maxScroll = Math.max(0, contentH - gh);

        boolean inArea = hov(cx, gy, cw, gh);
        if (inArea && scroll != 0) scrollTarget -= (float) scroll * 32f;
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        scrollY = to(scrollY, scrollTarget, 16f);

        ctx.enableScissor(cx - 4, gy - 1, cx + cw + 4, gy + gh);
        float fade = Ui.fade;
        for (int i = 0; i < mods.size(); i++) {
            int x = cx + i % cols * (cardW + gap);
            int y = gy + i / cols * (cardH + gap) - Math.round(scrollY);
            if (y + cardH < gy || y > gy + gh) continue;
            float in = appear(shownAt + Math.min(i, 14) * 0.018f, 0.22f);
            Ui.fade = fade * in;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(0, (1 - in) * 8);
            card(ctx, mods.get(i), x, y, cardW, cardH, layout, inArea);
            ctx.getMatrices().popMatrix();
        }
        Ui.fade = fade;
        ctx.disableScissor();

        if (mods.isEmpty()) {
            boolean none = onlyFavorites && SEARCH.text.isBlank();
            Ui.ctext(ctx, none ? "No favorite yet." : "No mod found.", cx + cw / 2, gy + 30, Ui.TEXT);
            Ui.ctext(ctx, none ? "Click the star on a mod to keep it here." : "Try another word or category.", cx + cw / 2, gy + 44, Ui.DIM);
        }
        scrollbar(ctx, gy, gh, contentH, maxScroll, scrollY);
    }

    /** Grille / compact / liste : la pastille glisse vers le choix. */
    private void layouts(DrawContext ctx, int right) {
        Setting s = Look.MOD.s("layout");
        int w = 20;
        int x = right - w * 3 - 4;
        Ui.rrect(ctx, x, cy, w * 3 + 4, 16, 5, Ui.BTN);
        Ui.rborder(ctx, x, cy, w * 3 + 4, 16, 5, Ui.BORDER);
        float target = 2 + s.intValue() * w;
        layoutX = layoutX < 0 ? target : to(layoutX, target, 18f);
        Ui.rrect(ctx, x + Math.round(layoutX), cy + 2, w, 12, 3, Ui.ACCENT);
        for (int i = 0; i < 3; i++) {
            int bx = x + 2 + i * w;
            boolean hover = hov(bx, cy, w, 16);
            Ui.icon(ctx, LAYOUTS[i], bx + 6, cy + 4, i == s.intValue() || hover ? Ui.TEXT : Ui.DIM);
            if (hover) tooltip = LAYOUTS[i];
            if (hover && pressed && i != s.intValue()) {
                s.set(i);
                ElpisConfig.save();
                show();
            }
        }
    }

    private void filters(DrawContext ctx) {
        int fy = cy + 26;
        int full = 26;
        for (ModCategory c : CATS) full += Ui.tw(label(c, true)) + 20;
        boolean counts = full <= cw;
        int[] xs = new int[CATS.length + 1];
        int[] ws = new int[CATS.length + 1];
        int fx = cx;
        int active = onlyFavorites ? CATS.length : 0;
        for (int i = 0; i <= CATS.length; i++) {
            xs[i] = fx;
            ws[i] = i == CATS.length ? 22 : Ui.tw(label(CATS[i], counts)) + 14;
            fx += ws[i] + (counts ? 6 : 2);
            if (!onlyFavorites && i < CATS.length && CATS[i] == filter) active = i;
        }
        pillX = pillX < 0 ? xs[active] : to(pillX, xs[active], 16f);
        pillW = pillW == 0 ? ws[active] : to(pillW, ws[active], 16f);
        Ui.rrect(ctx, Math.round(pillX), fy, Math.round(pillW), 14, 7, Ui.alpha(Ui.ACCENT, 0x40));
        Ui.rborder(ctx, Math.round(pillX), fy, Math.round(pillW), 14, 7, Ui.ACCENT);
        for (int i = 0; i <= CATS.length; i++) {
            boolean hover = hov(xs[i], fy, ws[i], 14);
            int col = i == active || hover ? Ui.TEXT : Ui.DIM;
            if (i == CATS.length) {
                Ui.icon(ctx, "star", xs[i] + 7, fy + 3, col);
                if (hover) tooltip = "Favorites";
            } else {
                Ui.text(ctx, label(CATS[i], counts), xs[i] + 7, fy + 3, col);
            }
            if (pressed && hover && i != active) {
                onlyFavorites = i == CATS.length;
                filter = onlyFavorites ? null : CATS[i];
                show();
            }
        }
    }

    private static String label(ModCategory c, boolean count) {
        return c == null ? "All" : count ? c.label + " " + ModRegistry.count(c) : c.label;
    }

    private void card(DrawContext ctx, ElpisModule m, int x, int y, int w, int h, int layout, boolean inArea) {
        float on = m.enabled ? 1f : 0f;
        m.anim = m.anim < 0 ? on : to(m.anim, on, 14f);

        boolean hover = inArea && hov(x, y, w, h);
        float hot = hover("mod:" + m.id, hover);
        int head = layout == 0 ? 32 : h;
        int tx = x + w - 28;
        boolean overToggle = hover && hov(tx - 4, y, x + w - tx + 4, head);
        // L'etoile : en bas a droite de la grille, a gauche de l'interrupteur sinon
        int starX = layout == 0 ? x + w - 16 : tx - 15;
        int starY = layout == 0 ? y + h - 15 : y + (h - 9) / 2;
        boolean overStar = hover && !overToggle && hov(starX - 3, starY - 3, 15, 15);

        if (hot > 0) Ui.glow(ctx, x, y, w, h, 8, Ui.alpha(Ui.ACCENT, (int) (0x48 * hot)));
        Ui.rrect(ctx, x, y, w, h, 6, Ui.mix(Ui.mix(Ui.CARD, Ui.CARD_HOVER, hot), Ui.alpha(Ui.ACCENT, 0xD0), m.anim * 0.16f));
        Ui.rborder(ctx, x, y, w, h, 6, Ui.mix(Ui.mix(Ui.BORDER, Ui.BORDER_HOVER, hot), Ui.alpha(Ui.ACCENT_LIGHT, 0xD0), m.anim * (0.65f + 0.35f * hot)));

        int box = layout == 2 ? 16 : 20;
        int by = layout == 0 ? y + 7 : y + (h - box) / 2;
        Ui.rrect(ctx, x + 6, by, box, box, 5, Ui.ICON_BOX);
        Ui.item(ctx, m.stack(), x + 6 + (box - 16) / 2, by + (box - 16) / 2);

        int textX = x + 6 + box + 6;
        int textY = by + (box - 8) / 2;
        String desc = (m.working() ? "" : "[soon] ") + m.desc;
        if (layout == 0) {
            Ui.text(ctx, Ui.fit(m.name, tx - textX - 5), textX, textY, Ui.TEXT);
            List<String> lines = Ui.wrap(desc, w - 26);
            Ui.text(ctx, lines.get(0), x + 7, y + 31, Ui.DIM);
            if (lines.size() > 1) Ui.text(ctx, Ui.fit(String.join(" ", lines.subList(1, lines.size())), w - 26), x + 7, y + 41, Ui.DIM);
        } else {
            int end = starX - 5;
            Ui.text(ctx, Ui.fit(m.name, end - textX), textX, textY, Ui.TEXT);
            int dx = textX + Ui.tw(m.name) + 10;
            if (layout == 2 && end - dx > 40) Ui.text(ctx, Ui.fit(desc, end - dx), dx, textY, Ui.DIM);
            if (layout == 1 && hover && !overToggle && !overStar) tooltip = desc;
        }
        if (m.favorite || hot > 0.05f) {
            Ui.icon(ctx, "star", starX, starY, m.favorite ? 0xFFFFC94D : Ui.alpha(overStar ? Ui.TEXT : Ui.DIM, (int) (255 * hot)));
        }
        Ui.toggle(ctx, tx, layout == 0 ? by + 5 : y + (h - 11) / 2, m.anim);

        if (overStar) tooltip = m.favorite ? "Remove from favorites" : "Add to favorites";
        if (!hover || !pressed) return;
        if (overToggle) {
            ModRegistry.toggle(m);
        } else if (overStar) {
            m.favorite = !m.favorite;
            ElpisConfig.save();
        } else {
            pending = () -> mc.setScreen(new ModSettingsScreen(parent, m));
        }
    }
}

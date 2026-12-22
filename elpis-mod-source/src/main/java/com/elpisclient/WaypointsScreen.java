package com.elpisclient;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;

import java.util.ArrayList;
import java.util.List;

/** Liste des waypoints + edition (nom, couleur, coordonnees, dimension, visibilite). */
public class WaypointsScreen extends FrameScreen {
    private static final String[] DIMS = {"minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"};
    private static final String[] DIM_NAMES = {"Overworld", "Nether", "End"};

    private WaypointManager.Waypoint edit;
    private final TextBox nameBox = new TextBox("Waypoint name...");
    private float scrollY;
    private float scrollTarget;
    private boolean dirty;

    public WaypointsScreen(Screen parent) {
        super("Waypoints", parent);
        nameBox.max = 20;
    }

    @Override
    protected String page() {
        return "waypoints";
    }

    @Override
    protected boolean contentBlocksEsc() {
        return nameBox.focused || edit != null;
    }

    @Override
    protected boolean escapeContent() {
        if (nameBox.focused) {
            nameBox.focused = false;
            return true;
        }
        if (edit != null) {
            leaveEdit();
            return true;
        }
        return false;
    }

    private void open(WaypointManager.Waypoint w, boolean focusName) {
        edit = w;
        nameBox.text = w.name == null ? "" : w.name;
        nameBox.focused = focusName;
        scrollY = 0;
        scrollTarget = 0;
    }

    private void leaveEdit() {
        edit = null;
        nameBox.focused = false;
        WaypointManager.write();
        scrollY = 0;
        scrollTarget = 0;
    }

    @Override
    protected void content(DrawContext ctx) {
        if (edit == null) list(ctx);
        else editor(ctx);
        if (dirty) {
            WaypointManager.write();
            dirty = false;
        }
    }

    // ---------- Liste ----------

    private void list(DrawContext ctx) {
        Ui.textShadow(ctx, "Waypoints", cx, cy + 1, 0xFFFFFFFF);
        Ui.text(ctx, WaypointManager.LIST.size() + " saved", cx, cy + 12, Ui.DIM);

        boolean inWorld = mc.player != null && mc.world != null;
        int bw = 84;
        if (button(ctx, "+ Add here", cx + cw - bw, cy, bw, 18, true)) {
            WaypointManager.Waypoint w = inWorld ? WaypointManager.addHere(mc, "") : blank();
            if (w != null) open(w, true);
        }
        if (!inWorld && hov(cx + cw - bw, cy, bw, 18)) tooltip = "Not in a world: creates a waypoint at 0, 64, 0";

        ElpisModule mod = ModRegistry.get("waypoints");
        if (mod != null && !mod.enabled) {
            Ui.rrect(ctx, cx, cy + 26, cw - 8, 16, 4, Ui.alpha(Ui.ACCENT, 0x25));
            Ui.rborder(ctx, cx, cy + 26, cw - 8, 16, 4, Ui.alpha(Ui.ACCENT, 0x90));
            Ui.text(ctx, "The Waypoints mod is off - markers are hidden in game.", cx + 6, cy + 30, 0xFFFFFFFF);
            if (clicked(cx, cy + 26, cw - 8, 16)) {
                ModRegistry.toggle(mod);
            }
            tooltip = hov(cx, cy + 26, cw - 8, 16) ? "Click to turn it on" : tooltip;
        }

        int gy = cy + 46;
        int gh = cy + ch - gy;
        List<WaypointManager.Waypoint> all = new ArrayList<>(WaypointManager.LIST);
        // Ceux d'ici d'abord
        List<WaypointManager.Waypoint> here = inWorld ? WaypointManager.here(mc) : new ArrayList<>();
        all.sort((a, b) -> Boolean.compare(here.contains(b), here.contains(a)));

        int rowH = 30;
        int gap = 4;
        int rw = cw - 8;
        int contentH = all.size() * (rowH + gap);
        int maxScroll = Math.max(0, contentH - gh);
        if (hov(cx, gy, cw, gh) && scroll != 0) scrollTarget -= (float) scroll * 26f;
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        scrollY += (scrollTarget - scrollY) * Math.min(1f, dt * 16f);
        if (Math.abs(scrollTarget - scrollY) < 0.3f) scrollY = scrollTarget;

        if (all.isEmpty()) {
            Ui.ctext(ctx, "No waypoint yet.", cx + cw / 2, gy + 24, 0xFFFFFFFF);
            Ui.ctext(ctx, "Press \"+ Add here\" to save where you stand.", cx + cw / 2, gy + 38, Ui.DIM);
            return;
        }

        boolean inArea = hov(cx, gy, cw, gh);
        ctx.enableScissor(cx, gy, cx + cw, gy + gh);
        int y = gy - Math.round(scrollY);
        WaypointManager.Waypoint toDelete = null;
        WaypointManager.Waypoint toEdit = null;
        for (WaypointManager.Waypoint w : all) {
            if (y + rowH >= gy && y <= gy + gh) {
                boolean isHere = here.contains(w);
                boolean hover = inArea && hov(cx, y, rw, rowH);
                Ui.rrect(ctx, cx, y, rw, rowH, 5, hover ? Ui.CARD_HOVER : Ui.CARD);
                Ui.rborder(ctx, cx, y, rw, rowH, 5, hover ? Ui.BORDER_HOVER : Ui.BORDER);

                int col = WaypointManager.colorOf(w);
                Ui.rrect(ctx, cx + 8, y + 8, 14, 14, 4, w.hidden ? Ui.alpha(col, 0x55) : col);

                int right = cx + rw - 8;
                int tx = right - 86;
                int ex = tx + 26;
                int dx = ex + 34;
                int textX = cx + 30;
                int maxW = tx - textX - 6;
                int nameCol = isHere ? 0xFFFFFFFF : 0xFFA89BA1;
                Ui.text(ctx, Ui.fit(w.name == null ? "?" : w.name, maxW), textX, y + 6, nameCol);
                String sub = w.x + ", " + w.y + ", " + w.z + "  -  " + WaypointManager.dimLabel(w.dim);
                if (isHere) sub += "  -  " + WaypointManager.distText(WaypointManager.distance(mc, w));
                Ui.text(ctx, Ui.fit(sub, maxW), textX, y + 17, Ui.DIM);

                Ui.toggle(ctx, tx, y + 10, w.hidden ? 0f : 1f);
                if (inArea && clicked(tx - 3, y, 28, rowH)) {
                    w.hidden = !w.hidden;
                    dirty = true;
                }
                boolean eh = hov(ex, y + 7, 30, 16);
                Ui.rrect(ctx, ex, y + 7, 30, 16, 4, eh ? Ui.CARD_HOVER : 0xFF140A0E);
                Ui.rborder(ctx, ex, y + 7, 30, 16, 4, eh ? Ui.BORDER_HOVER : Ui.BORDER);
                Ui.ctext(ctx, "Edit", ex + 15, y + 11, 0xFFFFFFFF);
                if (inArea && pressed && eh) toEdit = w;

                boolean dh = hov(dx, y + 7, 22, 16);
                Ui.rrect(ctx, dx, y + 7, 22, 16, 4, dh ? Ui.alpha(Ui.ACCENT, 0x70) : 0xFF140A0E);
                Ui.rborder(ctx, dx, y + 7, 22, 16, 4, dh ? Ui.ACCENT : Ui.BORDER);
                Ui.ctext(ctx, "x", dx + 11, y + 11, 0xFFFFFFFF);
                if (inArea && pressed && dh) toDelete = w;

                if (hover && !isHere) tooltip = "Not in this world or dimension";
            }
            y += rowH + gap;
        }
        ctx.disableScissor();
        if (toDelete != null) WaypointManager.remove(toDelete);
        if (toEdit != null) open(toEdit, false);

        if (maxScroll > 0) {
            int barH = Math.max(18, gh * gh / contentH);
            int barY = gy + Math.round((gh - barH) * (scrollY / maxScroll));
            Ui.rrect(ctx, cx + cw - 3, barY, 3, barH, 1, Ui.alpha(Ui.ACCENT, 0xC0));
        }
    }

    private WaypointManager.Waypoint blank() {
        WaypointManager.Waypoint w = new WaypointManager.Waypoint();
        w.name = "Waypoint " + (WaypointManager.LIST.size() + 1);
        w.x = 0;
        w.y = 64;
        w.z = 0;
        w.dim = DIMS[0];
        WaypointManager.LIST.add(w);
        WaypointManager.write();
        return w;
    }

    // ---------- Edition ----------

    private void editor(DrawContext ctx) {
        WaypointManager.Waypoint w = edit;

        boolean backHover = hov(cx, cy, 24, 20);
        Ui.rrect(ctx, cx, cy, 24, 20, 5, backHover ? Ui.CARD_HOVER : 0xFF140A0E);
        Ui.rborder(ctx, cx, cy, 24, 20, 5, backHover ? Ui.BORDER_HOVER : Ui.BORDER);
        Ui.icon(ctx, "back", cx + 8, cy + 6, 0xFFFFFFFF);
        if (pressed && backHover) {
            leaveEdit();
            return;
        }
        Ui.textShadow(ctx, "Edit waypoint", cx + 32, cy + 2, 0xFFFFFFFF);
        Ui.text(ctx, w.x + ", " + w.y + ", " + w.z, cx + 32, cy + 13, Ui.DIM);

        int rw = cw - 8;
        int rowH = 22;
        int gap = 4;
        int y = cy + 28;

        // Nom
        Ui.rrect(ctx, cx, y, rw, rowH, 5, Ui.CARD);
        Ui.rborder(ctx, cx, y, rw, rowH, 5, Ui.BORDER);
        Ui.text(ctx, "Name", cx + 8, y + 7, 0xFFFFFFFF);
        int nbw = Math.min(150, rw - 70);
        int nbx = cx + rw - 8 - nbw;
        if (pressed) nameBox.focused = hov(nbx, y + 3, nbw, rowH - 6);
        if (nameBox.update()) nameBox.focused = false;
        if (nameBox.focused || !nameBox.text.equals(w.name)) {
            if (!nameBox.text.equals(w.name)) {
                w.name = nameBox.text;
                dirty = true;
            }
        }
        nameBox.draw(ctx, nbx, y + 3, nbw, rowH - 6);
        y += rowH + gap;

        // Couleur
        Ui.rrect(ctx, cx, y, rw, rowH, 5, Ui.CARD);
        Ui.rborder(ctx, cx, y, rw, rowH, 5, Ui.BORDER);
        Ui.text(ctx, "Color", cx + 8, y + 7, 0xFFFFFFFF);
        int sz = 10;
        int g = 2;
        int totalW = Setting.PALETTE.length * (sz + g) - g;
        int sx = cx + rw - 8 - totalW;
        int cur = WaypointManager.colorOf(w);
        for (int i = 0; i < Setting.PALETTE.length; i++) {
            int c = Setting.PALETTE[i];
            int bx = sx + i * (sz + g);
            Ui.rrect(ctx, bx, y + 6, sz, sz, 3, c);
            if (cur == c) Ui.rborder(ctx, bx - 1, y + 5, sz + 2, sz + 2, 3, 0xFFFFFFFF);
            else Ui.rborder(ctx, bx, y + 6, sz, sz, 3, 0x40FFFFFF);
            if (clicked(bx, y + 6, sz, sz)) {
                w.color = c;
                dirty = true;
            }
        }
        y += rowH + gap;

        // Coordonnees
        w.x = stepper(ctx, "X", w.x, y, rw, rowH);
        y += rowH + gap;
        w.y = stepper(ctx, "Y", w.y, y, rw, rowH);
        y += rowH + gap;
        w.z = stepper(ctx, "Z", w.z, y, rw, rowH);
        y += rowH + gap;

        // Dimension
        Ui.rrect(ctx, cx, y, rw, rowH, 5, Ui.CARD);
        Ui.rborder(ctx, cx, y, rw, rowH, 5, Ui.BORDER);
        Ui.text(ctx, "Dimension", cx + 8, y + 7, 0xFFFFFFFF);
        int dw = 52;
        int dxs = cx + rw - 8 - (dw * 3 + 8);
        for (int i = 0; i < 3; i++) {
            int bx = dxs + i * (dw + 4);
            boolean sel = DIMS[i].equals(w.dim);
            boolean hover = hov(bx, y + 3, dw, rowH - 6);
            Ui.rrect(ctx, bx, y + 3, dw, rowH - 6, 4, sel ? Ui.alpha(Ui.ACCENT, 0x55) : (hover ? Ui.CARD_HOVER : 0xFF140A0E));
            Ui.rborder(ctx, bx, y + 3, dw, rowH - 6, 4, sel ? Ui.ACCENT : Ui.BORDER);
            Ui.ctext(ctx, DIM_NAMES[i], bx + dw / 2, y + 7, 0xFFFFFFFF);
            if (pressed && hover) {
                w.dim = DIMS[i];
                dirty = true;
            }
        }
        y += rowH + gap;

        // Visible
        Ui.rrect(ctx, cx, y, rw, rowH, 5, Ui.CARD);
        Ui.rborder(ctx, cx, y, rw, rowH, 5, Ui.BORDER);
        Ui.text(ctx, "Visible in game", cx + 8, y + 7, 0xFFFFFFFF);
        Ui.toggle(ctx, cx + rw - 30, y + 5, w.hidden ? 0f : 1f);
        if (clicked(cx + rw - 34, y, 34, rowH)) {
            w.hidden = !w.hidden;
            dirty = true;
        }
        y += rowH + gap;

        // Boutons
        int bw = (rw - gap) / 2;
        boolean inWorld = mc.player != null && mc.world != null;
        if (inWorld) {
            if (button(ctx, "Use my position", cx, y, bw, 20, true)) {
                w.x = mc.player.getBlockX();
                w.y = mc.player.getBlockY();
                w.z = mc.player.getBlockZ();
                w.dim = WaypointManager.dim(mc);
                w.world = WaypointManager.worldKey(mc);
                dirty = true;
            }
        } else {
            Ui.rrect(ctx, cx, y, bw, 20, 4, 0xFF140A0E);
            Ui.ctext(ctx, "Use my position", cx + bw / 2, y + 6, 0xFF5A4D53);
        }
        if (button(ctx, "Delete", cx + bw + gap, y, bw, 20, false)) {
            WaypointManager.remove(w);
            edit = null;
            nameBox.focused = false;
        }
    }

    private int stepper(DrawContext ctx, String label, int value, int y, int rw, int rowH) {
        Ui.rrect(ctx, cx, y, rw, rowH, 5, Ui.CARD);
        Ui.rborder(ctx, cx, y, rw, rowH, 5, Ui.BORDER);
        Ui.text(ctx, label, cx + 8, y + 7, 0xFFFFFFFF);
        int right = cx + rw - 8;
        int bw = 24;
        int vw = 52;
        int[] steps = {-10, -1, 1, 10};
        String[] names = {"-10", "-1", "+1", "+10"};
        int x = right - (bw * 4 + vw + 4 * 3);
        int result = value;
        for (int i = 0; i < 4; i++) {
            if (i == 2) {
                Ui.ctext(ctx, String.valueOf(value), x + vw / 2, y + 7, Ui.ACCENT_LIGHT);
                x += vw + 3;
            }
            boolean hover = hov(x, y + 3, bw, rowH - 6);
            Ui.rrect(ctx, x, y + 3, bw, rowH - 6, 4, hover ? Ui.CARD_HOVER : 0xFF140A0E);
            Ui.rborder(ctx, x, y + 3, bw, rowH - 6, 4, hover ? Ui.BORDER_HOVER : Ui.BORDER);
            Ui.ctext(ctx, names[i], x + bw / 2, y + 7, 0xFFFFFFFF);
            if (pressed && hover) {
                result += steps[i];
                dirty = true;
            }
            x += bw + 3;
        }
        return result;
    }
}

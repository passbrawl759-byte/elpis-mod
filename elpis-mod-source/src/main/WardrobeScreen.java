package com.elpisclient;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Garde-robe : capes, cosmetiques et emotes, avec le personnage en 3D qui essaie tout avant l'achat. */
public class WardrobeScreen extends ElpisScreen {
    private static final String[][] TABS = {{"cape", "Capes"}, {"hat", "Hats"}, {"headband", "Headbands"}, {"mask", "Masks"},
            {"backpack", "Backpacks"}, {"wings", "Wings"}, {"gloves", "Gloves"}, {"boots", "Boots"}, {"emotes", "Emotes"}};
    private static final String[] EMOTE_CATS = {"all", "dance", "gesture", "fun", "sport", "chill"};
    private static final int CELL_W = 54, CELL_H = 62, GAP = 4;
    private static String lastTab = "cape";

    /** Une case de la grille. Un seul des trois derniers champs est rempli ; aucun pour "None". */
    private record Item(String id, String name, String rarity, int price, CapeManager.Entry cape, Cosmetic cosmetic, Emote emote) {
        boolean none() {
            return cape == null && cosmetic == null && emote == null;
        }

        boolean owned() {
            return cosmetic != null ? Shop.owns(cosmetic) : emote == null || Shop.owns(emote);
        }
    }

    private final Screen parent;
    private final TextBox search = new TextBox("Search...");
    private final Wheel wheel = new Wheel();
    private String tab;
    private String emoteCat = "all";
    private boolean ownedOnly;
    private Item tried;       // article essaye sur le personnage
    private boolean confirm;  // deuxieme clic attendu avant un achat
    private float scrollY, scrollTo, yaw = 0.35f, tabY = -1, tabAge;
    private boolean turning;
    private int turnFrom;
    private Emote dragged;
    private int draggedFrom = -1, pressX, pressY;
    private boolean moved;
    private float credits = -1;

    private int px, py, pw, ph, sideW, rightW, gx, gw;

    public WardrobeScreen(Screen parent, String tab) {
        super("Wardrobe");
        this.parent = parent;
        this.tab = tab == null ? lastTab : tab;
        lastTab = this.tab;
        yaw = facing(this.tab);
        Doll.refresh();
        Shop.refresh();
    }

    static int rarity(String rarity) {
        return switch (rarity == null ? "" : rarity) {
            case "rare" -> 0xFF5AA9FF;
            case "epic" -> 0xFFC07BFF;
            case "legendary" -> 0xFFFFB638;
            default -> 0xFFC9BEC4;
        };
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        mc.setScreen(parent);
    }

    @Override
    public void removed() {
        CosmeticManager.preview = List.of();
        Emotes.preview(null);
        Thumbs.clear();
    }

    @Override
    protected boolean blockEsc() {
        return search.focused || dragged != null;
    }

    private boolean emotes() {
        return tab.equals("emotes");
    }

    private void open(String next) {
        if (next.equals(tab)) return;
        tab = lastTab = next;
        scrollY = scrollTo = 0;
        tabAge = age;
        tried = null;
        confirm = false;
        yaw = facing(next);
        Emotes.preview(null);
    }

    /** Capes, sacs et ailes se regardent de dos. */
    private static float facing(String tab) {
        return tab.equals("backpack") || tab.equals("wings") || tab.equals("cape") ? 2.6f : 0.35f;
    }

    /** Texte centre, retreci si besoin avant d'etre coupe. */
    private static void label(DrawContext ctx, String s, int cx, int y, int maxW, int color) {
        float k = Math.max(0.7f, Math.min(1f, maxW / (float) Ui.tw(s)));
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(cx, y + 4);
        ctx.getMatrices().scale(k);
        Ui.ctext(ctx, Ui.fit(s, Math.round(maxW / k)), 0, -4, color);
        ctx.getMatrices().popMatrix();
    }

    // ---------- Contenu ----------

    private List<Item> items() {
        String word = search.text.trim().toLowerCase(Locale.ROOT);
        List<Item> out = new ArrayList<>();
        if (emotes()) {
            for (Emote e : Emotes.ALL.values()) {
                if (emoteCat.equals("all") || emoteCat.equals(e.cat)) out.add(new Item(e.id, e.name, e.rarity, e.price, null, null, e));
            }
        } else {
            if (word.isEmpty()) out.add(new Item("none", "None", null, 0, null, null, null));
            if (tab.equals("cape")) for (CapeManager.Entry c : CapeManager.entries()) out.add(new Item(c.id(), c.label(), null, 0, c, null, null));
            else for (Cosmetic c : CosmeticManager.all()) if (c.cat.equals(tab)) out.add(new Item(c.id, c.name, c.rarity, c.price, null, c, null));
        }
        out.removeIf(i -> !i.name.toLowerCase(Locale.ROOT).contains(word) || ownedOnly && !i.owned());
        return out;
    }

    /** L'emplacement de l'onglet : chapeaux et bandeaux partagent la tete. */
    private static String slot(String tab) {
        return switch (tab) {
            case "hat", "headband" -> "head";
            case "mask" -> "face";
            case "backpack", "wings" -> "back";
            case "gloves" -> "hands";
            default -> "feet";
        };
    }

    private Cosmetic wornIn(String slot) {
        return Shop.worn.stream().map(CosmeticManager::get).filter(c -> c != null && c.slot.equals(slot)).findFirst().orElse(null);
    }

    private boolean worn(Item i) {
        if (i.emote != null) return false;
        if (tab.equals("cape")) return i.id.equals(CapeManager.mine());
        Cosmetic now = wornIn(slot(tab));
        return i.none() ? now == null : now == i.cosmetic;
    }

    private void pick(Item i) {
        confirm = false;
        tried = i;
        if (i.emote != null) {
            Emotes.preview(i.emote);
        } else if (tab.equals("cape")) {
            CapeManager.select(i.id);
        } else if (i.owned() && !Shop.busy && Shop.ready) { // deja achete : un clic le met, un autre l'enleve
            boolean off = i.none() || worn(i);
            if (off) tried = null;
            if (!i.none() || !worn(i)) Shop.equip(slot(tab), off ? null : i.id);
        }
    }

    private void buy(Item i) {
        if (!confirm) {
            confirm = true;
            return;
        }
        confirm = false;
        Shop.buy(i.id);
    }

    // ---------- Dessin ----------

    @Override
    protected void frame(DrawContext ctx) {
        float open = appear(0, 0.26f);
        pw = Math.min(680, width - 12);
        ph = Math.min(380, height - 12);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        sideW = pw < 520 ? 78 : 96;
        rightW = emotes() ? Math.min(210, Math.max(140, Math.round(pw * 0.33f))) : Math.min(180, Math.max(120, Math.round(pw * 0.28f)));
        gx = px + sideW + 8;
        gw = pw - sideW - rightW - 16;

        if (Keys.pressed(GLFW.GLFW_KEY_ESCAPE)) {
            search.focused = false;
            dragged = null;
        }
        if (Keys.pressed(ElpisConfig.menuKey) && !blockEsc()) pending = this::close;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0, (1 - open) * 14);
        Ui.fade = open;
        Ui.glow(ctx, px, py, pw, ph, 18, 0x70000000);
        Ui.rrect(ctx, px, py, pw, ph, 9, Ui.PANEL);
        ctx.enableScissor(px, py, px + sideW, py + ph);
        Ui.rrect(ctx, px, py, sideW + 40, ph, 9, Ui.SIDE);
        ctx.disableScissor();
        Ui.fill(ctx, px + sideW, py + 1, px + sideW + 1, py + ph - 1, 0x14FFFFFF);
        Ui.fill(ctx, px + pw - rightW, py + 1, px + pw - rightW + 1, py + ph - 1, 0x14FFFFFF);
        Ui.rborder(ctx, px, py, pw, ph, 9, 0x38FFFFFF);
        tabs(ctx);
        List<Item> items = items();
        header(ctx, items);
        grid(ctx, items, open);
        right(ctx, open);
        if (dragged != null && moved) Doll.draw(ctx, dragged, age, mx, my, 1.5f, -0.45f, 0xE0FFFFFF);
        if (!down && !released) {
            dragged = null;
            draggedFrom = -1;
            turning = false;
        }
        ctx.getMatrices().popMatrix();
    }

    private void tabs(DrawContext ctx) {
        int x = px + 6, w = sideW - 12, h = Math.min(20, (ph - 62) / TABS.length), y = py + 26;
        Ui.ctext(ctx, "WARDROBE", px + sideW / 2, py + 11, Ui.TEXT);
        int at = 0;
        while (!TABS[at][0].equals(tab)) at++;
        tabY = tabY < 0 ? at * h : to(tabY, at * h, 15);
        int ay = y + Math.round(tabY);
        Ui.glow(ctx, x, ay, w, h - 2, 6, Ui.alpha(Ui.ACCENT, 0x40));
        Ui.rrect(ctx, x, ay, w, h - 2, 5, Ui.alpha(Ui.ACCENT, 0x58));
        Ui.rborder(ctx, x, ay, w, h - 2, 5, Ui.alpha(Ui.ACCENT_LIGHT, 0xB0));
        for (String[] t : TABS) {
            boolean active = t[0].equals(tab), hover = hov(x, y, w, h - 2);
            float hot = hover("tab:" + t[0], hover && !active);
            Ui.rrect(ctx, x, y, w, h - 2, 5, Ui.mix(0x00FFFFFF, 0x16FFFFFF, hot));
            Ui.text(ctx, t[1], x + 7 + Math.round(hot * 2), y + (h - 10) / 2, active || hover ? Ui.TEXT : Ui.SOFT);
            boolean on = t[0].equals("cape") ? !CapeManager.mine().equals("none")
                    : !t[0].equals("emotes") && wornIn(slot(t[0])) != null && wornIn(slot(t[0])).cat.equals(t[0]);
            if (on) Ui.rrect(ctx, x + w - 9, y + h / 2 - 3, 4, 4, 99, Ui.ACCENT_LIGHT); // quelque chose est porte ici
            if (pressed && hover) open(t[0]);
            y += h;
        }
        if (button(ctx, "Back", x, py + ph - 26, w, 18, false)) pending = this::close;
    }

    private void header(DrawContext ctx, List<Item> items) {
        int y = py + 8;
        boolean over = hov(gx, y, gw - 58, 16);
        if (pressed) search.focused = over;
        search.update();
        String before = search.text;
        search.draw(ctx, gx, y, gw - 58, 16);
        if (!before.equals(search.text)) scrollTo = 0;
        int x = gx + gw - 54;
        boolean hover = hov(x, y, 54, 16);
        float on = hover("owned", ownedOnly);
        Ui.glass(ctx, x, y, 54, 16, 5, Ui.mix(hover ? Ui.CARD_HOVER : Ui.BTN, Ui.ACCENT, on), Ui.mix(Ui.BORDER, Ui.ACCENT_LIGHT, on));
        Ui.ctext(ctx, "Owned", x + 27, y + 4, Ui.TEXT);
        if (pressed && hover) {
            ownedOnly = !ownedOnly;
            scrollTo = 0;
        }
        if (!emotes()) return;
        int each = gw / EMOTE_CATS.length;
        for (int i = 0; i < EMOTE_CATS.length; i++) {
            String c = EMOTE_CATS[i];
            boolean at = c.equals(emoteCat), h = hov(gx + i * each, y + 20, each - 2, 13);
            Ui.rrect(ctx, gx + i * each, y + 20, each - 2, 13, 4, at ? Ui.alpha(Ui.ACCENT, 0x90) : h ? Ui.CARD_HOVER : 0x30000000);
            label(ctx, c.substring(0, 1).toUpperCase(Locale.ROOT) + c.substring(1), gx + i * each + each / 2 - 1, y + 23, each - 6, at || h ? Ui.TEXT : Ui.DIM);
            if (pressed && h) {
                emoteCat = c;
                scrollTo = 0;
            }
        }
    }

    private void grid(DrawContext ctx, List<Item> items, float open) {
        int top = py + (emotes() ? 46 : 30), h = py + ph - 8 - top, cols = Math.max(1, (gw - 4 + GAP) / (CELL_W + GAP));
        int cw = (gw - 6 - (cols - 1) * GAP) / cols, rows = (items.size() + cols - 1) / cols, content = rows * (CELL_H + GAP) - GAP;
        int max = Math.max(0, content - h);
        if (hov(gx, top, gw, h)) scrollTo -= (float) scroll * 44;
        scrollTo = Math.max(0, Math.min(max, scrollTo));
        scrollY = to(scrollY, scrollTo, 16);
        if (items.isEmpty()) {
            Ui.ctext(ctx, !tab.equals("cape") && !emotes() && CosmeticManager.all().isEmpty() ? "Loading..." : "Nothing here", gx + gw / 2, top + 30, Ui.DIM);
            return;
        }
        ctx.enableScissor(gx - 2, top, gx + gw, top + h);
        float was = Ui.fade;
        for (int i = 0; i < items.size(); i++) {
            int x = gx + i % cols * (cw + GAP), y = top + i / cols * (CELL_H + GAP) - Math.round(scrollY);
            if (y + CELL_H < top || y > top + h) continue;
            // Les cases arrivent l'une apres l'autre en changeant d'onglet
            float in = Look.anim() ? Math.max(0, Math.min(1, (age - tabAge - Math.min(20, i) * 0.012f) / 0.16f)) : 1;
            Ui.fade = was * in;
            cell(ctx, items.get(i), x, y, cw, hov(x, y, cw, CELL_H) && my >= top && my < top + h && dragged == null);
        }
        Ui.fade = was;
        ctx.disableScissor();
        scrollbar(ctx, gx + gw - 4, top, h, content, max, scrollY);
    }

    private void cell(DrawContext ctx, Item i, int x, int y, int w, boolean hover) {
        boolean worn = worn(i), selected = tried != null && tried.id.equals(i.id);
        float hot = hover("cell:" + i.id, hover);
        if (worn) Ui.glow(ctx, x, y, w, CELL_H, 5, Ui.alpha(Ui.ACCENT, 0x50));
        Ui.rrect(ctx, x, y, w, CELL_H, 6, worn ? Ui.alpha(Ui.ACCENT, 0x70) : Ui.mix(0x58000000, Ui.CARD_HOVER, hot));
        Ui.rborder(ctx, x, y, w, CELL_H, 6, worn || selected ? Ui.ACCENT_LIGHT : Ui.mix(0x26FFFFFF, Ui.alpha(Ui.ACCENT_LIGHT, 0xB0), hot));
        int cx = x + w / 2, white = Ui.faded(0xFFFFFFFF);
        if (i.emote != null) {
            Doll.draw(ctx, i.emote, age, cx, y + 23, 1.08f + 0.1f * hot, -0.45f, i.owned() ? 0xFFFFFFFF : 0xFFA0A0A0);
        } else if (i.cosmetic != null) {
            Identifier t = Thumbs.get(i.cosmetic);
            int size = 40 + Math.round(4 * hot);
            if (t != null) ctx.drawTexture(RenderPipelines.GUI_TEXTURED, t, cx - size / 2, y + 22 - size / 2, 0f, 0f, size, size, Thumbs.SIZE, Thumbs.SIZE, Thumbs.SIZE, Thumbs.SIZE, white);
        } else if (i.cape != null) {
            Identifier t = CapeManager.texture(i.id);
            if (t != null) ctx.drawTexture(RenderPipelines.GUI_TEXTURED, t, cx - 11, y + 5, 1f, 1f, 22, 35, 10, 16, 64, 32, white);
        } else {
            Ui.rrect(ctx, cx - 9, y + 21, 18, 2, 1, Ui.DIM);
        }
        label(ctx, i.name, cx, y + 43, w - 6, Ui.TEXT);
        String under = worn ? "Worn" : i.none() || i.cape != null ? "" : i.owned() ? i.price == 0 ? "Free" : "Owned" : i.price == 0 ? "Free" : i.price + " cr";
        Ui.ctext(ctx, under, cx, y + 52, worn ? Ui.TEXT : i.owned() ? Ui.DIM : rarity(i.rarity));
        if (i.rarity != null) Ui.rrect(ctx, x + 4, y + 4, 4, 4, 99, rarity(i.rarity));
        if (hover && Ui.tw(i.name) * 0.7f > w - 6) tooltip = i.name;
        if (!hover || !pressed) return;
        if (i.emote != null) grab(i.emote, -1);
        pick(i);
    }

    private void grab(Emote e, int from) {
        dragged = e;
        draggedFrom = from;
        pressX = mx;
        pressY = my;
        moved = false;
    }

    private void right(DrawContext ctx, float open) {
        int x = px + pw - rightW, cx = x + rightW / 2, bottom = py + ph - 8;
        // Credits, avec un compteur qui defile
        credits = Shop.ready ? credits < 0 ? Shop.credits : to(credits, Shop.credits, 8) : credits;
        String c = credits < 0 ? "..." : Math.round(credits) + " credits";
        int cw = Ui.tw(c) + 16;
        Ui.glass(ctx, cx - cw / 2, py + 8, cw, 16, 8, Ui.alpha(Ui.ACCENT, 0x50), Ui.alpha(Ui.ACCENT_LIGHT, 0x80));
        Ui.ctext(ctx, c, cx, py + 12, Ui.TEXT);
        if (hov(cx - cw / 2, py + 8, cw, 16)) tooltip = "You earn credits by playing";

        float r = emotes() ? Math.min((rightW - 14) / 2f, ph * 0.255f) : 0;
        if (emotes()) { // le personnage et ses informations cote a cote, la roue dessous
            int h = Math.round(bottom - 2 * r - 20) - py - 28, half = rightW * 45 / 100;
            doll(ctx, x + 2, py + 28, half, h, open);
            info(ctx, x + half + 4, py + 28 + Math.max(0, h / 2 - 22), rightW - half - 10);
        } else {
            doll(ctx, x + 4, py + 28, rightW - 8, bottom - 54 - py - 28, open);
            info(ctx, x + 8, bottom - 50, rightW - 16);
        }
        if (emotes()) wheel(ctx, cx, Math.round(bottom - 10 - r), r, open);
    }

    private void info(DrawContext ctx, int x, int y, int w) {
        int cx = x + w / 2;
        if (tried == null || tried.none()) {
            List<String> lines = Ui.wrap(!Shop.message.isEmpty() ? Shop.message : emotes() ? "Drag an emote onto the wheel" : "Click an item to try it on", w);
            for (int i = 0; i < Math.min(4, lines.size()); i++) Ui.ctext(ctx, lines.get(i), cx, y + 2 + i * 10, Ui.DIM);
            return;
        }
        label(ctx, tried.name, cx, y, w, Ui.TEXT);
        String kind = tried.rarity == null ? "Cape" : tried.rarity.substring(0, 1).toUpperCase(Locale.ROOT) + tried.rarity.substring(1);
        String note = Shop.message.isEmpty() ? kind : Shop.message;
        label(ctx, note, cx, y + 10, w, Shop.message.isEmpty() ? rarity(tried.rarity) : Ui.ACCENT_LIGHT);
        if (!Shop.message.isEmpty() && hov(x, y + 9, w, 10)) tooltip = Shop.message;
        if (tried.owned()) {
            String hint = tried.cape != null ? hidden() : tried.emote != null ? "Drag to the wheel" : worn(tried) ? "Click again to take it off" : "";
            label(ctx, hint, cx, y + 26, w, Ui.DIM);
        } else if (Shop.ready && !Shop.busy) {
            int missing = tried.price - Shop.credits;
            if (tried.emote != null && !Shop.sellsEmotes) Ui.ctext(ctx, "Coming soon", cx, y + 26, Ui.DIM);
            else if (missing > 0) label(ctx, missing + " credits missing", cx, y + 26, w, Ui.DIM);
            else if (button(ctx, confirm ? "Confirm " + tried.price + " cr" : "Buy  " + tried.price + " cr", x, y + 21, w, 18, true)) buy(tried);
        } else {
            Ui.ctext(ctx, "...", cx, y + 26, Ui.DIM);
        }
    }

    private String hidden() {
        Cosmetic back = wornIn("back");
        return back != null && back.hideCape ? "Hidden by " + back.name : "";
    }

    // ---------- Personnage ----------

    private void doll(DrawContext ctx, int x, int y, int w, int h, float open) {
        boolean over = hov(x, y, w, h);
        if (pressed && over) {
            turning = true;
            turnFrom = mx;
        }
        if (turning && down) {
            yaw += (mx - turnFrom) * 0.02f;
            turnFrom = mx;
        }
        Ui.glow(ctx, x + w / 2 - 10, y + h - 14, 20, 4, Math.min(w, h) / 3, Ui.alpha(Ui.ACCENT, 0x50));

        List<Cosmetic> list = new ArrayList<>();
        Cosmetic on = tried == null ? null : tried.cosmetic;
        for (String id : Shop.worn) {
            Cosmetic c = CosmeticManager.get(id);
            if (c != null && (on == null || !c.slot.equals(on.slot))) list.add(c);
        }
        if (on != null) list.add(on);
        // Dans l'onglet des capes on veut voir la cape
        if (tab.equals("cape")) list.removeIf(c -> c.hideCape);
        CosmeticManager.preview = list;

        SkinTextures skin = Doll.skin();
        AssetInfo.TextureAsset cape = CapeManager.asset(CapeManager.mine(), skin.cape());
        PlayerEntityRenderState s = new PlayerEntityRenderState();
        s.entityType = EntityType.PLAYER;
        s.id = Emotes.PREVIEW;
        s.skinTextures = new SkinTextures(skin.body(), cape, cape, skin.model(), skin.secure());
        s.light = 15728880;
        s.age = age * 20;
        s.bodyYaw = 180;
        s.baseScale = s.ageScale = 1;
        s.width = 0.6f;
        s.height = 1.8f;
        s.pose = EntityPose.STANDING;
        s.hatVisible = s.jacketVisible = s.leftPantsLegVisible = s.rightPantsLegVisible = s.leftSleeveVisible = s.rightSleeveVisible = s.capeVisible = true;
        float size = Math.min(h / (emotes() ? 2.4f : 2.75f), w / 1.6f) * (0.9f + 0.1f * open);
        ctx.addEntity(s, size, new Vector3f(0, 1.02f, 0), new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.12f).rotateY(yaw), null, x, y, x + w, y + h);
        if (over && !turning && dragged == null) tooltip = "Drag to turn";
    }

    // ---------- Roue a modifier ----------

    private void wheel(DrawContext ctx, int cx, int cy, float r, float open) {
        boolean over = Math.hypot(mx - cx, my - cy) <= r;
        if (over && scroll != 0) wheel.turnPage(scroll > 0 ? -1 : 1);
        if (dragged != null && Math.hypot(mx - pressX, my - pressY) > 4) moved = true;
        int at = wheel.at(cx, cy, r, mx, my, false), index = wheel.page * Emotes.SLOTS + at;
        wheel.draw(this, ctx, cx, cy, r, open, at, moved && draggedFrom >= 0 ? draggedFrom - wheel.page * Emotes.SLOTS : -1);
        Ui.ctext(ctx, wheel.page + 1 + "/" + Emotes.PAGES, cx, cy - 4, Ui.TEXT);
        wheel.dots(ctx, cx, Math.round(cy + r) + 5);
        if (over && at < 0) {
            tooltip = "Next page";
            if (pressed) wheel.turnPage(1);
        }
        Emote here = at < 0 ? null : Emotes.slot(index);
        if (here != null && dragged == null) tooltip = here.name + " (right click: remove)";
        if (here != null && rpressed) Emotes.slot(index, null);
        if (here != null && pressed) grab(here, index);
        else if (at >= 0 && pressed && tried != null && tried.emote != null) place(index, tried.emote); // sans glisser : une emote choisie, puis une place vide
        if (released && dragged != null) {
            if (moved && at >= 0) {
                if (draggedFrom >= 0) Emotes.swap(draggedFrom, index);
                else place(index, dragged);
            } else if (moved && draggedFrom >= 0 && !over) {
                Emotes.slot(draggedFrom, null);
            } else if (!moved && draggedFrom >= 0) {
                Emote e = dragged;
                tried = new Item(e.id, e.name, e.rarity, e.price, null, null, e);
                Emotes.preview(e);
            }
            dragged = null;
            draggedFrom = -1;
        }
    }

    private void place(int index, Emote e) {
        if (Shop.owns(e)) Emotes.slot(index, e);
        else Shop.message = "Buy this emote first";
    }
}

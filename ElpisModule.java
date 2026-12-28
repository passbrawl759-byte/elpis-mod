package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

public class ElpisModule {
    /** Dessine le mod a l'origine (0,0) et renvoie {largeur, hauteur}. */
    public interface HudDrawer {
        int[] draw(DrawContext ctx, MinecraftClient mc, ElpisModule m);
    }

    private static final Setting DUMMY = Setting.bool("none", "none", false);

    public final String id;
    public final String name;
    public final String desc;
    public final ModCategory category;
    public final Item icon;

    public boolean enabled;
    public boolean defaultOn;
    public boolean favorite;

    public Function<MinecraftClient, String> textFn;
    public Consumer<MinecraftClient> tickFn;
    public Consumer<MinecraftClient> disableFn;
    public HudDrawer drawFn;
    /** Icone qui change selon la situation (objet en main, bloc vise...). */
    public Function<MinecraftClient, ItemStack> iconFn;
    /** Note de 0 (mauvais) a 1 (bon) : colore la valeur. */
    public Function<MinecraftClient, Double> rateFn;
    /** Apercu dans les reglages, pour un mod sans widget. */
    public HudDrawer previewFn;

    public final List<Setting> settings = new ArrayList<>();

    // Position du widget HUD (fraction de l'ecran) et derniere taille mesuree
    public float hx = 0.01f;
    public float hy = 0.01f;
    public float defHx = 0.01f;
    public float defHy = 0.01f;
    /** hx designe le milieu du widget, qui reste centre quand sa largeur change. */
    public boolean centered;
    /** Pixels ajoutes sous hy : garde le meme ecart avec le widget du dessus sur tous les ecrans. */
    public int drop;
    public int lastW = 40;
    public int lastH = 12;

    /** Animation de l'interrupteur (0 = eteint, 1 = allume). */
    public float anim = -1f;

    private ItemStack stack;

    public ElpisModule(String id, String name, String desc, ModCategory category, Item icon) {
        this.id = id;
        this.name = name;
        this.desc = desc;
        this.category = category;
        this.icon = icon;
    }

    public ElpisModule text(Function<MinecraftClient, String> f) {
        this.textFn = f;
        return this;
    }

    public ElpisModule tick(Consumer<MinecraftClient> f) {
        this.tickFn = f;
        return this;
    }

    public ElpisModule draw(HudDrawer f) {
        this.drawFn = f;
        return this;
    }

    public ElpisModule onDisable(Consumer<MinecraftClient> f) {
        this.disableFn = f;
        return this;
    }

    public ElpisModule on() {
        this.defaultOn = true;
        return this;
    }

    public ElpisModule at(float x, float y) {
        this.hx = x;
        this.hy = y;
        this.defHx = x;
        this.defHy = y;
        return this;
    }

    public ElpisModule center(int drop) {
        this.centered = true;
        this.drop = drop;
        return this;
    }

    public ElpisModule set(Setting... list) {
        for (Setting s : list) settings.add(s);
        return this;
    }

    /** Reglages propres au mod, affiches avant ceux du style. */
    public ElpisModule top(Setting... list) {
        settings.addAll(0, List.of(list));
        return this;
    }

    public ElpisModule icon(Function<MinecraftClient, ItemStack> f) {
        this.iconFn = f;
        s("icon").value = 1;
        return this;
    }

    public ElpisModule rated(Function<MinecraftClient, Double> f) {
        this.rateFn = f;
        return top(Setting.bool("auto_color", "Color by value", true));
    }

    public ElpisModule preview(HudDrawer f) {
        this.previewFn = f;
        return this;
    }

    /** Reglages communs aux mods HUD qui affichent du texte. */
    public ElpisModule textStyle() {
        settings.add(Setting.color("text_color", "Text color", 0xFFFFFFFF));
        settings.add(Setting.color("label_color", "Label color", 0xFFFFFFFF));
        settings.add(Setting.choice("label", "Label", 0, "Normal", "Hidden", "[Brackets]"));
        settings.add(Setting.choice("font", "Font", 0, "Minecraft", "Elpis"));
        settings.add(Setting.choice("effect", "Text effect", 0, "None", "Rainbow", "Pulse"));
        settings.add(Setting.bool("shadow", "Text shadow", true));
        settings.add(Setting.bool("icon", "Show icon", false));
        settings.add(Setting.bool("bg", "Background", true));
        settings.add(Setting.color("bg_color", "Background color", 0xFF000000));
        settings.add(Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 55, "%"));
        settings.add(Setting.choice("corners", "Corners", 1, "Square", "Soft", "Round"));
        settings.add(Setting.bool("border", "Border", false));
        settings.add(Setting.color("border_color", "Border color", 0xFFE4163A));
        settings.add(Setting.slider("pad", "Inner space", 1, 10, 1, 4, ""));
        settings.add(Setting.slider("scale", "Size", 50, 300, 5, 100, "%"));
        return this;
    }

    /** Reglage de taille seul (mods HUD qui se dessinent eux-memes). */
    public ElpisModule boxScale() {
        settings.add(Setting.slider("scale", "Size", 50, 300, 5, 100, "%"));
        return this;
    }

    public Setting s(String settingId) {
        for (Setting s : settings) {
            if (s.id.equals(settingId)) return s;
        }
        return DUMMY;
    }

    public boolean has(String settingId) {
        for (Setting s : settings) {
            if (s.id.equals(settingId)) return true;
        }
        return false;
    }

    public float scale() {
        return has("scale") ? s("scale").floatValue() / 100f : 1f;
    }

    /** Le mod est reellement code (sinon il est marque "soon"). */
    public boolean working() {
        return textFn != null || drawFn != null || tickFn != null;
    }

    /** Le mod affiche un widget deplacable a l'ecran. */
    public boolean isHud() {
        return category == ModCategory.HUD && (textFn != null || drawFn != null);
    }

    public ItemStack stack() {
        if (stack == null) stack = new ItemStack(icon);
        return stack;
    }

    public void resetSettings() {
        for (Setting s : settings) s.reset();
    }

    public void resetPosition() {
        hx = defHx;
        hy = defHy;
        if (has("scale")) s("scale").reset();
    }
}

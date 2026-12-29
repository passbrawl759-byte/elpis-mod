package com.elpisclient;

import com.elpisclient.mixin.OverlayAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.scoreboard.number.StyledNumberFormat;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

import java.io.InputStream;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mods visuels : tableau de score, coeurs, ciel, objets au sol, armures, coups recus. */
public final class Visuals {
    private static float flash; // 1 au moment du coup, puis 0
    private static long flashTime;
    private static int lastHurt;
    private static String hitKey = "";
    private static int heartColor;
    private static final Map<String, Identifier> HEARTS = new HashMap<>();
    private static final Map<Integer, Long> SEEN = new HashMap<>(); // objet au sol -> tick * 2 + visible

    private Visuals() {}

    private static ElpisModule mod(String id) {
        return ModRegistry.get(id);
    }

    private static ElpisModule on(String id, Setting... settings) {
        return mod(id).set(settings).tick(mc -> { });
    }

    static void register() {
        // ---------- Coups recus ----------
        on("damage_tint", Setting.color("color", "Flash color", 0xFFE4163A),
                Setting.slider("strength", "Strength", 10, 100, 5, 60, "%"),
                Setting.slider("size", "Edge size", 10, 50, 5, 25, "%"),
                Setting.slider("time", "Duration", 0.2, 2, 0.1, 0.6, "s"),
                Setting.bool("low", "Pulse on low health", true),
                Setting.slider("low_at", "Low health under", 1, 10, 1, 3, " hearts"));
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, Identifier.of("elpis", "damage_tint"), (c, t) -> damage(c));

        on("hit_color", Setting.color("color", "Hit color", 0xFFFF8A2A), Setting.slider("strength", "Strength", 0, 100, 5, 60, "%"),
                Setting.bool("rainbow", "Rainbow", false)).tick(Visuals::hitColor).onDisable(mc -> paintHit(mc, 0xFF0000, 0xB2));

        // ---------- Coeurs ----------
        on("health_color", Setting.color("color", "Heart color", 0xFFFF4FA3), Setting.bool("by_health", "Color by health left", false),
                Setting.bool("special", "Also poison, wither and frozen", false)).preview((c, mc, m) -> {
                    for (int i = 0; i < 5; i++) heart(c, Identifier.ofVanilla(i == 4 ? "hud/heart/half" : "hud/heart/full"), i * 18, 6, 18, 18);
                    return new int[] {90, 24};
                });

        // ---------- Ciel ----------
        on("sky_color", Setting.color("color", "Sky color", 0xFF6A4DFF), Setting.slider("strength", "Strength", 10, 100, 5, 70, "%"),
                Setting.bool("night", "Keep the night dark", true), Setting.bool("horizon", "Tint the horizon too", true));

        // ---------- Objets et armures ----------
        on("item_physics", Setting.slider("tilt", "Tilt", 0, 30, 5, 0, "deg"), Setting.slider("size", "Item size", 50, 200, 10, 100, "%"));
        on("item_glow", Setting.choice("which", "Which items", 0, "Enchanted", "Rare or better", "All"),
                Setting.choice("mode", "Color", 0, "By rarity", "Custom"), Setting.color("color", "Custom color", 0xFFFFD84D),
                Setting.slider("range", "Range", 4, 48, 4, 24, "m"));
        on("armor_hide", Setting.choice("who", "On", 0, "Everyone", "Only me", "Only others"), Setting.bool("head", "Hide helmet", true),
                Setting.bool("chest", "Hide chestplate", true), Setting.bool("legs", "Hide leggings", true), Setting.bool("feet", "Hide boots", true));
        on("old_animations", Setting.bool("block", "Sword blocking pose (right click)", true), Setting.bool("cooldown", "No hand dip after a hit", true));

        // ---------- Tableau de score ----------
        on("scoreboard_style", Setting.bool("numbers", "Show red numbers", false), Setting.bool("title", "Show title", true),
                Setting.color("bg_color", "Background color", 0xFF000000), Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 45, "%"),
                Setting.color("title_color", "Title bar color", 0xFFE4163A), Setting.slider("title_alpha", "Title bar opacity", 0, 100, 5, 60, "%"),
                Setting.choice("corners", "Corners", 1, "Square", "Soft", "Round"), Setting.bool("border", "Border", true),
                Setting.bool("shadow", "Text shadow", true));

        // ---------- Particules de coup ----------
        ModRegistry.vis("hit_particles", "Hit Particles", "Adds particles when you hit something.", Items.BLAZE_POWDER);
        on("hit_particles", Setting.choice("type", "Particles", 0, "Crit", "Enchanted", "Hearts", "Flames", "Totem"),
                Setting.slider("time", "Amount", 1, 10, 1, 3, ""), Setting.bool("players", "Only on players", false));
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            ElpisModule m = mod("hit_particles");
            if (m.enabled && world.isClient() && player == mc.player && entity instanceof LivingEntity
                    && (!m.s("players").bool() || entity.isPlayer())) {
                SimpleParticleType[] types = {ParticleTypes.CRIT, ParticleTypes.ENCHANTED_HIT, ParticleTypes.HEART, ParticleTypes.FLAME, ParticleTypes.TOTEM_OF_UNDYING};
                mc.particleManager.addEmitter(entity, types[m.s("type").intValue()], m.s("time").intValue());
            }
            return ActionResult.PASS;
        });
    }

    // ---------- Coups recus ----------

    private static void damage(DrawContext c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ElpisModule m = mod("damage_tint");
        if (!m.enabled || mc.player == null) return;
        long now = System.nanoTime();
        flash = Math.max(0, flash - (now - flashTime) / 1e9f / m.s("time").floatValue());
        flashTime = now;
        if (mc.player.hurtTime > lastHurt) flash = 1;
        lastHurt = mc.player.hurtTime;
        float a = flash;
        if (m.s("low").bool() && mc.player.getHealth() <= m.s("low_at").value * 2 && mc.player.isAlive()) {
            a = Math.max(a, 0.35f + 0.2f * (float) Math.sin(System.currentTimeMillis() % 100000 / 200.0));
        }
        if (a <= 0.01f) return;
        int color = Ui.alpha(m.s("color").color(), (int) (a * m.s("strength").value * 2.55));
        int clear = Ui.alpha(color, 0);
        int w = c.getScaledWindowWidth(), h = c.getScaledWindowHeight();
        int e = (int) (h * m.s("size").value / 100);
        c.fillGradient(0, 0, w, e, color, clear);
        c.fillGradient(0, h - e, w, h, clear, color);
        // Les cotes : memes degrades, tournes d'un quart de tour
        c.getMatrices().pushMatrix();
        c.getMatrices().rotate((float) Math.PI / 2);
        c.fillGradient(0, -e, h, 0, clear, color);
        c.fillGradient(0, -w, h, e - w, color, clear);
        c.getMatrices().popMatrix();
    }

    private static void hitColor(MinecraftClient mc) {
        ElpisModule m = mod("hit_color");
        int color = m.s("rainbow").bool() ? java.awt.Color.HSBtoRGB(System.currentTimeMillis() % 3000 / 3000f, 0.9f, 1) : m.s("color").color();
        paintHit(mc, color, 255 - (int) (m.s("strength").value * 2.55));
    }

    /** Couleur du flash : le jeu la lit dans une petite image de 16x16 (alpha 255 = aucun effet). */
    private static void paintHit(MinecraftClient mc, int color, int alpha) {
        String key = color + "," + alpha;
        if (key.equals(hitKey) || mc.gameRenderer == null) return;
        hitKey = key;
        NativeImageBackedTexture t = ((OverlayAccessor) mc.gameRenderer.getOverlayTexture()).elpis$texture();
        for (int i = 0; i < 128; i++) t.getImage().setColorArgb(i % 16, i / 16, Ui.alpha(color, alpha));
        t.upload();
    }

    // ---------- Coeurs ----------

    /** Dessine un coeur recolore. Faux : le jeu dessine le sien. */
    public static boolean heart(DrawContext c, Identifier sprite, int x, int y, int w, int h) {
        ElpisModule m = mod("health_color");
        String path = sprite.getPath();
        boolean plain = path.startsWith("hud/heart/full") || path.startsWith("hud/heart/half") || path.startsWith("hud/heart/hardcore_");
        boolean special = path.contains("/poisoned_") || path.contains("/withered_") || path.contains("/frozen_");
        if (!plain && !(special && m.s("special").bool())) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        int color = m.s("color").color();
        if (m.s("by_health").bool() && mc.player != null) color = HudRenderer.rate(mc.player.getHealth() / mc.player.getMaxHealth());
        if (color != heartColor) {
            heartColor = color;
            HEARTS.values().forEach(id -> {
                if (id != null) mc.getTextureManager().destroyTexture(id);
            });
            HEARTS.clear();
        }
        Identifier id = HEARTS.computeIfAbsent(path, p -> recolor(mc, sprite, heartColor));
        if (id == sprite) return false;
        c.drawTexturedQuad(id, x, y, x + w, y + h, 0f, 1f, 0f, 1f);
        return true;
    }

    /** Garde les ombres et reflets du pack de textures, change seulement la teinte. */
    private static Identifier recolor(MinecraftClient mc, Identifier sprite, int color) {
        try (InputStream in = mc.getResourceManager().open(sprite.withPath(p -> "textures/gui/sprites/" + p + ".png"))) {
            NativeImage img = NativeImage.read(in);
            float[] want = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
            for (int i = 0; i < img.getWidth() * img.getHeight(); i++) {
                int px = i % img.getWidth(), py = i / img.getWidth(), p = img.getColorArgb(px, py);
                float[] hsb = java.awt.Color.RGBtoHSB(p >> 16 & 255, p >> 8 & 255, p & 255, null);
                img.setColorArgb(px, py, p & 0xFF000000 | 0xFFFFFF & java.awt.Color.HSBtoRGB(want[0], hsb[1] * want[1], hsb[2] * want[2]));
            }
            Identifier id = Identifier.of("elpis", "dynamic/" + sprite.getPath());
            mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "elpis heart", img));
            return id;
        } catch (Exception e) {
            return sprite;
        }
    }

    // ---------- Ciel ----------

    public static int sky(int color) {
        ElpisModule m = mod("sky_color");
        if (!m.enabled) return color;
        int want = m.s("color").color();
        if (m.s("night").bool()) {
            float light = Math.max(color >> 16 & 255, Math.max(color >> 8 & 255, color & 255)) / 255f;
            want = Ui.mix(0xFF000000, want, light);
        }
        return color & 0xFF000000 | 0xFFFFFF & Ui.mix(color | 0xFF000000, want, m.s("strength").floatValue() / 100f);
    }

    // ---------- Objets au sol ----------

    /** Couleur du contour d'un objet au sol, 0 = aucun. Jamais a travers les murs. */
    public static int glow(ItemEntity e) {
        ElpisModule m = mod("item_glow");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!m.enabled || mc.player == null) return 0;
        ItemStack st = e.getStack();
        Rarity r = st.getRarity();
        int which = m.s("which").intValue();
        if (which == 0 && !st.hasGlint() || which == 1 && r == Rarity.COMMON) return 0;
        double range = m.s("range").value;
        if (mc.player.squaredDistanceTo(e) > range * range) return 0;
        long tick = mc.world.getTime();
        long seen = SEEN.getOrDefault(e.getId(), -100L);
        if (Math.abs(tick - seen / 2) > 5) {
            if (SEEN.size() > 500) SEEN.clear();
            seen = tick * 2 + (mc.player.canSee(e) ? 1 : 0);
            SEEN.put(e.getId(), seen);
        }
        if (seen % 2 == 0) return 0;
        if (m.s("mode").intValue() == 1) return m.s("color").color();
        return switch (r) {
            case UNCOMMON -> 0xFFFFE14D;
            case RARE -> 0xFF4DE8FF;
            case EPIC -> 0xFFE05CFF;
            default -> 0xFFFFFFFF;
        };
    }

    // ---------- Armures ----------

    public static boolean hideArmor(EquipmentSlot slot, int entityId) {
        ElpisModule m = mod("armor_hide");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!m.enabled || mc.player == null) return false;
        boolean me = entityId == mc.player.getId();
        int who = m.s("who").intValue();
        if (who == 1 && !me || who == 2 && me) return false;
        return switch (slot) {
            case HEAD -> m.s("head").bool();
            case CHEST -> m.s("chest").bool();
            case LEGS -> m.s("legs").bool();
            case FEET -> m.s("feet").bool();
            default -> false;
        };
    }

    // ---------- Epee en parade ----------

    public static void block(MatrixStack matrices, Hand hand, ItemStack item) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ElpisModule m = mod("old_animations");
        if (!m.enabled || !m.s("block").bool() || hand != Hand.MAIN_HAND || mc.currentScreen != null || mc.player.isUsingItem()
                || !mc.options.useKey.isPressed() || !item.isIn(ItemTags.SWORDS)) return;
        int side = mc.player.getMainArm() == net.minecraft.util.Arm.RIGHT ? 1 : -1;
        // Meme pose que le jeu, autour de l'endroit ou il tient l'objet
        matrices.translate(side * 0.56f, -0.52f, -0.72f);
        matrices.translate(side * -0.14142136f, 0.08f, 0.14142136f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-102.25f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 13.365f));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 78.05f));
        matrices.translate(side * -0.56f, 0.52f, 0.72f);
    }

    // ---------- Tableau de score ----------

    /** Vrai si le tableau Elpis a remplace celui du jeu. */
    static boolean scoreboard(DrawContext c) {
        ElpisModule m = mod("scoreboard_style");
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!m.enabled || mc.world == null || mc.player == null) return false;
        Scoreboard board = mc.world.getScoreboard();
        ScoreboardObjective o = null;
        Team team = board.getScoreHolderTeam(mc.player.getNameForScoreboard());
        if (team != null) {
            ScoreboardDisplaySlot slot = ScoreboardDisplaySlot.fromFormatting(team.getColor());
            if (slot != null) o = board.getObjectiveForSlot(slot);
        }
        if (o == null) o = board.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (o == null) return true;
        NumberFormat format = o.getNumberFormatOr(StyledNumberFormat.RED);
        List<ScoreboardEntry> rows = board.getScoreboardEntries(o).stream().filter(e -> !e.hidden())
                .sorted(Comparator.comparingInt(ScoreboardEntry::value).reversed().thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER))
                .limit(15).toList();
        boolean numbers = m.s("numbers").bool();
        boolean title = m.s("title").bool();
        int w = title ? Ui.tr().getWidth(o.getDisplayName()) : 20;
        for (ScoreboardEntry e : rows) {
            int n = numbers ? Ui.tr().getWidth(e.formatted(format)) + 6 : 0;
            w = Math.max(w, Ui.tr().getWidth(name(board, e)) + n);
        }
        w += 10;
        int head = title ? 13 : 0;
        int h = head + rows.size() * 9 + 5;
        int x = c.getScaledWindowWidth() - w - 3;
        int y = c.getScaledWindowHeight() / 2 + rows.size() * 3 - rows.size() * 9 - head;
        int r = new int[] {0, 4, 9}[m.s("corners").intValue()];
        boolean shadow = m.s("shadow").bool();
        Ui.rrect(c, x, y, w, h, r, Ui.alpha(m.s("bg_color").color(), (int) (m.s("bg_alpha").value * 2.55)));
        if (title) {
            int bar = Ui.alpha(m.s("title_color").color(), (int) (m.s("title_alpha").value * 2.55));
            c.enableScissor(x, y, x + w, y + head - 1);
            Ui.rrect(c, x, y, w, head + 12, r, bar);
            c.disableScissor();
            c.drawText(Ui.tr(), o.getDisplayName(), x + (w - Ui.tr().getWidth(o.getDisplayName())) / 2, y + 2, 0xFFFFFFFF, shadow);
        }
        if (m.s("border").bool()) Ui.rborder(c, x, y, w, h, r, 0x30FFFFFF);
        int ry = y + head + 2;
        for (ScoreboardEntry e : rows) {
            c.drawText(Ui.tr(), name(board, e), x + 5, ry, 0xFFFFFFFF, shadow);
            if (numbers) {
                Text n = e.formatted(format);
                c.drawText(Ui.tr(), n, x + w - 5 - Ui.tr().getWidth(n), ry, 0xFFFFFFFF, shadow);
            }
            ry += 9;
        }
        return true;
    }

    private static Text name(Scoreboard board, ScoreboardEntry e) {
        return Team.decorateName(board.getScoreHolderTeam(e.owner()), e.name());
    }
}
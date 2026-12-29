package com.elpisclient;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Widgets detailles : potions, boussole, equipe, joueurs proches, cible, chronometre, packs. */
final class HudWidgets {
    private static final int CARD = 0x0B0B0E;
    private static final int GREY = 0xFFC9C9D1;
    /** Duree la plus longue vue pour chaque effet : sert a la barre de temps. */
    private static final Map<StatusEffect, Integer> LONGEST = new HashMap<>();
    private static LivingEntity target;
    private static long targetSeen;
    private static long swStart;
    private static long swKept;
    private static boolean swRuns;
    private static String warned = "";

    private HudWidgets() {}

    static void register() {
        ModRegistry.get("potion_effects").draw(HudWidgets::potions).boxScale().top(
                Setting.choice("style", "Style", 0, "Cards", "Compact", "Icons only"),
                Setting.bool("names", "Show names", true),
                Setting.choice("level", "Level", 0, "Roman (II)", "Number (2)", "Hidden"),
                Setting.choice("timer", "Timer", 0, "1:30", "90s", "Hidden"),
                Setting.bool("bar", "Time left bar", true),
                Setting.slider("blink", "Blink under", 0, 30, 1, 10, "s"),
                Setting.choice("color", "Name color", 0, "Effect color", "Good / bad", "White"),
                Setting.choice("sort", "Sort by", 0, "Time left", "Name", "Longest first"),
                Setting.choice("layout", "Layout", 0, "Vertical", "Horizontal"),
                Setting.slider("max", "Max effects", 1, 20, 1, 10, ""),
                Setting.bool("beacon", "Show beacon effects", true),
                Setting.bool("vanilla", "Hide Minecraft's own icons", true),
                Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 70, "%"));
        HudElementRegistry.replaceElement(VanillaHudElements.STATUS_EFFECTS, original -> (ctx, counter) -> {
            if (!ModRegistry.isOn("potion_effects") || !ModRegistry.get("potion_effects").s("vanilla").bool()) original.render(ctx, counter);
        });

        ModRegistry.get("compass").draw(HudWidgets::compass).textStyle().top(
                Setting.choice("style", "Style", 0, "Bar", "Text"),
                Setting.slider("width", "Bar width", 80, 300, 10, 170, ""),
                Setting.bool("degrees", "Show degrees", true),
                Setting.bool("waypoints", "Show waypoints", true));

        ModRegistry.get("party_widget").draw((c, mc, m) -> people(c, mc, m, m.s("who").intValue() == 0)).at(0.008f, 0.62f).boxScale()
                .top(Setting.choice("who", "Show", 0, "My team", "Everyone near"));
        ModRegistry.get("player_list").draw((c, mc, m) -> people(c, mc, m, false)).at(0.86f, 0.20f).boxScale();
        for (String id : List.of("party_widget", "player_list")) {
            ModRegistry.get(id).top(Setting.bool("head", "Show heads", true), Setting.bool("health", "Show health", true),
                    Setting.bool("distance", "Show distance", true), Setting.bool("armor", "Show held item", false),
                    Setting.slider("range", "Range", 10, 200, 10, 100, "m"),
                    Setting.slider("max", "Max players", 1, 16, 1, 8, ""),
                    Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 70, "%"));
        }

        ModRegistry.get("target_info").textFn = null;
        ModRegistry.get("target_info").draw(HudWidgets::target).settings.clear();
        ModRegistry.get("target_info").boxScale().center(0).at(0.5f, 0.10f).top(
                Setting.bool("icon", "Show icon", true),
                Setting.bool("bar", "Health bar", true),
                Setting.bool("numbers", "Show health numbers", true),
                Setting.bool("distance", "Show distance", true),
                Setting.bool("players", "Only players", false),
                Setting.slider("keep", "Keep on screen", 0, 5, 0.5, 1, "s"),
                Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 75, "%"));

        ModRegistry.hud("stopwatch", "Stopwatch", "A timer you start and stop with a key.", Items.CLOCK)
                .text(mc -> {
                    long t = swKept + (swRuns ? System.currentTimeMillis() - swStart : 0);
                    if (t == 0 && ModRegistry.get("stopwatch").s("hide").bool()) return "";
                    String s = String.format(Locale.ROOT, "Timer: %02d:%02d", t / 60000, t / 1000 % 60);
                    return ModRegistry.get("stopwatch").s("tenths").bool() ? s + "." + t / 100 % 10 : s;
                }).textStyle().at(0.45f, 0.17f)
                .top(Setting.key("start", "Start / pause", GLFW.GLFW_KEY_KP_ADD), Setting.key("reset", "Reset", GLFW.GLFW_KEY_KP_SUBTRACT),
                        Setting.bool("tenths", "Show tenths", true), Setting.bool("hide", "Hide when at zero", false))
                .tick(mc -> {
                    ElpisModule m = ModRegistry.get("stopwatch");
                    if (ExtraMods.pressed(mc, m.s("start").intValue())) {
                        if (swRuns) swKept += System.currentTimeMillis() - swStart;
                        swStart = System.currentTimeMillis();
                        swRuns = !swRuns;
                    }
                    if (ExtraMods.pressed(mc, m.s("reset").intValue())) {
                        swKept = 0;
                        swRuns = false;
                    }
                });

        ModRegistry.hud("pack_display", "Pack Display", "Shows the resource packs you are using.", Items.PAINTING)
                .text(mc -> {
                    List<String> names = new ArrayList<>();
                    for (ResourcePackProfile p : mc.getResourcePackManager().getEnabledProfiles()) {
                        if (p.getId().startsWith("file/")) names.add(0, p.getDisplayName().getString().replaceAll("§.", ""));
                    }
                    int max = ModRegistry.get("pack_display").s("max").intValue();
                    return names.isEmpty() ? "Pack: Default" : "Pack: " + String.join("\n", names.subList(0, Math.min(max, names.size())));
                }).textStyle().at(0.45f, 0.23f).top(Setting.slider("max", "Max packs", 1, 6, 1, 1, ""));

        ModRegistry.get("durability_alert").tick(mc -> {
            String now = ModRegistry.durability(mc);
            if (!now.equals(warned) && now.length() > warned.length() && ModRegistry.get("durability_alert").s("sound").bool()) {
                mc.player.playSound(SoundEvents.BLOCK_ANVIL_LAND, 0.4f, 1.6f);
            }
            warned = now;
        });
    }

    // ---------- Potions ----------

    private static int[] potions(DrawContext c, MinecraftClient mc, ElpisModule m) {
        List<StatusEffectInstance> list = new ArrayList<>();
        for (StatusEffectInstance e : mc.player.getStatusEffects()) {
            if (e.shouldShowIcon() && (m.s("beacon").bool() || !e.isAmbient())) list.add(e);
        }
        LONGEST.keySet().removeIf(k -> mc.player.getStatusEffects().stream().noneMatch(e -> e.getEffectType().value() == k));
        if (list.isEmpty()) {
            if (!HudRenderer.sampling) return null;
            list = List.of(new StatusEffectInstance(StatusEffects.SPEED, 1800, 1), new StatusEffectInstance(StatusEffects.STRENGTH, 900, 0),
                    new StatusEffectInstance(StatusEffects.POISON, 160, 0));
        }
        Comparator<StatusEffectInstance> byTime = Comparator.comparingInt(e -> e.isInfinite() ? Integer.MAX_VALUE : e.getDuration());
        list = new ArrayList<>(list);
        list.sort(switch (m.s("sort").intValue()) {
            case 1 -> Comparator.comparing(e -> e.getEffectType().value().getName().getString());
            case 2 -> byTime.reversed();
            default -> byTime;
        });
        if (list.size() > m.s("max").intValue()) list = list.subList(0, m.s("max").intValue());

        int style = m.s("style").intValue();
        boolean across = m.s("layout").intValue() == 1;
        float w = style == 2 ? 24 : 0;
        if (style != 2) {
            for (StatusEffectInstance e : list) w = Math.max(w, cardWidth(e, m, style));
        }
        float h = style == 0 ? 25 : style == 1 ? 15 : m.s("timer").intValue() == 2 ? 24 : 33;
        float x = 0;
        float y = 0;
        for (StatusEffectInstance e : list) {
            card(c, e, m, style, x, y, w, h);
            if (across) x += w + 3;
            else y += h + 3;
        }
        return across ? new int[] {Math.round(x - 3), Math.round(h)} : new int[] {Math.round(w), Math.round(y - 3)};
    }

    private static float cardWidth(StatusEffectInstance e, ElpisModule m, int style) {
        String name = title(e, m);
        String time = time(e, m);
        if (style == 1) return 19 + HudDraw.width(name, 7.4f, true) + (time.isEmpty() ? 0 : HudDraw.width(time, 7.4f, true) + 8) + (name.isEmpty() ? 0 : 4);
        return 30 + Math.max(HudDraw.width(name, 7.8f, true), HudDraw.width(time, 7.4f, false));
    }

    private static void card(DrawContext c, StatusEffectInstance e, ElpisModule m, int style, float x, float y, float w, float h) {
        StatusEffect type = e.getEffectType().value();
        int tone = 0xFF000000 | type.getColor();
        int left = e.isInfinite() ? Integer.MAX_VALUE : e.getDuration();
        int longest = LONGEST.merge(type, e.isInfinite() ? 1 : left, Math::max);
        boolean low = left < m.s("blink").intValue() * 20;
        float glow = low ? 0.55f + 0.45f * (float) Math.cos(System.currentTimeMillis() % 1000 / 1000.0 * Math.PI * 2) : 1f;

        int back = (int) (m.s("bg_alpha").value * 2.55);
        if (back > 0) {
            HudDraw.rect(c, x, y, w, h, 7, Ui.alpha(CARD, back));
            HudDraw.ring(c, x, y, w, h, 7, low ? Ui.alpha(0xFFFF5555, (int) (glow * 200)) : 0x1CFFFFFF);
        }
        int icon = style == 1 ? 11 : 18;
        float ix = style == 2 ? x + 3 : x + (style == 1 ? 3 : 4);
        float iy = style == 0 ? y + 3.5f : style == 1 ? y + 2 : y + 3;
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(ix, iy);
        c.drawGuiTexture(RenderPipelines.GUI_TEXTURED, InGameHud.getEffectTexture(e.getEffectType()), 0, 0, icon, icon, Ui.alpha(0xFFFFFF, (int) (255 * glow)));
        c.getMatrices().popMatrix();

        int nameColor = switch (m.s("color").intValue()) {
            case 0 -> Ui.mix(tone, 0xFFFFFFFF, 0.35f);
            case 1 -> type.isBeneficial() ? 0xFF6FE37A : 0xFFFF6B6B;
            default -> 0xFFFFFFFF;
        };
        String name = title(e, m);
        String time = time(e, m);
        int timeColor = low ? 0xFFFF6B6B : GREY;
        if (style == 0) {
            float cy = time.isEmpty() ? y + h / 2 - 1 : y + 8.5f;
            HudDraw.text(c, name, x + 26, cy, 7.8f, true, nameColor);
            HudDraw.text(c, time, x + 26, name.isEmpty() ? y + h / 2 - 1 : y + 17, 7.4f, false, timeColor);
        } else if (style == 1) {
            HudDraw.text(c, name, x + 17, y + h / 2, 7.4f, true, nameColor);
            HudDraw.text(c, time, x + w - 5 - HudDraw.width(time, 7.4f, true), y + h / 2, 7.4f, true, timeColor);
        } else {
            String level = level(e, m);
            HudDraw.text(c, level, x + w - 2 - HudDraw.width(level, 6.4f, true), y + 18, 6.4f, true, 0xFFFFFFFF);
            HudDraw.text(c, time, x + (w - HudDraw.width(time, 6.6f, true)) / 2, y + 27, 6.6f, true, timeColor);
        }
        if (m.s("bar").bool() && !e.isInfinite()) {
            float full = w - 10;
            HudDraw.rect(c, x + 5, y + h - 2.6f, full, 1.4f, 0.7f, 0x30FFFFFF);
            HudDraw.rect(c, x + 5, y + h - 2.6f, Math.max(1, full * left / Math.max(1, longest)), 1.4f, 0.7f, low ? 0xFFFF5555 : tone);
        }
    }

    private static String level(StatusEffectInstance e, ElpisModule m) {
        int n = e.getAmplifier() + 1;
        String[] roman = {"", "", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        if (m.s("level").intValue() == 2 || n <= 1) return "";
        return m.s("level").intValue() == 0 && n < roman.length ? roman[n] : String.valueOf(n);
    }

    private static String title(StatusEffectInstance e, ElpisModule m) {
        String name = m.s("names").bool() ? e.getEffectType().value().getName().getString() : "";
        return (name + " " + level(e, m)).trim();
    }

    private static String time(StatusEffectInstance e, ElpisModule m) {
        int mode = m.s("timer").intValue();
        if (mode == 2) return "";
        if (e.isInfinite()) return "infinite";
        int s = e.getDuration() / 20;
        if (mode == 1) return s + "s";
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
    }

    // ---------- Boussole ----------

    private static int[] compass(DrawContext c, MinecraftClient mc, ElpisModule m) {
        float yaw = MathHelper.wrapDegrees(mc.player.getYaw(mc.getRenderTickCounter().getTickProgress(true)));
        int deg = Math.floorMod(Math.round(yaw + 180), 360); // 0 = nord
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        if (m.s("style").intValue() == 1) {
            return HudRenderer.drawText(c, m, "Facing: " + names[Math.floorMod(Math.round(deg / 45f), 8)] + (m.s("degrees").bool() ? " " + deg + "°" : ""));
        }
        int w = m.s("width").intValue();
        int h = m.s("degrees").bool() ? 27 : 18;
        if (m.s("bg").bool()) {
            HudDraw.rect(c, 0, 0, w, 18, 8, Ui.alpha(m.s("bg_color").color(), (int) (m.s("bg_alpha").value * 2.55)));
            if (m.s("border").bool()) HudDraw.ring(c, 0, 0, w, 18, 8, m.s("border_color").color());
        }
        float per = w / 150f; // la barre montre 150 degres
        int white = m.s("text_color").color();
        for (int a = 0; a < 360; a += 15) {
            float d = MathHelper.wrapDegrees(a - (yaw + 180)) * per;
            int fade = fade(d, w);
            if (fade <= 0) continue;
            float x = w / 2f + d;
            if (a % 45 == 0) {
                String s = names[a / 45];
                float size = a % 90 == 0 ? 9 : 6.6f;
                HudDraw.text(c, s, x - HudDraw.width(s, size, true) / 2, 9, size, true, Ui.alpha(a == 0 ? Ui.ACCENT : white, fade));
            } else {
                HudDraw.rect(c, x - 0.4f, 7, 0.8f, 4, 0.4f, Ui.alpha(white, fade / 2));
            }
        }
        if (m.s("waypoints").bool()) {
            for (WaypointManager.Waypoint p : WaypointManager.here(mc)) {
                if (p.hidden) continue;
                double to = Math.toDegrees(Math.atan2(p.z + 0.5 - mc.player.getZ(), p.x + 0.5 - mc.player.getX())) - 90;
                float d = MathHelper.wrapDegrees((float) to - yaw) * per;
                int fade = fade(d, w);
                if (fade > 0) HudDraw.rect(c, w / 2f + d - 1.7f, 12.6f, 3.4f, 3.4f, 1.7f, Ui.alpha(WaypointManager.colorOf(p), fade));
            }
        }
        HudDraw.rect(c, w / 2f - 0.6f, 0, 1.2f, 3.5f, 0.6f, Ui.ACCENT);
        if (m.s("degrees").bool()) {
            String s = deg + "°";
            HudDraw.text(c, s, w / 2f - HudDraw.width(s, 7, true) / 2, 23, 7, true, white);
        }
        return new int[] {w, h};
    }

    private static int fade(float d, int w) {
        return (int) (255 * MathHelper.clamp((w / 2f - Math.abs(d) - 5) / 18f, 0, 1));
    }

    // ---------- Joueurs ----------

    private static int[] people(DrawContext c, MinecraftClient mc, ElpisModule m, boolean team) {
        List<AbstractClientPlayerEntity> list = new ArrayList<>();
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || p.isInvisible() || mc.player.distanceTo(p) > m.s("range").intValue()) continue;
            if (!team || p.getScoreboardTeam() != null && p.isTeammate(mc.player)) list.add(p);
        }
        if (list.isEmpty()) {
            if (!HudRenderer.sampling) return null;
            list.add(mc.player);
        }
        list.sort(Comparator.comparingDouble(p -> mc.player.squaredDistanceTo(p)));
        if (list.size() > m.s("max").intValue()) list = list.subList(0, m.s("max").intValue());

        boolean head = m.s("head").bool();
        boolean health = m.s("health").bool();
        int left = head ? 23 : 6;
        float w = 60;
        for (AbstractClientPlayerEntity p : list) w = Math.max(w, left + HudDraw.width(p.getName().getString(), 7.6f, true) + 34 + (m.s("armor").bool() ? 14 : 0));
        int h = health ? 21 : 18;
        int y = 0;
        int back = (int) (m.s("bg_alpha").value * 2.55);
        for (AbstractClientPlayerEntity p : list) {
            if (back > 0) {
                HudDraw.rect(c, 0, y, w, h, 7, Ui.alpha(CARD, back));
                HudDraw.ring(c, 0, y, w, h, 7, 0x1CFFFFFF);
            }
            if (head) PlayerSkinDrawer.draw(c, p.getSkin(), 4, y + (h - 14) / 2, 14);
            HudDraw.text(c, p.getName().getString(), left, y + (health ? 7.5f : 9), 7.6f, true, 0xFFFFFFFF);
            float right = w - 6;
            if (m.s("armor").bool() && !p.getMainHandStack().isEmpty()) {
                small(c, p.getMainHandStack(), right - 10, y + 3, 0.62f);
                right -= 13;
            }
            if (m.s("distance").bool()) {
                String d = (int) mc.player.distanceTo(p) + "m";
                HudDraw.text(c, d, right - HudDraw.width(d, 6.8f, false), y + (health ? 7.5f : 9), 6.8f, false, GREY);
            }
            if (health) bar(c, p, left, y + 14, w - left - 6);
            y += h + 3;
        }
        return new int[] {(int) Math.ceil(w), y - 3};
    }

    private static void small(DrawContext c, ItemStack st, float x, float y, float s) {
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x, y);
        c.getMatrices().scale(s, s);
        c.drawItem(st, 0, 0);
        c.getMatrices().popMatrix();
    }

    /** Barre de vie : verte, orange puis rouge, avec l'absorption en jaune. */
    private static void bar(DrawContext c, LivingEntity e, float x, float y, float w) {
        float max = Math.max(1, e.getMaxHealth() + e.getAbsorptionAmount());
        float life = MathHelper.clamp(e.getHealth() / max, 0, 1);
        HudDraw.rect(c, x, y, w, 3, 1.5f, 0x38FFFFFF);
        if (life > 0) HudDraw.rect(c, x, y, Math.max(3, w * life), 3, 1.5f, HudRenderer.rate(e.getHealth() / Math.max(1, e.getMaxHealth())));
        float gold = e.getAbsorptionAmount() / max;
        if (gold > 0) HudDraw.rect(c, x + w * life, y, w * gold, 3, 1.5f, 0xFFFFC93C);
    }

    // ---------- Cible ----------

    private static int[] target(DrawContext c, MinecraftClient mc, ElpisModule m) {
        long now = System.currentTimeMillis();
        if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity e
                && (e instanceof PlayerEntity || !m.s("players").bool())) {
            target = e;
            targetSeen = now;
        }
        LivingEntity e = target;
        if (e == null || e.isRemoved() || e.getEntityWorld() != mc.world || now - targetSeen > Math.max(50, m.s("keep").value * 1000)) {
            target = null;
            if (!HudRenderer.sampling) return null;
            e = mc.player;
        }
        String name = e.getName().getString();
        String life = m.s("numbers").bool() ? String.format(Locale.ROOT, "%.1f / %.0f", e.getHealth() + e.getAbsorptionAmount(), e.getMaxHealth()) : "";
        String far = m.s("distance").bool() ? String.format(Locale.ROOT, "%.1fm", mc.player.distanceTo(e)) : "";
        boolean icon = m.s("icon").bool();
        float left = icon ? 30 : 8;
        float w = Math.max(110, left + Math.max(HudDraw.width(name, 8.6f, true), HudDraw.width(life + far, 7.2f, false) + 12) + 8);
        boolean second = !life.isEmpty() || !far.isEmpty();
        int h = 14 + (second ? 9 : 0) + (m.s("bar").bool() ? 7 : 0);
        HudDraw.rect(c, 0, 0, w, h, 8, Ui.alpha(CARD, (int) (m.s("bg_alpha").value * 2.55)));
        HudDraw.ring(c, 0, 0, w, h, 8, 0x1CFFFFFF);
        if (icon) {
            SpawnEggItem egg = SpawnEggItem.forEntity(e.getType());
            if (e instanceof AbstractClientPlayerEntity p) PlayerSkinDrawer.draw(c, p.getSkin(), 6, (h - 18) / 2, 18);
            else small(c, egg == null ? new ItemStack(Items.NAME_TAG) : new ItemStack(egg), 6, (h - 18) / 2f, 1.12f);
        }
        HudDraw.text(c, name, left, 8.5f, 8.6f, true, 0xFFFFFFFF);
        HudDraw.text(c, life, left, 18, 7.2f, false, GREY);
        HudDraw.text(c, far, w - 8 - HudDraw.width(far, 7.2f, false), 18, 7.2f, false, GREY);
        if (m.s("bar").bool()) bar(c, e, left, h - 6.5f, w - left - 8);
        return new int[] {(int) Math.ceil(w), h};
    }
}
package com.elpisclient;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticlesMode;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Premier lot de mods : uniquement des evenements Fabric et des options du jeu (aucun mixin). */
public final class ExtraMods {
    private static int combo;
    private static int best;
    private static long ggAt;
    private static long lastHit;
    private static double reach;
    private static long lastGg;
    private static boolean dead;
    private static final Set<Integer> held = new HashSet<>();
    private static final Map<String, Runnable> restore = new HashMap<>();

    private static ElpisModule mod(String id) {
        return ModRegistry.get(id);
    }

    public static void register() {
        // ---------- HUD ----------
        mod("combo_counter").text(mc -> {
                best = Math.max(best, combo);
                boolean top = mod("combo_counter").s("best").bool() && best > 0;
                return combo > 0 || top ? "Combo: " + combo + (top ? "\nBest: " + best : "") : "";
            })
            .tick(mc -> {
                if (mc.player.hurtTime > 0 || System.currentTimeMillis() - lastHit > mod("combo_counter").s("reset").value * 1000) combo = 0;
            }).textStyle().top(Setting.slider("reset", "Reset after", 1, 10, 0.5, 3, "s"), Setting.bool("best", "Show best combo", false)).at(0.45f, 0.62f);
        mod("reach_display").text(mc -> {
                ElpisModule m = mod("reach_display");
                double after = m.s("hide").value;
                if (after > 0 && System.currentTimeMillis() - lastHit > after * 1000) return "";
                return String.format(Locale.ROOT, "Reach: %." + m.s("decimals").intValue() + "f", reach);
            }).textStyle().top(Setting.slider("decimals", "Decimals", 0, 3, 1, 2, ""), Setting.slider("hide", "Hide after (0 = never)", 0, 10, 1, 0, "s")).at(0.45f, 0.67f);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (world.isClient() && player == mc.player) {
                combo++;
                lastHit = System.currentTimeMillis();
                reach = Math.sqrt(entity.getBoundingBox().squaredMagnitude(player.getEyePos()));
            }
            return ActionResult.PASS;
        });

        // ---------- Gameplay ----------
        mod("auto_gg").set(Setting.text("message", "Message", "gg"), Setting.text("words", "When chat says (comma between)", "winner, game over, victory!"),
                Setting.slider("delay", "Wait before sending", 0, 5, 0.5, 0.5, "s"))
            .tick(mc -> {
                if (ggAt == 0 || System.currentTimeMillis() < ggAt) return;
                ggAt = 0;
                say(mc, mod("auto_gg").s("message").text);
            }).onDisable(mc -> ggAt = 0);
        mod("mention_highlight").set(Setting.text("words", "Other words (comma between)", ""), Setting.slider("volume", "Volume", 0, 100, 5, 100, "%"),
                Setting.choice("sound", "Sound", 0, "Pling", "Bell", "Level up"), Setting.bool("message", "Show a message", true)).tick(mc -> { });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String t = message.getString().toLowerCase(Locale.ROOT);
            long now = System.currentTimeMillis();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (ModRegistry.isOn("auto_gg") && mc.player != null && now - lastGg > 60000
                    && says(t, mod("auto_gg").s("words").text)) {
                lastGg = now;
                ggAt = now + (long) (mod("auto_gg").s("delay").value * 1000);
            }
            mention(t);
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null && sender != null && !sender.name().equals(mc.getSession().getUsername())) {
                mention(message.getString().toLowerCase(Locale.ROOT));
            }
        });

        String[][] short4 = {{"gmc", "gamemode creative"}, {"gms", "gamemode survival"}, {"gma", "gamemode adventure"}, {"gmsp", "gamemode spectator"}, {"l", "lobby"}, {"", ""}, {"", ""}, {"", ""}};
        for (int i = 0; i < short4.length; i++) {
            mod("command_aliases").set(Setting.text("from" + i, "Short name " + (i + 1) + "   /", short4[i][0]), Setting.text("to" + i, "     sends   /", short4[i][1]));
        }
        mod("command_aliases").tick(mc -> { });
        ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
            if (!ModRegistry.isOn("command_aliases")) return command;
            ElpisModule m = mod("command_aliases");
            int space = command.indexOf(' ');
            String word = space < 0 ? command : command.substring(0, space);
            for (int i = 0; i < 8; i++) {
                String to = m.s("to" + i).text.replaceFirst("^/", "").trim();
                if (!to.isEmpty() && word.equalsIgnoreCase(m.s("from" + i).text.replaceFirst("^/", "").trim())) return to + command.substring(word.length());
            }
            return command;
        });

        String[] texts = {"gg", "Hello!", "Thanks!", "Good luck!", "", ""};
        for (int i = 0; i < texts.length; i++) {
            mod("chat_macros").set(Setting.text("t" + i, "Message " + (i + 1) + " (or /command)", texts[i]),
                Setting.key("k" + (i + 1), "Key " + (i + 1), i < 4 ? GLFW.GLFW_KEY_KP_1 + i : 0));
        }
        mod("chat_macros").tick(mc -> {
            for (int i = 0; i < texts.length; i++) {
                if (pressed(mc, mod("chat_macros").s("k" + (i + 1)).intValue())) say(mc, mod("chat_macros").s("t" + i).text);
            }
        });
        mod("quick_screenshot").set(Setting.key("key", "Screenshot key", GLFW.GLFW_KEY_F8))
            .tick(mc -> {
                if (pressed(mc, mod("quick_screenshot").s("key").intValue())) {
                    ScreenshotRecorder.saveScreenshot(mc.runDirectory, mc.getFramebuffer(),
                        text -> mc.execute(() -> mc.inGameHud.getChatHud().addMessage(text)));
                }
            });

        mod("death_coords").set(Setting.bool("dimension", "Show the dimension", true), Setting.bool("copy", "Copy to clipboard", false)).tick(mc -> {
            boolean now = mc.player.getHealth() <= 0f;
            if (now && !dead) {
                String at = mc.player.getBlockX() + ", " + mc.player.getBlockY() + ", " + mc.player.getBlockZ();
                ElpisModule m = mod("death_coords");
                if (m.s("copy").bool()) mc.keyboard.setClipboard(at);
                mc.inGameHud.getChatHud().addMessage(Text.literal("You died at " + at
                    + (m.s("dimension").bool() ? " (" + WaypointManager.dimLabel(WaypointManager.dim(mc)) + ")" : "")));
            }
            dead = now;
        });
        // ---------- Options du jeu : l'ancienne valeur revient quand on coupe le mod ----------
        option("raw_input", mc -> mc.options.getRawMouseInput(), m -> true);
        mod("hurt_cam").set(Setting.slider("strength", "Shake strength", 0, 100, 5, 0, "%"));
        option("hurt_cam", mc -> mc.options.getDamageTiltStrength(), m -> m.s("strength").value / 100.0);
        mod("screen_shake").set(Setting.slider("strength", "Shake strength", 0, 100, 5, 0, "%"));
        option("screen_shake", mc -> mc.options.getDistortionEffectScale(), m -> m.s("strength").value / 100.0);
        mod("menu_blur").set(Setting.slider("amount", "Blur amount", 0, 10, 1, 5, ""));
        option("menu_blur", mc -> mc.options.getMenuBackgroundBlurriness(), m -> m.s("amount").intValue());
        mod("clouds").set(Setting.choice("mode", "Clouds", 0, "Off", "Fast", "Fancy"), Setting.bool("tint", "Custom color", false),
                Setting.color("color", "Cloud color", 0xFFFF9EC4), Setting.slider("height", "Height", -100, 100, 5, 0, ""));
        option("clouds", mc -> mc.options.getCloudRenderMode(), m -> CloudRenderMode.values()[m.s("mode").intValue()]);
        mod("particles").set(Setting.choice("amount", "Amount", 2, "All", "Decreased", "Minimal"));
        option("particles", mc -> mc.options.getParticles(), m -> ParticlesMode.values()[m.s("amount").intValue()]);
        option("hide_vignette", mc -> mc.options.getVignette(), m -> false);

        // ---------- Visuel ----------
        mod("low_fire").set(Setting.slider("lower", "Lower by", 5, 60, 5, 25, "%")).tick(mc -> { });
        mod("totem_animation").set(Setting.slider("size", "Totem size (0 = hidden)", 0, 100, 5, 0, "%")).tick(mc -> { });
        mod("swing_speed").set(Setting.slider("speed", "Swing speed", 50, 200, 10, 100, "%")).tick(mc -> { });
        mod("time_changer").set(Setting.choice("time", "Time", 1, "Sunrise", "Noon", "Sunset", "Midnight", "My hour", "Fast cycle"),
                Setting.slider("hour", "My hour", 0, 23.5, 0.5, 9, "h"), Setting.slider("cycle", "Fast cycle: one day in", 10, 300, 10, 60, "s"))
            .tick(mc -> {
                long[] times = {0L, 6000L, 12500L, 18000L};
                ElpisModule m = mod("time_changer");
                int mode = m.s("time").intValue();
                long day = mode < 4 ? times[mode] : mode == 4 ? Math.floorMod((long) (m.s("hour").value * 1000) - 6000, 24000L)
                    : (long) (System.currentTimeMillis() / 1000.0 / m.s("cycle").value * 24000) % 24000;
                mc.world.setTime(mc.world.getTime(), day, false);
            });
        mod("weather_changer").set(Setting.choice("weather", "Weather", 0, "Clear", "Rain", "Thunder"))
            .tick(mc -> {
                int w = mod("weather_changer").s("weather").intValue();
                mc.world.setRainGradient(w == 0 ? 0f : 1f);
                mc.world.setThunderGradient(w == 2 ? 1f : 0f);
            });
    }

    interface OptionGetter<T> {
        SimpleOption<T> get(MinecraftClient mc);
    }

    interface ValueGetter<T> {
        T get(ElpisModule m);
    }

    static <T> void option(String id, OptionGetter<T> option, ValueGetter<T> value) {
        ElpisModule m = mod(id);
        m.tick(mc -> {
            SimpleOption<T> o = option.get(mc);
            if (!restore.containsKey(id)) {
                T old = o.getValue();
                restore.put(id, () -> o.setValue(old));
            }
            T wanted = value.get(m);
            if (!wanted.equals(o.getValue())) o.setValue(wanted);
        }).onDisable(mc -> {
            Runnable r = restore.remove(id);
            if (r != null) r.run();
        });
    }

    /** Vrai une fois par appui, jamais pendant qu'un ecran est ouvert. */
    static boolean pressed(MinecraftClient mc, int key) {
        if (key < 32) return false;
        if (GLFW.glfwGetKey(mc.getWindow().getHandle(), key) != GLFW.GLFW_PRESS) {
            held.remove(key);
            return false;
        }
        // Touche deja enfoncee en quittant un ecran : elle ne compte pas
        return held.add(key) && mc.currentScreen == null;
    }

    /** Envoie un message, ou une commande s'il commence par une barre oblique. */
    private static void say(MinecraftClient mc, String text) {
        String t = text.trim();
        if (t.startsWith("/") && t.length() > 1) mc.player.networkHandler.sendChatCommand(t.substring(1));
        else if (!t.isEmpty()) mc.player.networkHandler.sendChatMessage(t);
    }

    private static boolean says(String text, String words) {
        for (String w : words.toLowerCase(Locale.ROOT).split(",")) {
            if (!w.isBlank() && text.contains(w.trim())) return true;
        }
        return false;
    }

    private static void mention(String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ElpisModule m = mod("mention_highlight");
        if (!m.enabled || mc.player == null) return;
        if (!says(text, mc.getSession().getUsername() + "," + m.s("words").text)) return;
        var sounds = new net.minecraft.sound.SoundEvent[] {SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), SoundEvents.ENTITY_PLAYER_LEVELUP};
        mc.player.playSound(sounds[m.s("sound").intValue()], m.s("volume").floatValue() / 100f, 1.4f);
        if (m.s("message").bool()) mc.inGameHud.setOverlayMessage(Text.literal("Someone mentioned you"), false);
    }
}
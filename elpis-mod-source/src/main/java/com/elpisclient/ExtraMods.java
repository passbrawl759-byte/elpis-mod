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
        mod("combo_counter").text(mc -> combo > 0 ? "Combo: " + combo : "")
            .tick(mc -> {
                if (mc.player.hurtTime > 0 || System.currentTimeMillis() - lastHit > 3000) combo = 0;
            }).textStyle().at(0.45f, 0.62f);
        mod("reach_display").text(mc -> String.format(Locale.ROOT, "Reach: %.2f", reach))
            .textStyle().at(0.45f, 0.67f);
        mod("player_list").text(mc -> {
            StringBuilder sb = new StringBuilder();
            int n = 0;
            for (PlayerEntity p : mc.world.getPlayers()) {
                if (p == mc.player || n >= 8) continue;
                if (n++ > 0) sb.append('\n');
                sb.append(p.getName().getString()).append(' ').append((int) mc.player.distanceTo(p)).append('m');
            }
            return sb.toString();
        }).textStyle().at(0.86f, 0.20f);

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
        mod("auto_gg").tick(mc -> { });
        mod("mention_highlight").tick(mc -> { });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String t = message.getString().toLowerCase(Locale.ROOT);
            long now = System.currentTimeMillis();
            MinecraftClient mc = MinecraftClient.getInstance();
            if (ModRegistry.isOn("auto_gg") && mc.player != null && now - lastGg > 60000
                    && (t.contains("winner") || t.contains("game over") || t.contains("victory!"))) {
                lastGg = now;
                mc.player.networkHandler.sendChatMessage("gg");
            }
            mention(t);
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null && sender != null && !sender.name().equals(mc.getSession().getUsername())) {
                mention(message.getString().toLowerCase(Locale.ROOT));
            }
        });

        mod("command_aliases").tick(mc -> { });
        ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
            if (!ModRegistry.isOn("command_aliases")) return command;
            switch (command) {
                case "gmc": return "gamemode creative";
                case "gms": return "gamemode survival";
                case "gma": return "gamemode adventure";
                case "gmsp": return "gamemode spectator";
                case "l": return "lobby";
                default: return command;
            }
        });

        mod("chat_macros").set(
                Setting.key("k1", "Send \"gg\"", GLFW.GLFW_KEY_KP_1),
                Setting.key("k2", "Send \"Hello!\"", GLFW.GLFW_KEY_KP_2),
                Setting.key("k3", "Send \"Thanks!\"", GLFW.GLFW_KEY_KP_3),
                Setting.key("k4", "Send \"Good luck!\"", GLFW.GLFW_KEY_KP_4))
            .tick(mc -> {
                String[] texts = {"gg", "Hello!", "Thanks!", "Good luck!"};
                for (int i = 0; i < 4; i++) {
                    if (pressed(mc, mod("chat_macros").s("k" + (i + 1)).intValue())) {
                        mc.player.networkHandler.sendChatMessage(texts[i]);
                    }
                }
            });

        mod("quick_screenshot").set(Setting.key("key", "Screenshot key", GLFW.GLFW_KEY_F8))
            .tick(mc -> {
                if (pressed(mc, mod("quick_screenshot").s("key").intValue())) {
                    ScreenshotRecorder.saveScreenshot(mc.runDirectory, mc.getFramebuffer(),
                        text -> mc.execute(() -> mc.inGameHud.getChatHud().addMessage(text)));
                }
            });

        mod("death_coords").tick(mc -> {
            boolean now = mc.player.getHealth() <= 0f;
            if (now && !dead) {
                mc.inGameHud.getChatHud().addMessage(Text.literal("You died at "
                    + mc.player.getBlockX() + ", " + mc.player.getBlockY() + ", " + mc.player.getBlockZ()));
            }
            dead = now;
        });

        // ---------- Options du jeu : l'ancienne valeur revient quand on coupe le mod ----------
        option("raw_input", mc -> mc.options.getRawMouseInput(), m -> true);
        mod("hurt_cam").set(Setting.slider("strength", "Shake strength", 0, 100, 5, 0, "%"));
        option("hurt_cam", mc -> mc.options.getDamageTiltStrength(), m -> m.s("strength").value / 100.0);
        option("screen_shake", mc -> mc.options.getDistortionEffectScale(), m -> 0.0);
        mod("menu_blur").set(Setting.slider("amount", "Blur amount", 0, 10, 1, 5, ""));
        option("menu_blur", mc -> mc.options.getMenuBackgroundBlurriness(), m -> m.s("amount").intValue());
        mod("clouds").set(Setting.choice("mode", "Clouds", 0, "Off", "Fast", "Fancy"));
        option("clouds", mc -> mc.options.getCloudRenderMode(), m -> CloudRenderMode.values()[m.s("mode").intValue()]);
        mod("particles").set(Setting.choice("amount", "Amount", 2, "All", "Decreased", "Minimal"));
        option("particles", mc -> mc.options.getParticles(), m -> ParticlesMode.values()[m.s("amount").intValue()]);
        option("hide_vignette", mc -> mc.options.getVignette(), m -> false);

        // ---------- Visuel ----------
        mod("low_fire").tick(mc -> { });
        mod("totem_animation").tick(mc -> { });
        mod("swing_speed").set(Setting.slider("speed", "Swing speed", 50, 200, 10, 100, "%")).tick(mc -> { });
        mod("time_changer").set(Setting.choice("time", "Time", 1, "Sunrise", "Noon", "Sunset", "Midnight"))
            .tick(mc -> {
                long[] times = {0L, 6000L, 12500L, 18000L};
                mc.world.setTime(mc.world.getTime(), times[mod("time_changer").s("time").intValue()], false);
            });
        mod("weather_changer").set(Setting.choice("weather", "Weather", 0, "Clear", "Rain", "Thunder"))
            .tick(mc -> {
                int w = mod("weather_changer").s("weather").intValue();
                mc.world.setRainGradient(w == 0 ? 0f : 1f);
                mc.world.setThunderGradient(w == 2 ? 1f : 0f);
            });
    }

    private interface OptionGetter<T> {
        SimpleOption<T> get(MinecraftClient mc);
    }

    private interface ValueGetter<T> {
        T get(ElpisModule m);
    }

    private static <T> void option(String id, OptionGetter<T> option, ValueGetter<T> value) {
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

    private static boolean pressed(MinecraftClient mc, int key) {
        boolean down = mc.currentScreen == null && key > 0
            && GLFW.glfwGetKey(mc.getWindow().getHandle(), key) == GLFW.GLFW_PRESS;
        if (!down) {
            held.remove(key);
            return false;
        }
        return held.add(key);
    }

    private static void mention(String text) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!ModRegistry.isOn("mention_highlight") || mc.player == null) return;
        if (!text.contains(mc.getSession().getUsername().toLowerCase(Locale.ROOT))) return;
        mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_PLING.value(), 1f, 1.4f);
        mc.inGameHud.setOverlayMessage(Text.literal("Someone mentioned you"), false);
    }
}

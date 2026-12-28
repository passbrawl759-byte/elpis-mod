package com.elpisclient;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.debug.DebugHudEntries;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Deuxieme lot : HUD du jeu (API Fabric), affichages de debug et automatismes. */
public final class ExtraMods2 {
    private record Pickup(ItemStack stack, String text, long time) { }

    private static final List<Pickup> pickups = new ArrayList<>();
    private static Map<Item, Integer> counts;
    private static int slot = -1;
    private static boolean smoothing;
    private static ServerInfo server;
    private static int wait;
    private static int tries;

    private static ElpisModule mod(String id) {
        return ModRegistry.get(id);
    }

    public static void register() {
        // ---------- Deplacer les elements du jeu ----------
        movable("scoreboard", VanillaHudElements.SCOREBOARD, 1f, 0.5f);
        movable("action_bar", VanillaHudElements.OVERLAY_MESSAGE, 0.5f, 0.85f);
        movable("tab_style", VanillaHudElements.PLAYER_LIST, 0.5f, 0f);
        ModRegistry.hud("boss_bar", "Boss Bar", "Move, resize or hide the boss bar.", Items.DRAGON_HEAD);
        movable("boss_bar", VanillaHudElements.BOSS_BAR, 0.5f, 0f);
        ModRegistry.hud("item_name", "Held Item Name", "Move, resize or hide the name of your item.", Items.NAME_TAG);
        movable("item_name", VanillaHudElements.HELD_ITEM_TOOLTIP, 0.5f, 0.85f);
        ModRegistry.hud("titles", "Titles", "Move, resize or hide big titles.", Items.OAK_SIGN);
        movable("titles", VanillaHudElements.TITLE_AND_SUBTITLE, 0.5f, 0.5f);

        // ---------- Viseur ----------
        mod("crosshair").set(Setting.choice("shape", "Shape", 0, "Cross", "Dot", "Square", "T", "Circle"),
                Setting.color("color", "Color", 0xFFFFFFFF),
                Setting.slider("size", "Size", 1, 12, 1, 4, ""),
                Setting.slider("gap", "Gap", 0, 8, 1, 0, ""), Setting.slider("thick", "Thickness", 1, 4, 1, 1, ""),
                Setting.bool("dot", "Center dot", false), Setting.bool("outline", "Outline", false),
                Setting.slider("alpha", "Opacity", 10, 100, 5, 100, "%"),
                Setting.bool("target", "Other color on a target", false), Setting.color("target_color", "Target color", 0xFFFF5555),
                Setting.bool("attack", "Attack cooldown bar", true))
            .tick(mc -> { }).preview((c, mc, m) -> {
                crosshair(c, m, 40, 14);
                return new int[] {80, 28};
            });
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (ctx, counter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!ModRegistry.isOn("crosshair") || !mc.options.getPerspective().isFirstPerson()) {
                original.render(ctx, counter);
                return;
            }
            crosshair(ctx, mod("crosshair"), ctx.getScaledWindowWidth() / 2, ctx.getScaledWindowHeight() / 2);
        });

        // ---------- Citrouille : on ne masque les effets que si on en porte une ----------
        mod("pumpkin_overlay").tick(mc -> { });
        HudElementRegistry.replaceElement(VanillaHudElements.MISC_OVERLAYS, original -> (ctx, counter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (ModRegistry.isOn("pumpkin_overlay") && mc.player != null
                    && mc.player.getEquippedStack(EquipmentSlot.HEAD).isOf(Items.CARVED_PUMPKIN)) return;
            original.render(ctx, counter);
        });

        // ---------- Journal des objets ramasses ----------
        mod("pickup_log").set(Setting.bool("icons", "Show icons", true), Setting.bool("total", "Show total owned", true),
                Setting.slider("time", "Stay on screen", 1, 10, 1, 4, "s"), Setting.slider("lines", "Max lines", 1, 12, 1, 6, ""),
                Setting.color("color", "Text color", 0xFFFFFFFF)).tick(ExtraMods2::trackPickups);
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.of("elpis", "pickup_log"), (ctx, counter) -> {
            if (!ModRegistry.isOn("pickup_log")) return;
            long now = System.currentTimeMillis();
            ElpisModule m = mod("pickup_log");
            pickups.removeIf(p -> now - p.time() > m.s("time").value * 1000);
            int y = ctx.getScaledWindowHeight() - 60;
            for (int i = pickups.size() - 1; i >= 0; i--) {
                String t = pickups.get(i).text();
                int x = ctx.getScaledWindowWidth() - 6;
                if (m.s("icons").bool()) {
                    x -= 12;
                    ctx.getMatrices().pushMatrix();
                    ctx.getMatrices().translate(x, y - 2);
                    ctx.getMatrices().scale(0.75f, 0.75f);
                    ctx.drawItem(pickups.get(i).stack(), 0, 0);
                    ctx.getMatrices().popMatrix();
                    x -= 4;
                }
                Ui.textShadow(ctx, t, x - Ui.tw(t), y, m.s("color").color());
                y -= 13;
            }
        });

        // ---------- Verrou de la barre d'objets ----------
        mod("hotbar_lock").set(Setting.bool("sneak", "Allow scrolling while sneaking", false)).tick(mc -> {
            int now = mc.player.getInventory().getSelectedSlot();
            boolean wanted = mc.options.pickItemKey.isPressed() || mc.currentScreen != null
                || mod("hotbar_lock").s("sneak").bool() && mc.options.sneakKey.isPressed();
            for (KeyBinding key : mc.options.hotbarKeys) wanted |= key.isPressed();
            if (slot >= 0 && now != slot && !wanted) mc.player.getInventory().setSelectedSlot(slot);
            else slot = now;
        }).onDisable(mc -> slot = -1);

        // ---------- Hitbox et bordures de chunks ----------
        mod("hitboxes").set(Setting.color("color", "Hitbox color", 0xFFFFFFFF));
        debug("hitboxes", DebugHudEntries.ENTITY_HITBOXES);
        debug("chunk_borders", DebugHudEntries.CHUNK_BORDERS);

        // ---------- Zoom cinematique ----------
        mod("smooth_zoom").tick(mc -> {
            ElpisModule zoom = mod("zoom");
            boolean zooming = zoom.enabled && mc.currentScreen == null
                && GLFW.glfwGetKey(mc.getWindow().getHandle(), zoom.s("key").intValue()) == GLFW.GLFW_PRESS;
            if (zooming && !mc.options.smoothCameraEnabled) {
                mc.options.smoothCameraEnabled = true;
                smoothing = true;
            } else if (!zooming) {
                stopSmoothing(mc);
            }
        }).onDisable(ExtraMods2::stopSmoothing);

        // ---------- Reconnexion automatique ----------
        mod("auto_reconnect").set(Setting.slider("delay", "Wait before trying", 1, 60, 1, 5, "s"), Setting.slider("tries", "Number of tries", 1, 20, 1, 3, "")).tick(mc -> { });
        ClientTickEvents.END_CLIENT_TICK.register(ExtraMods2::reconnectTick);
    }

    private static void movable(String id, Identifier element, float anchorX, float anchorY) {
        ElpisModule m = mod(id);
        m.set(Setting.slider("x", "Move left / right", -400, 400, 5, 0, ""),
              Setting.slider("y", "Move up / down", -300, 300, 5, 0, ""),
              Setting.slider("size", "Size", 50, 150, 5, 100, "%"),
              Setting.bool("hide", "Hide it", false))
         .tick(mc -> { });
        HudElementRegistry.replaceElement(element, vanilla -> (ctx, counter) -> {
            net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement original = (c, t) -> {
                if (!id.equals("scoreboard") || !Visuals.scoreboard(c)) vanilla.render(c, t);
            };
            if (m.enabled && m.s("hide").bool()) return;
            if (!m.enabled) {
                original.render(ctx, counter);
                return;
            }
            float s = m.s("size").floatValue() / 100f;
            float ax = ctx.getScaledWindowWidth() * anchorX;
            float ay = ctx.getScaledWindowHeight() * anchorY;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(ax + m.s("x").floatValue(), ay + m.s("y").floatValue());
            ctx.getMatrices().scale(s, s);
            ctx.getMatrices().translate(-ax, -ay);
            original.render(ctx, counter);
            ctx.getMatrices().popMatrix();
        });
    }

    private static void crosshair(DrawContext c, ElpisModule m, int x, int y) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int n = m.s("size").intValue();
        int gap = m.s("gap").intValue();
        int t = m.s("thick").intValue();
        int col = m.s("color").color();
        if (m.s("target").bool() && mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult) col = m.s("target_color").color();
        col = Ui.alpha(col, (int) (m.s("alpha").value * 2.55));
        int o = x - t / 2, p = y - t / 2; // coin du trait central
        int shape = m.s("shape").intValue();
        if (shape == 0 || shape == 3) {
            bar(c, m, o - gap - n, p, n, t, col);
            bar(c, m, o + t + gap, p, n, t, col);
            bar(c, m, o, p + t + gap, t, n, col);
            if (shape == 0) bar(c, m, o, p - gap - n, t, n, col);
        } else if (shape == 2) {
            bar(c, m, x - n, y - n, 2 * n, t, col);
            bar(c, m, x - n, y + n - t, 2 * n, t, col);
            bar(c, m, x - n, y - n + t, t, 2 * n - 2 * t, col);
            bar(c, m, x + n - t, y - n + t, t, 2 * n - 2 * t, col);
        } else if (shape == 4) {
            float s = n * 2 + 1;
            if (m.s("outline").bool()) HudDraw.ring(c, x - n - 0.5f, y - n - 0.5f, s + 1, s + 1, (s + 1) / 2, 0xB0000000);
            HudDraw.ring(c, x - n, y - n, s, s, s / 2, col);
        }
        if (shape == 1 || m.s("dot").bool() || (shape == 0 || shape == 3) && gap == 0) bar(c, m, o, p, t, t, col);
        float ready = mc.player == null ? 1 : mc.player.getAttackCooldownProgress(0);
        if (m.s("attack").bool() && ready < 1) {
            c.fill(x - 8, y + n + gap + 6, x + 8, y + n + gap + 8, 0x80000000);
            c.fill(x - 8, y + n + gap + 6, x - 8 + Math.round(16 * ready), y + n + gap + 8, col);
        }
    }

    private static void bar(DrawContext c, ElpisModule m, int x, int y, int w, int h, int color) {
        if (m.s("outline").bool()) c.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xB0000000);
        c.fill(x, y, x + w, y + h, color);
    }
    private static void trackPickups(MinecraftClient mc) {
        // Inventaire ouvert : on ne compte pas les objets qu'on deplace
        if (mc.currentScreen != null) {
            counts = null;
            return;
        }
        Map<Item, Integer> now = new HashMap<>();
        Map<Item, ItemStack> stacks = new HashMap<>();
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isEmpty()) continue;
            now.merge(st.getItem(), st.getCount(), Integer::sum);
            stacks.put(st.getItem(), st);
        }
        if (counts != null) {
            now.forEach((item, n) -> {
                int more = n - counts.getOrDefault(item, 0);
                if (more <= 0) return;
                // Le meme objet ramasse en continu : une seule ligne qui s'additionne
                Pickup last = pickups.isEmpty() ? null : pickups.get(pickups.size() - 1);
                if (last != null && last.stack().isOf(item)) {
                    more += last.stack().getCount();
                    pickups.remove(pickups.size() - 1);
                }
                ItemStack shown = stacks.get(item).copyWithCount(more);
                String total = mod("pickup_log").s("total").bool() ? " (" + n + ")" : "";
                pickups.add(new Pickup(shown, "+" + more + " " + shown.getName().getString() + total, System.currentTimeMillis()));
            });
            while (pickups.size() > mod("pickup_log").s("lines").intValue()) pickups.remove(0);
        }
        counts = now;
    }

    private static void debug(String id, Identifier entry) {
        mod(id).tick(mc -> {
            if (!mc.debugHudEntryList.isEntryVisible(entry)) mc.debugHudEntryList.toggleVisibility(entry);
        }).onDisable(mc -> {
            if (mc.debugHudEntryList.isEntryVisible(entry)) mc.debugHudEntryList.toggleVisibility(entry);
        });
    }

    private static void stopSmoothing(MinecraftClient mc) {
        if (smoothing) mc.options.smoothCameraEnabled = false;
        smoothing = false;
    }

    private static void reconnectTick(MinecraftClient mc) {
        if (mc.world != null) {
            server = mc.getCurrentServerEntry();
            tries = 0;
            wait = 0;
            return;
        }
        if (!ModRegistry.isOn("auto_reconnect") || server == null || tries >= mod("auto_reconnect").s("tries").intValue()
                || !(mc.currentScreen instanceof DisconnectedScreen)) return;
        if (++wait < mod("auto_reconnect").s("delay").intValue() * 20) return;
        wait = 0;
        tries++;
        ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(server.address), server, false, null);
    }
}

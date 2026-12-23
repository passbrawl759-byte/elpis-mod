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
    private record Pickup(String text, long time) { }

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

        // ---------- Viseur ----------
        mod("crosshair").set(Setting.choice("shape", "Shape", 0, "Cross", "Dot", "Square"),
                Setting.color("color", "Color", 0xFFFFFFFF),
                Setting.slider("size", "Size", 2, 10, 1, 4, ""))
            .tick(mc -> { });
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (ctx, counter) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!ModRegistry.isOn("crosshair") || !mc.options.getPerspective().isFirstPerson()) {
                original.render(ctx, counter);
                return;
            }
            crosshair(ctx, mod("crosshair"));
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
        mod("pickup_log").tick(ExtraMods2::trackPickups);
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.of("elpis", "pickup_log"), (ctx, counter) -> {
            if (!ModRegistry.isOn("pickup_log")) return;
            long now = System.currentTimeMillis();
            pickups.removeIf(p -> now - p.time() > 4000);
            int y = ctx.getScaledWindowHeight() - 60;
            for (int i = pickups.size() - 1; i >= 0; i--) {
                String t = pickups.get(i).text();
                Ui.textShadow(ctx, t, ctx.getScaledWindowWidth() - Ui.tw(t) - 6, y, 0xFFFFFFFF);
                y -= 11;
            }
        });

        // ---------- Verrou de la barre d'objets ----------
        mod("hotbar_lock").tick(mc -> {
            int now = mc.player.getInventory().getSelectedSlot();
            boolean wanted = mc.options.pickItemKey.isPressed() || mc.currentScreen != null;
            for (KeyBinding key : mc.options.hotbarKeys) wanted |= key.isPressed();
            if (slot >= 0 && now != slot && !wanted) mc.player.getInventory().setSelectedSlot(slot);
            else slot = now;
        }).onDisable(mc -> slot = -1);

        // ---------- Hitbox et bordures de chunks ----------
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

        // ---------- Reconnexion automatique (3 essais) ----------
        mod("auto_reconnect").tick(mc -> { });
        ClientTickEvents.END_CLIENT_TICK.register(ExtraMods2::reconnectTick);
    }

    private static void movable(String id, Identifier element, float anchorX, float anchorY) {
        ElpisModule m = mod(id);
        m.set(Setting.slider("x", "Move left / right", -400, 400, 5, 0, ""),
              Setting.slider("y", "Move up / down", -300, 300, 5, 0, ""),
              Setting.slider("size", "Size", 50, 150, 5, 100, "%"))
         .tick(mc -> { });
        HudElementRegistry.replaceElement(element, original -> (ctx, counter) -> {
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

    private static void crosshair(DrawContext c, ElpisModule m) {
        int x = c.getScaledWindowWidth() / 2;
        int y = c.getScaledWindowHeight() / 2;
        int n = m.s("size").intValue();
        int col = m.s("color").color();
        switch (m.s("shape").intValue()) {
            case 1 -> c.fill(x - 1, y - 1, x + 1, y + 1, col);
            case 2 -> {
                c.fill(x - n, y - n, x + n, y - n + 1, col);
                c.fill(x - n, y + n - 1, x + n, y + n, col);
                c.fill(x - n, y - n, x - n + 1, y + n, col);
                c.fill(x + n - 1, y - n, x + n, y + n, col);
            }
            default -> {
                c.fill(x - n, y, x + n + 1, y + 1, col);
                c.fill(x, y - n, x + 1, y + n + 1, col);
            }
        }
    }

    private static void trackPickups(MinecraftClient mc) {
        // Inventaire ouvert : on ne compte pas les objets qu'on deplace
        if (mc.currentScreen != null) {
            counts = null;
            return;
        }
        Map<Item, Integer> now = new HashMap<>();
        Map<Item, String> names = new HashMap<>();
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isEmpty()) continue;
            now.merge(st.getItem(), st.getCount(), Integer::sum);
            names.put(st.getItem(), st.getName().getString());
        }
        if (counts != null) {
            now.forEach((item, n) -> {
                int more = n - counts.getOrDefault(item, 0);
                if (more > 0) pickups.add(new Pickup("+" + more + " " + names.get(item), System.currentTimeMillis()));
            });
            while (pickups.size() > 6) pickups.remove(0);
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
        if (!ModRegistry.isOn("auto_reconnect") || server == null || tries >= 3
                || !(mc.currentScreen instanceof DisconnectedScreen)) return;
        if (++wait < 100) return;
        wait = 0;
        tries++;
        ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(server.address), server, false, null);
    }
}

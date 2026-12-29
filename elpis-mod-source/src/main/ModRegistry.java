package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ModRegistry {
    public static final List<ElpisModule> ALL = new ArrayList<>();
    private static final Map<String, ElpisModule> BY_ID = new HashMap<>();
    static final long START = System.currentTimeMillis();

    private static ElpisModule add(ModCategory cat, String id, String name, String desc, Item icon) {
        ElpisModule m = new ElpisModule(id, name, desc, cat, icon);
        ALL.add(m);
        BY_ID.put(id, m);
        return m;
    }

    static ElpisModule hud(String id, String name, String desc, Item icon) {
        return add(ModCategory.HUD, id, name, desc, icon);
    }

    static ElpisModule game(String id, String name, String desc, Item icon) {
        return add(ModCategory.GAMEPLAY, id, name, desc, icon);
    }

    static ElpisModule vis(String id, String name, String desc, Item icon) {
        return add(ModCategory.VISUAL, id, name, desc, icon);
    }

    public static ElpisModule get(String id) {
        return BY_ID.get(id);
    }

    public static boolean isOn(String id) {
        ElpisModule m = BY_ID.get(id);
        return m != null && m.enabled;
    }

    public static int count(ModCategory c) {
        int n = 0;
        for (ElpisModule m : ALL) {
            if (c == null || m.category == c) n++;
        }
        return n;
    }

    public static int enabledCount() {
        int n = 0;
        for (ElpisModule m : ALL) {
            if (m.enabled) n++;
        }
        return n;
    }

    public static void set(ElpisModule m, boolean on, MinecraftClient mc, boolean save) {
        boolean was = m.enabled;
        m.enabled = on;
        if (was && !on && m.disableFn != null) {
            try {
                m.disableFn.accept(mc);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        if (save) ElpisConfig.save();
    }

    public static void toggle(ElpisModule m) {
        set(m, !m.enabled, MinecraftClient.getInstance(), true);
    }

    public static void tickAll(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        for (ElpisModule m : ALL) {
            if (m.enabled && m.tickFn != null) {
                try {
                    m.tickFn.accept(mc);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }

    private static String hide(String s, String what) {
        return isOn("streamer_mode") && get("streamer_mode").s(what).bool() ? "hidden" : s;
    }

    /** Chaque mod peut avoir sa touche pour s'allumer ou s'eteindre en jeu. */
    static void addKeys() {
        for (ElpisModule m : ALL) {
            if (m.working()) m.set(Setting.key("toggle_key", "On / off key", 0));
        }
    }

    static void toggleKeys(MinecraftClient mc) {
        if (mc.player == null) return;
        for (ElpisModule m : ALL) {
            int key = m.s("toggle_key").intValue();
            if (key < 32 || !ExtraMods.pressed(mc, key)) continue;
            toggle(m);
            mc.inGameHud.setOverlayMessage(net.minecraft.text.Text.literal(m.name + (m.enabled ? ": ON" : ": OFF")), false);
        }
    }

    static String biome(MinecraftClient mc, BlockPos pos) {
        return mc.world.getBiome(pos).getKey().map(k -> title(k.getValue().getPath())).orElse("unknown");
    }

    private static String title(String path) {
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("_")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    // ---------- Textes des mods HUD ----------

    static String fps(MinecraftClient mc) {
        return mc.getCurrentFps() + " FPS";
    }

    static String cps(MinecraftClient mc) {
        ElpisModule m = get("cps");
        if (m != null && m.s("show_right").bool()) return "CPS: " + CpsTracker.left() + " | " + CpsTracker.right();
        return "CPS: " + CpsTracker.left();
    }

    static String coords(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        ElpisModule m = get("coordinates");
        int dec = m == null ? 0 : m.s("decimals").intValue();
        String t;
        if (dec <= 0) t = p.getBlockX() + ", " + p.getBlockY() + ", " + p.getBlockZ();
        else {
            String f = "%." + dec + "f";
            t = String.format(f, p.getX()) + ", " + String.format(f, p.getY()) + ", " + String.format(f, p.getZ());
        }
        t = hide(t, "coords");
        if (m != null && m.s("lines").intValue() == 1 && !t.equals("hidden")) {
            String[] at = t.split(", ");
            t = "X: " + at[0] + "\nY: " + at[1] + "\nZ: " + at[2];
        } else {
            t = "XYZ: " + t;
        }
        if (m != null && m.s("facing").bool()) t += "\nFacing: " + mc.player.getHorizontalFacing().asString();
        return t;
    }

    static String durability(MinecraftClient mc) {
        ElpisModule m = get("durability_alert");
        double limit = m == null ? 10 : m.s("threshold").value;
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
        StringBuilder sb = new StringBuilder();
        for (EquipmentSlot s : slots) {
            ItemStack st = mc.player.getEquippedStack(s);
            if (st.isDamageable() && st.getMaxDamage() > 0) {
                int left = st.getMaxDamage() - st.getDamage();
                if (left * 100.0 / st.getMaxDamage() < limit) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append("! ").append(st.getName().getString()).append(" is almost broken");
                }
            }
        }
        return sb.toString();
    }

    static String ping(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null) return "Ping: -";
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        if (e == null) return "Ping: -";
        return "Ping: " + e.getLatency() + " ms";
    }

    private static double pingRate(MinecraftClient mc) {
        PlayerListEntry e = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? -1 : e.getLatency() < 80 ? 1 : e.getLatency() < 160 ? 0.5 : 0;
    }

    static String itemCount(MinecraftClient mc) {
        ItemStack hand = mc.player.getMainHandStack();
        if (hand.isEmpty()) return "";
        int n = 0;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack st = mc.player.getInventory().getStack(i);
            if (st.isOf(hand.getItem())) n += st.getCount();
        }
        return hand.getName().getString() + ": " + n;
    }

    static String speed(MinecraftClient mc) {
        Vec3d v = mc.player.getVelocity();
        double bps = Math.sqrt(v.x * v.x + v.z * v.z) * 20.0;
        ElpisModule m = get("speed");
        if (m != null && m.s("unit").intValue() == 1) return String.format("Speed: %.1f km/h", bps * 3.6);
        return String.format("Speed: %.1f b/s", bps);
    }

    static String clock(MinecraftClient mc) {
        ElpisModule m = get("clock");
        boolean h24 = m == null || m.s("h24").bool();
        boolean sec = m == null || m.s("seconds").bool();
        String day = m != null && m.s("date").bool() ? "EEE d MMM  " : "";
        String pattern = day + (h24 ? "HH:mm" : "hh:mm") + (sec ? ":ss" : "") + (h24 ? "" : " a");
        return java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern(pattern, java.util.Locale.ENGLISH));
    }

    static String memory(MinecraftClient mc) {
        Runtime r = Runtime.getRuntime();
        long used = (r.totalMemory() - r.freeMemory()) / 1048576L;
        long max = r.maxMemory() / 1048576L;
        ElpisModule m = get("memory");
        if (m != null && m.s("percent").bool()) return "Memory: " + (used * 100 / Math.max(1, max)) + "%";
        return "Memory: " + used + "/" + max + " MB";
    }

    // ---------- Mods HUD qui se dessinent eux-memes ----------

    static int[] keystrokes(DrawContext c, MinecraftClient mc, ElpisModule m) {
        long win = mc.getWindow().getHandle();
        int on = Ui.alpha(m.s("pressed_color").color(), 200);
        int off = Ui.alpha(m.s("key_color").color(), (int) (m.s("key_alpha").value * 2.55));
        int k = 20;
        int g = m.s("gap").intValue();
        boolean real = m.s("real").bool();
        keyText = m.s("text_color").color();
        keyTextOn = m.s("text_on").color();
        keyRound = new int[] {0, 3, 99}[m.s("corners").intValue()];
        keyBorder = m.s("border").bool();
        key(c, real ? name(mc.options.forwardKey) : "W", k + g, 0, k, k, mc.options.forwardKey.isPressed(), on, off);
        key(c, real ? name(mc.options.leftKey) : "A", 0, k + g, k, k, mc.options.leftKey.isPressed(), on, off);
        key(c, real ? name(mc.options.backKey) : "S", k + g, k + g, k, k, mc.options.backKey.isPressed(), on, off);
        key(c, real ? name(mc.options.rightKey) : "D", 2 * (k + g), k + g, k, k, mc.options.rightKey.isPressed(), on, off);
        int w = 3 * k + 2 * g;
        int h = 2 * k + g;
        if (m.s("space").bool()) {
            key(c, "SPACE", 0, h + g, w, 14, mc.options.jumpKey.isPressed(), on, off);
            h += g + 14;
        }
        if (m.s("mouse").bool()) {
            int bw = (w - g) / 2;
            boolean l = GLFW.glfwGetMouseButton(win, 0) == GLFW.GLFW_PRESS;
            boolean r = GLFW.glfwGetMouseButton(win, 1) == GLFW.GLFW_PRESS;
            key(c, "LMB" + (m.s("cps").bool() ? " " + CpsTracker.left() : ""), 0, h + g, bw, 16, l, on, off);
            key(c, "RMB" + (m.s("cps").bool() ? " " + CpsTracker.right() : ""), bw + g, h + g, bw, 16, r, on, off);
            h += g + 16;
        }
        return new int[] {w, h};
    }

    private static int keyText;
    private static int keyTextOn;
    private static int keyRound;
    private static boolean keyBorder;

    /** Lettre de la vraie touche (Z, Q, S, D sur un clavier AZERTY). */
    private static String name(net.minecraft.client.option.KeyBinding k) {
        return Ui.fit(k.getBoundKeyLocalizedText().getString().toUpperCase(java.util.Locale.ROOT), 18);
    }

    private static void key(DrawContext c, String label, int x, int y, int w, int h, boolean pressed, int on, int off) {
        Ui.rrect(c, x, y, w, h, keyRound, pressed ? on : off);
        if (keyBorder) Ui.rborder(c, x, y, w, h, keyRound, pressed ? 0x80FFFFFF : 0x30FFFFFF);
        Ui.ctext(c, label, x + w / 2, y + (h - 8) / 2, pressed ? keyTextOn : keyText);
    }

    static int[] armor(DrawContext c, MinecraftClient mc, ElpisModule m) {
        ClientPlayerEntity p = mc.player;
        if (p == null) return null;
        List<EquipmentSlot> slots = new ArrayList<>();
        slots.add(EquipmentSlot.HEAD);
        slots.add(EquipmentSlot.CHEST);
        slots.add(EquipmentSlot.LEGS);
        slots.add(EquipmentSlot.FEET);
        if (m.s("held").bool()) slots.add(EquipmentSlot.MAINHAND);
        boolean horizontal = m.s("layout").intValue() == 1;
        boolean nums = m.s("numbers").bool();
        boolean percent = m.s("unit").intValue() == 1;
        int back = Ui.alpha(0x000000, (int) (m.s("bg_alpha").value * 2.55));
        boolean blink = System.currentTimeMillis() / 300 % 2 == 0;
        int bw = nums ? 54 : 24;
        int bh = 22;
        int g = 2;
        int x = 0;
        int y = 0;
        int n = 0;
        for (EquipmentSlot slot : slots) {
            ItemStack st = p.getEquippedStack(slot);
            if (st.isEmpty()) continue;
            if (back >>> 24 > 0) {
                Ui.rrect(c, x, y, bw, bh, 3, back);
                Ui.rborder(c, x, y, bw, bh, 3, 0x30FFFFFF);
            }
            c.drawItem(st, x + 4, y + 3);
            if (st.isDamageable() && st.getMaxDamage() > 0) {
                int max = st.getMaxDamage();
                int left = max - st.getDamage();
                float f = left / (float) max;
                int col = f > 0.5f ? 0xFF55FF55 : (f > 0.25f ? 0xFFFFD84D : 0xFFFF5555);
                if (m.s("warn").bool() && f < 0.1f && blink) Ui.rborder(c, x, y, bw, bh, 3, 0xFFFF5555);
                if (nums) Ui.text(c, percent ? Math.round(f * 100) + "%" : String.valueOf(left), x + 24, y + 7, m.s("auto_color").bool() ? col : 0xFFFFFFFF);
                if (m.s("bar").bool()) c.fill(x + 3, y + bh - 3, x + 3 + Math.round((bw - 6) * f), y + bh - 2, col);
            } else if (nums && st.getCount() > 1) {
                Ui.text(c, String.valueOf(st.getCount()), x + 24, y + 7, 0xFFFFFFFF);
            }
            n++;
            if (horizontal) x += bw + g;
            else y += bh + g;
        }
        if (n == 0) return new int[] {0, 0};
        if (horizontal) return new int[] {n * bw + (n - 1) * g, bh};
        return new int[] {bw, n * bh + (n - 1) * g};
    }

    static int[] inventory(DrawContext c, MinecraftClient mc, ElpisModule m) {
        ClientPlayerEntity p = mc.player;
        if (p == null) return null;
        boolean bar = m.s("hotbar").bool();
        int rows = bar ? 4 : 3;
        int w = 9 * 18 + 6;
        int h = rows * 18 + 6;
        if (m.s("hide_empty").bool() && !HudRenderer.sampling) {
            boolean empty = true;
            for (int i = 9; i < 36; i++) empty &= p.getInventory().getStack(i).isEmpty();
            if (empty) return null;
        }
        if (m.s("bg").bool()) {
            Ui.rrect(c, 0, 0, w, h, 4, Ui.alpha(0x000000, (int) (m.s("bg_alpha").value * 2.55)));
        }
        for (int i = 0; i < rows * 9; i++) {
            ItemStack st = p.getInventory().getStack((9 + i) % 36);
            int x = 3 + (i % 9) * 18;
            int y = 3 + (i / 9) * 18;
            if (m.s("slots").bool()) Ui.rrect(c, x + 1, y + 1, 16, 16, 2, 0x18FFFFFF);
            if (i >= 27 && p.getInventory().getSelectedSlot() == i - 27) Ui.rborder(c, x, y, 18, 18, 3, Ui.ACCENT);
            if (st.isEmpty()) continue;
            c.drawItem(st, x + 1, y + 1);
            c.drawStackOverlay(mc.textRenderer, st, x + 1, y + 1);
        }
        return new int[] {w, h};
    }

    // ---------- Waypoints : mort automatique ----------

    private static boolean wasDead;

    static void waypointTick(MinecraftClient mc) {
        ElpisModule m = get("waypoints");
        boolean dead = mc.player.getHealth() <= 0f;
        if (dead && !wasDead && m != null && m.s("auto_death").bool()) {
            WaypointManager.LIST.removeIf(w -> "Death".equals(w.name) && w.world != null);
            WaypointManager.Waypoint w = WaypointManager.addHere(mc, "Death");
            if (w != null) {
                w.color = 0xFFB0B0B8;
                WaypointManager.write();
            }
        }
        wasDead = dead;
    }

    // ---------- Liste des mods ----------

    static {
        // HUD
        hud("fps", "FPS", "Shows your current frames per second.", Items.PAINTING)
            .text(ModRegistry::fps).textStyle().rated(mc -> mc.getCurrentFps() / 110.0).at(0.008f, 0.012f).on();
        hud("cps", "CPS", "Shows how many clicks per second you make.", Items.LEVER)
            .text(ModRegistry::cps).textStyle().set(Setting.bool("show_right", "Show right clicks", true))
            .at(0.008f, 0.065f).on();
        hud("keystrokes", "Keystrokes", "Shows which movement keys you press.", Items.STONE_BUTTON)
            .draw(ModRegistry::keystrokes).boxScale()
            .set(Setting.bool("real", "Use my real keys (ZQSD...)", true),
                Setting.color("pressed_color", "Pressed color", Ui.ACCENT),
                Setting.color("key_color", "Key color", 0xFF000000),
                Setting.slider("key_alpha", "Key opacity", 0, 100, 5, 55, "%"),
                Setting.color("text_color", "Text color", 0xFFFFFFFF),
                Setting.color("text_on", "Pressed text color", 0xFFFFFFFF),
                Setting.choice("corners", "Corners", 1, "Square", "Soft", "Round"),
                Setting.bool("border", "Border", true),
                Setting.slider("gap", "Space between keys", 0, 6, 1, 2, ""),
                Setting.bool("cps", "Show CPS on the mouse", true),
                Setting.bool("space", "Show space bar", true),
                Setting.bool("mouse", "Show mouse buttons", true))
            .at(0.008f, 0.55f);
        hud("coordinates", "Coordinates", "Shows your position in the world.", Items.COMPASS)
            .text(ModRegistry::coords).textStyle()
            .top(Setting.slider("decimals", "Decimals", 0, 2, 1, 0, ""),
                Setting.choice("lines", "Layout", 0, "One line", "Three lines"),
                Setting.bool("facing", "Show direction", false))
            .at(0.008f, 0.118f).on();
        hud("minimap", "Minimap", "Live map with zoom, real block textures, mobs and waypoints.", Items.FILLED_MAP);
        hud("map_3d", "3D Map", "Big map in 3D: the real blocks around you. Turn, move and zoom.", Items.GRASS_BLOCK);
        hud("armor_status", "Armor Status", "Shows each armor piece and its durability.", Items.IRON_CHESTPLATE)
            .draw(ModRegistry::armor).boxScale()
            .set(Setting.bool("numbers", "Show durability", true),
                Setting.bool("held", "Show held item", false),
                Setting.choice("unit", "Durability as", 0, "Number", "Percent"),
                Setting.bool("auto_color", "Color by durability", true),
                Setting.bool("bar", "Durability bar", true),
                Setting.bool("warn", "Blink when almost broken", true),
                Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 55, "%"),
                Setting.choice("layout", "Layout", 0, "Vertical", "Horizontal"))
            .at(0.93f, 0.40f).on();
        hud("durability_alert", "Durability Alert", "Warns you with a message when gear is almost broken.", Items.ANVIL)
            .text(ModRegistry::durability).textStyle()
            .top(Setting.slider("threshold", "Warn below", 5, 50, 5, 10, "%"), Setting.bool("sound", "Play a sound", true))
            .at(0.38f, 0.16f);
        hud("potion_effects", "Potion Effects", "Lists your active effects and their timers.", Items.POTION)
            .at(0.68f, 0.11f);
        hud("ping", "Ping", "Shows your latency to the server.", Items.PRISMARINE_SHARD)
            .text(ModRegistry::ping).textStyle().rated(ModRegistry::pingRate).at(0.008f, 0.17f);
        hud("party_widget", "Team View", "Shows the players of your team: head, health and distance.", Items.CAKE);
        hud("toggle_sprint", "Toggle Sprint", "Sprint automatically while you walk forward.", Items.SUGAR)
            .tick(mc -> {
                if (mc.currentScreen == null && mc.options.forwardKey.isPressed()) mc.options.sprintKey.setPressed(true);
            })
            .onDisable(mc -> mc.options.sprintKey.setPressed(false))
            .text(mc -> mc.player.isSprinting() ? "Sprinting [Toggled]" : "").textStyle()
            .at(0.008f, 0.93f).on();
        hud("scoreboard", "Scoreboard", "Customize the sidebar scoreboard.", Items.OAK_SIGN);
        hud("action_bar", "Action Bar", "Move and style the action bar text.", Items.NAME_TAG);
        hud("player_list", "Player List", "Shows the players around you.", Items.PLAYER_HEAD);
        hud("item_counter", "Item Counter", "Counts the item in your hand across your inventory.", Items.CHEST)
            .text(ModRegistry::itemCount).textStyle().icon(mc -> mc.player.getMainHandStack()).at(0.43f, 0.82f);
        hud("clock", "Clock", "Shows the real time.", Items.CLOCK)
            .text(ModRegistry::clock).textStyle()
            .top(Setting.bool("date", "Show the date", false), Setting.bool("h24", "24-hour clock", true), Setting.bool("seconds", "Show seconds", true))
            .at(0.008f, 0.225f);
        hud("day_counter", "Day Counter", "Shows the current in-game day.", Items.WHITE_BED)
            .text(mc -> {
                long day = mc.world.getTimeOfDay() / 24000L;
                String[] moons = {"Full moon", "Waning gibbous", "Last quarter", "Waning crescent", "New moon", "Waxing crescent", "First quarter", "Waxing gibbous"};
                return "Day " + day + (get("day_counter").s("moon").bool() ? "\nMoon: " + moons[(int) (day % 8)] : "");
            }).textStyle().top(Setting.bool("moon", "Show moon phase", false)).at(0.008f, 0.28f);
        hud("compass", "Compass", "Shows the direction you are facing.", Items.COMPASS)
            .at(0.008f, 0.335f);
        hud("biome", "Biome", "Shows the biome you are standing in.", Items.GRASS_BLOCK)
            .text(mc -> "Biome: " + biome(mc, mc.player.getBlockPos())).textStyle().at(0.008f, 0.39f);
        hud("speed", "Speed", "Shows your speed in blocks per second.", Items.FEATHER)
            .text(ModRegistry::speed).textStyle()
            .top(Setting.choice("unit", "Unit", 0, "Blocks/s", "km/h"))
            .at(0.008f, 0.445f);
        hud("memory", "Memory Usage", "Shows how much RAM Minecraft uses.", Items.REDSTONE)
            .text(ModRegistry::memory).textStyle()
            .rated(mc -> 1.25 - (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (double) Runtime.getRuntime().maxMemory())
            .top(Setting.bool("percent", "Show percentage", false))
            .at(0.80f, 0.93f).on();
        hud("server_ip", "Server IP", "Shows the server you are connected to.", Items.ENDER_EYE)
            .text(mc -> {
                ElpisModule m = get("server_ip");
                if (mc.getCurrentServerEntry() == null) return m.s("solo").bool() ? "Singleplayer" : "";
                String count = m.s("count").bool() && mc.getNetworkHandler() != null ? "\nPlayers: " + mc.getNetworkHandler().getPlayerList().size() : "";
                return "Server: " + hide(mc.getCurrentServerEntry().address, "ip") + count;
            }).textStyle().top(Setting.bool("solo", "Show in singleplayer", true), Setting.bool("count", "Show player count", false)).at(0.62f, 0.012f).on();
        hud("combo_counter", "Combo Counter", "Counts your consecutive hits.", Items.BLAZE_ROD);
        hud("reach_display", "Reach Display", "Shows the distance of your last hit.", Items.ARROW);
        hud("saturation", "Saturation", "Shows your hidden saturation level.", Items.COOKED_BEEF)
            .text(mc -> String.format("Saturation: %.1f", mc.player.getHungerManager().getSaturationLevel()))
            .textStyle().rated(mc -> mc.player.getHungerManager().getSaturationLevel() / 12.0).at(0.008f, 0.50f);
        hud("light_level", "Light Level", "Shows the light level where you stand.", Items.TORCH)
            .text(mc -> "Light: " + mc.world.getLightLevel(net.minecraft.world.LightType.BLOCK, mc.player.getBlockPos())
                    + (spawn(mc) ? "  mobs can spawn" : "")).textStyle()
            .rated(mc -> spawn(mc) ? 0.0 : 1.0).at(0.33f, 0.335f);
        hud("inventory_preview", "Inventory Preview", "Shows your inventory on the HUD.", Items.BARREL)
            .draw(ModRegistry::inventory).boxScale()
            .set(Setting.bool("hotbar", "Show the hotbar", false), Setting.bool("hide_empty", "Hide when empty", false),
                Setting.bool("slots", "Show slots", true), Setting.bool("bg", "Background", true), Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 55, "%"))
            .at(0.70f, 0.75f);
        hud("playtime", "Playtime", "Shows how long you have been playing.", Items.HOPPER)
            .text(mc -> {
                long s = (System.currentTimeMillis() - START) / 1000;
                String t = String.format("Playtime: %d:%02d", s / 3600, (s / 60) % 60);
                return get("playtime").s("seconds").bool() ? t + String.format(":%02d", s % 60) : t;
            }).textStyle().top(Setting.bool("seconds", "Show seconds", false)).at(0.33f, 0.72f);

        // Gameplay
        game("streamer_mode", "Streamer Mode", "Replaces your coordinates and server IP with 'hidden'.", Items.BARRIER)
            .tick(mc -> { }).set(Setting.bool("coords", "Hide coordinates", true), Setting.bool("ip", "Hide server IP", true));
        game("zoom", "Zoom", "Hold the zoom key to look far away.", Items.SPYGLASS)
            .tick(mc -> { })
            .set(Setting.key("key", "Zoom key", GLFW.GLFW_KEY_C),
                Setting.slider("level", "Zoom level", 2, 10, 0.5, 4, "x"),
                Setting.bool("scroll", "Scroll to zoom more", true),
                Setting.bool("smooth", "Smooth zoom", true),
                Setting.bool("slow_mouse", "Slower mouse while zooming", true));
        game("waypoints", "Waypoints", "Save places and see them on your screen.", Items.MAP)
            .tick(ModRegistry::waypointTick)
            .set(Setting.bool("names", "Show names", true),
                Setting.bool("distance", "Show distance", true),
                Setting.bool("arrows", "Arrows on screen edge", true),
                Setting.slider("size", "Marker size", 1, 5, 1, 2, ""),
                Setting.slider("max_dist", "Max distance (0 = no limit)", 0, 5000, 50, 0, "m"),
                Setting.bool("auto_death", "Waypoint where you die", true))
            .on();
        game("auto_gg", "Auto GG", "Says GG automatically at the end of a game.", Items.GOLDEN_APPLE);
        game("emotes", "Emotes", "Hold the key, aim with the mouse, release to dance.", Items.CHERRY_SAPLING)
            .tick(mc -> { })
            .set(Setting.key("wheel", "Emote wheel", GLFW.GLFW_KEY_B),
                Setting.choice("camera", "Camera", 0, "From the front", "From behind", "Do not change"),
                Setting.bool("particles", "Particles", true))
            .on();
        game("freelook", "Freelook", "Look around without turning your character.", Items.ENDER_EYE);
        game("chat_macros", "Chat Macros", "Send saved messages with one key.", Items.WRITABLE_BOOK);
        game("quick_screenshot", "Quick Screenshot", "Take a screenshot with a single key.", Items.PAINTING);
        game("nick_hider", "Nick Hider", "Hides your name in chat and tab.", Items.NAME_TAG);
        game("death_coords", "Death Coordinates", "Shows where you died.", Items.SKELETON_SKULL);
        game("auto_reconnect", "Auto Reconnect", "Reconnects after being kicked.", Items.LEAD);
        game("raw_input", "Raw Input", "Uses raw mouse input, no acceleration.", Items.REPEATER);
        game("hotbar_lock", "Hotbar Lock", "Locks hotbar slots against accidental scrolling.", Items.IRON_BARS);
        game("command_aliases", "Command Aliases", "Create short names for long commands.", Items.COMMAND_BLOCK);
        game("mention_highlight", "Mention Highlight", "Highlights chat messages that mention you.", Items.BELL);
        game("pickup_log", "Item Pickup Log", "Lists the items you just picked up.", Items.HOPPER);

        // Visual
        vis("fov", "FOV", "Pushes your field of view past the vanilla limit.", Items.SPYGLASS);
        vis("hitboxes", "Hitboxes", "Draws the hitbox of entities.", Items.ITEM_FRAME);
        vis("fullbright", "Fullbright", "Boosts your gamma so caves are bright.", Items.GLOWSTONE)
            .tick(mc -> {
                ClientPlayerEntity p = mc.player;
                if (mc.world.getLightLevel(p.getBlockPos()) > get("fullbright").s("under").intValue()) {
                    StatusEffectInstance on = p.getStatusEffect(StatusEffects.NIGHT_VISION);
                    if (on != null && !on.shouldShowIcon()) p.removeStatusEffect(StatusEffects.NIGHT_VISION);
                    return;
                }
                StatusEffectInstance cur = p.getStatusEffect(StatusEffects.NIGHT_VISION);
                if (cur == null || cur.getDuration() < 300) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 1000, 0, false, false, false));
                }
            })
            .onDisable(mc -> {
                if (mc.player != null && mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                    mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                }
            }).set(Setting.slider("under", "Only when light is under (15 = always)", 0, 15, 1, 15, ""));
        vis("low_fire", "Low Fire", "Lowers the fire overlay on your screen.", Items.CAMPFIRE);
        vis("damage_tint", "Damage Tint", "Changes the red flash when you get hit.", Items.REDSTONE);
        vis("hurt_cam", "Hurt Cam", "Reduces the camera shake on damage.", Items.TOTEM_OF_UNDYING);
        vis("clear_water", "Clear Water", "Makes water clearer underwater.", Items.WATER_BUCKET);
        vis("block_outline", "Block Outline", "Customize the block selection outline.", Items.GLASS);
        vis("crosshair", "Custom Crosshair", "Pick your own crosshair style.", Items.SPECTRAL_ARROW);
        vis("old_animations", "Old Animations", "Brings back 1.8 style animations.", Items.GOLDEN_SWORD);
        vis("item_physics", "Item Physics", "Dropped items lie flat on the ground.", Items.DROPPER);
        vis("hand_position", "Hand Position", "Move your hand and held item.", Items.STICK);
        vis("time_changer", "Time Changer", "Force the time of day on your screen.", Items.CLOCK);
        vis("weather_changer", "Weather Changer", "Force clear, rain or snow visually.", Items.SNOWBALL);
        vis("chunk_borders", "Chunk Borders", "Shows chunk borders around you.", Items.GRASS_BLOCK);
        vis("clouds", "Clouds", "Customize cloud height and color.", Items.WHITE_WOOL);
        vis("sky_color", "Sky Color", "Tint the sky.", Items.BLUE_DYE);
        vis("fog_remover", "Fog Remover", "Removes the distance fog.", Items.COBWEB);
        vis("swing_speed", "Swing Speed", "Change the speed of your hand swing.", Items.FISHING_ROD);
        vis("item_glow", "Item Glow", "Adds a glow to enchanted items.", Items.ENCHANTED_BOOK);
        vis("armor_hide", "Armor Hide", "Hides armor on players.", Items.LEATHER_HELMET);
        vis("health_color", "Health Color", "Change the color of your hearts.", Items.RED_DYE);
        vis("hit_color", "Hit Color", "Change the color of the hit flash.", Items.ORANGE_DYE);
        vis("totem_animation", "Totem Animation", "Shrink the totem pop animation.", Items.TOTEM_OF_UNDYING);
        vis("screen_shake", "Screen Shake", "Turn off screen shake.", Items.SLIME_BLOCK);
        vis("menu_blur", "Menu Blur", "Control the blur behind menus.", Items.LIGHT_BLUE_STAINED_GLASS);
        vis("scoreboard_style", "Scoreboard Style", "Restyle the scoreboard.", Items.PAPER);
        vis("nametag_style", "Nametag Style", "Restyle player nametags.", Items.NAME_TAG);
        vis("particles", "Particles", "Multiply or reduce particles.", Items.FIREWORK_STAR);
        vis("smooth_zoom", "Smooth Zoom", "Smooth animation for the zoom.", Items.SPYGLASS);
        vis("shield_style", "Shield Style", "Lower the shield on screen.", Items.SHIELD);
        vis("pumpkin_overlay", "Pumpkin Overlay", "Removes the pumpkin screen overlay.", Items.CARVED_PUMPKIN);
        vis("hide_vignette", "Hide Vignette", "Removes the dark screen corners.", Items.BLACK_DYE);
        vis("tab_style", "Tab Style", "Restyle the player list.", Items.PLAYER_HEAD);
    }

    /** Aucune lampe, et pas de soleil : les monstres peuvent apparaitre ici. */
    private static boolean spawn(MinecraftClient mc) {
        var at = mc.player.getBlockPos();
        long time = mc.world.getTimeOfDay() % 24000;
        return mc.world.getLightLevel(net.minecraft.world.LightType.BLOCK, at) == 0
                && (time > 13000 && time < 23000 || mc.world.getLightLevel(net.minecraft.world.LightType.SKY, at) < 8);
    }
}

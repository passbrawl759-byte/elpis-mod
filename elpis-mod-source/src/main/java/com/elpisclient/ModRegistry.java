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

    private static ElpisModule hud(String id, String name, String desc, Item icon) {
        return add(ModCategory.HUD, id, name, desc, icon);
    }

    private static ElpisModule game(String id, String name, String desc, Item icon) {
        return add(ModCategory.GAMEPLAY, id, name, desc, icon);
    }

    private static ElpisModule vis(String id, String name, String desc, Item icon) {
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

    private static String hide(String s) {
        return isOn("streamer_mode") ? "hidden" : s;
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
        return "XYZ: " + hide(t);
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

    static String potions(MinecraftClient mc) {
        StringBuilder sb = new StringBuilder();
        for (StatusEffectInstance e : mc.player.getStatusEffects()) {
            if (isOn("fullbright") && e.getEffectType().equals(StatusEffects.NIGHT_VISION)) continue;
            int sec = e.getDuration() / 20;
            String time = e.getDuration() < 0 ? "**" : (sec / 60) + ":" + String.format("%02d", sec % 60);
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.getEffectType().value().getName().getString()).append(' ').append(e.getAmplifier() + 1).append(" - ").append(time);
        }
        return sb.toString();
    }

    static String ping(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null) return "Ping: -";
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        if (e == null) return "Ping: -";
        return "Ping: " + e.getLatency() + " ms";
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

    static String compass(MinecraftClient mc) {
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        int i = Math.round(MathHelper.wrapDegrees(mc.player.getYaw()) % 360 / 45f);
        i = ((i % 8) + 8) % 8;
        // wrapDegrees renvoie -180..180 : 0 = Sud
        return "Facing: " + dirs[i];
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
        String pattern = (h24 ? "HH:mm" : "hh:mm") + (sec ? ":ss" : "") + (h24 ? "" : " a");
        return LocalTime.now().format(DateTimeFormatter.ofPattern(pattern));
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
        int off = 0x90000000;
        int k = 20;
        int g = 2;
        key(c, "W", k + g, 0, k, k, mc.options.forwardKey.isPressed(), on, off);
        key(c, "A", 0, k + g, k, k, mc.options.leftKey.isPressed(), on, off);
        key(c, "S", k + g, k + g, k, k, mc.options.backKey.isPressed(), on, off);
        key(c, "D", 2 * (k + g), k + g, k, k, mc.options.rightKey.isPressed(), on, off);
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
            key(c, "LMB " + CpsTracker.left(), 0, h + g, bw, 16, l, on, off);
            key(c, "RMB " + CpsTracker.right(), bw + g, h + g, bw, 16, r, on, off);
            h += g + 16;
        }
        return new int[] {w, h};
    }

    private static void key(DrawContext c, String label, int x, int y, int w, int h, boolean pressed, int on, int off) {
        Ui.rrect(c, x, y, w, h, 3, pressed ? on : off);
        Ui.rborder(c, x, y, w, h, 3, pressed ? 0x80FFFFFF : 0x30FFFFFF);
        Ui.ctext(c, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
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
        int bw = nums ? 54 : 24;
        int bh = 22;
        int g = 2;
        int x = 0;
        int y = 0;
        int n = 0;
        for (EquipmentSlot slot : slots) {
            ItemStack st = p.getEquippedStack(slot);
            if (st.isEmpty()) continue;
            Ui.rrect(c, x, y, bw, bh, 3, 0x90000000);
            Ui.rborder(c, x, y, bw, bh, 3, 0x30FFFFFF);
            c.drawItem(st, x + 4, y + 3);
            if (st.isDamageable() && st.getMaxDamage() > 0) {
                int max = st.getMaxDamage();
                int left = max - st.getDamage();
                float f = left / (float) max;
                int col = f > 0.5f ? 0xFF55FF55 : (f > 0.25f ? 0xFFFFD84D : 0xFFFF5555);
                if (nums) Ui.text(c, String.valueOf(left), x + 24, y + 7, col);
                c.fill(x + 3, y + bh - 3, x + 3 + Math.round((bw - 6) * f), y + bh - 2, col);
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
        int w = 9 * 18 + 6;
        int h = 3 * 18 + 6;
        if (m.s("bg").bool()) {
            Ui.rrect(c, 0, 0, w, h, 4, Ui.alpha(0x000000, (int) (m.s("bg_alpha").value * 2.55)));
        }
        for (int i = 0; i < 27; i++) {
            ItemStack st = p.getInventory().getStack(9 + i);
            if (st.isEmpty()) continue;
            int x = 3 + (i % 9) * 18;
            int y = 3 + (i / 9) * 18;
            c.drawItem(st, x + 1, y + 1);
            if (st.getCount() > 1) {
                String s = String.valueOf(st.getCount());
                Ui.textShadow(c, s, x + 17 - Ui.tw(s), y + 9, 0xFFFFFFFF);
            }
        }
        return new int[] {w, h};
    }

    // ---------- Zoom ----------

    private static boolean zooming;
    private static int savedFov = 70;

    static void zoomTick(MinecraftClient mc) {
        ElpisModule m = get("zoom");
        if (m == null) return;
        boolean want = mc.currentScreen == null
            && GLFW.glfwGetKey(mc.getWindow().getHandle(), m.s("key").intValue()) == GLFW.GLFW_PRESS;
        int cur = mc.options.getFov().getValue();
        if (want) {
            if (!zooming) {
                zooming = true;
                savedFov = cur;
            }
            int target = Math.max(30, Math.min(110, m.s("fov").intValue()));
            mc.options.getFov().setValue(stepToward(cur, target, m.s("smooth").bool()));
        } else if (zooming) {
            int next = stepToward(cur, savedFov, m.s("smooth").bool());
            mc.options.getFov().setValue(next);
            if (next == savedFov) zooming = false;
        }
    }

    static void zoomReset(MinecraftClient mc) {
        if (zooming) {
            mc.options.getFov().setValue(savedFov);
            zooming = false;
        }
    }

    private static int stepToward(int cur, int target, boolean smooth) {
        int diff = target - cur;
        if (!smooth || Math.abs(diff) <= 2) return target;
        int step = Math.round(diff * 0.45f);
        if (step == 0) step = diff > 0 ? 1 : -1;
        return cur + step;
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
            .text(ModRegistry::fps).textStyle().at(0.008f, 0.012f).on();
        hud("cps", "CPS", "Shows how many clicks per second you make.", Items.LEVER)
            .text(ModRegistry::cps).textStyle().set(Setting.bool("show_right", "Show right clicks", true))
            .at(0.008f, 0.065f).on();
        hud("keystrokes", "Keystrokes", "Shows which movement keys you press.", Items.STONE_BUTTON)
            .draw(ModRegistry::keystrokes).boxScale()
            .set(Setting.color("pressed_color", "Pressed color", Ui.ACCENT),
                Setting.bool("space", "Show space bar", true),
                Setting.bool("mouse", "Show mouse buttons", true))
            .at(0.008f, 0.55f);
        hud("coordinates", "Coordinates", "Shows your position in the world.", Items.COMPASS)
            .text(ModRegistry::coords).textStyle()
            .set(Setting.slider("decimals", "Decimals", 0, 2, 1, 0, ""))
            .at(0.008f, 0.118f).on();
        hud("armor_status", "Armor Status", "Shows each armor piece and its durability.", Items.IRON_CHESTPLATE)
            .draw(ModRegistry::armor).boxScale()
            .set(Setting.bool("numbers", "Show durability", true),
                Setting.bool("held", "Show held item", false),
                Setting.choice("layout", "Layout", 0, "Vertical", "Horizontal"))
            .at(0.93f, 0.40f).on();
        hud("durability_alert", "Durability Alert", "Warns you with a message when gear is almost broken.", Items.ANVIL)
            .text(ModRegistry::durability).textStyle()
            .set(Setting.slider("threshold", "Warn below", 5, 50, 5, 10, "%"))
            .at(0.38f, 0.16f);
        hud("potion_effects", "Potion Effects", "Lists your active effects and their timers.", Items.POTION)
            .text(ModRegistry::potions).textStyle().at(0.86f, 0.012f);
        hud("ping", "Ping", "Shows your latency to the server.", Items.PRISMARINE_SHARD)
            .text(ModRegistry::ping).textStyle().at(0.008f, 0.17f);
        hud("party_widget", "Party Widget", "Shows your party members on screen.", Items.CAKE);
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
            .text(ModRegistry::itemCount).textStyle().at(0.43f, 0.82f);
        hud("clock", "Clock", "Shows the real time.", Items.CLOCK)
            .text(ModRegistry::clock).textStyle()
            .set(Setting.bool("h24", "24-hour clock", true), Setting.bool("seconds", "Show seconds", true))
            .at(0.008f, 0.225f);
        hud("day_counter", "Day Counter", "Shows the current in-game day.", Items.WHITE_BED)
            .text(mc -> "Day " + (mc.world.getTimeOfDay() / 24000L)).textStyle().at(0.008f, 0.28f);
        hud("compass", "Compass", "Shows the direction you are facing.", Items.COMPASS)
            .text(ModRegistry::compass).textStyle().at(0.008f, 0.335f);
        hud("biome", "Biome", "Shows the biome you are standing in.", Items.GRASS_BLOCK)
            .text(mc -> {
                BlockPos pos = mc.player.getBlockPos();
                return "Biome: " + mc.world.getBiome(pos).getKey().map(k -> title(k.getValue().getPath())).orElse("unknown");
            }).textStyle().at(0.008f, 0.39f);
        hud("speed", "Speed", "Shows your speed in blocks per second.", Items.FEATHER)
            .text(ModRegistry::speed).textStyle()
            .set(Setting.choice("unit", "Unit", 0, "Blocks/s", "km/h"))
            .at(0.008f, 0.445f);
        hud("memory", "Memory Usage", "Shows how much RAM Minecraft uses.", Items.REDSTONE)
            .text(ModRegistry::memory).textStyle()
            .set(Setting.bool("percent", "Show percentage", false))
            .at(0.80f, 0.93f).on();
        hud("server_ip", "Server IP", "Shows the server you are connected to.", Items.ENDER_EYE)
            .text(mc -> {
                if (mc.getCurrentServerEntry() == null) return "Singleplayer";
                return "Server: " + hide(mc.getCurrentServerEntry().address);
            }).textStyle().at(0.62f, 0.012f).on();
        hud("combo_counter", "Combo Counter", "Counts your consecutive hits.", Items.BLAZE_ROD);
        hud("reach_display", "Reach Display", "Shows the distance of your last hit.", Items.ARROW);
        hud("saturation", "Saturation", "Shows your hidden saturation level.", Items.COOKED_BEEF)
            .text(mc -> String.format("Saturation: %.1f", mc.player.getHungerManager().getSaturationLevel()))
            .textStyle().at(0.008f, 0.50f);
        hud("light_level", "Light Level", "Shows the light level where you stand.", Items.TORCH)
            .text(mc -> "Light: " + mc.world.getLightLevel(mc.player.getBlockPos())).textStyle().at(0.008f, 0.555f);
        hud("inventory_preview", "Inventory Preview", "Shows your inventory on the HUD.", Items.BARREL)
            .draw(ModRegistry::inventory).boxScale()
            .set(Setting.bool("bg", "Background", true), Setting.slider("bg_alpha", "Background opacity", 0, 100, 5, 55, "%"))
            .at(0.70f, 0.75f);
        hud("playtime", "Playtime", "Shows how long you have been playing.", Items.HOPPER)
            .text(mc -> {
                long s = (System.currentTimeMillis() - START) / 1000;
                return String.format("Playtime: %d:%02d", s / 3600, (s / 60) % 60);
            }).textStyle().at(0.008f, 0.61f);

        // Gameplay
        game("streamer_mode", "Streamer Mode", "Replaces your coordinates and server IP with 'hidden'.", Items.BARRIER)
            .tick(mc -> { });
        game("zoom", "Zoom", "Hold the zoom key to look far away.", Items.SPYGLASS)
            .tick(ModRegistry::zoomTick).onDisable(ModRegistry::zoomReset)
            .set(Setting.key("key", "Zoom key", GLFW.GLFW_KEY_C),
                Setting.slider("fov", "Zoom FOV", 30, 80, 1, 30, ""),
                Setting.bool("smooth", "Smooth zoom", true));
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
                StatusEffectInstance cur = p.getStatusEffect(StatusEffects.NIGHT_VISION);
                if (cur == null || cur.getDuration() < 300) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 1000, 0, false, false, false));
                }
            })
            .onDisable(mc -> {
                if (mc.player != null && mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
                    mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
                }
            });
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
}

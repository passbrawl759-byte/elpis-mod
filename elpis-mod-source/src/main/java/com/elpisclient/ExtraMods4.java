package com.elpisclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.function.Function;

/** Quatrieme lot : widgets HUD et options du jeu (aucun mixin). */
public final class ExtraMods4 {
    private static final ArrayDeque<Integer> fpsSamples = new ArrayDeque<>();
    private static int placed;

    private ExtraMods4() {}

    public static void register() {
        // ---------- Compteurs d'objets ----------
        counter("totem_counter", "Totem Counter", "Totems", Items.TOTEM_OF_UNDYING);
        counter("crystal_counter", "Crystal Counter", "Crystals", Items.END_CRYSTAL);
        counter("obsidian_counter", "Obsidian Counter", "Obsidian", Items.OBSIDIAN);
        counter("anchor_counter", "Anchor Counter", "Anchors", Items.RESPAWN_ANCHOR);
        counter("glowstone_counter", "Glowstone Counter", "Glowstone", Items.GLOWSTONE);
        counter("pearl_counter", "Pearl Counter", "Pearls", Items.ENDER_PEARL);
        counter("gapple_counter", "Golden Apple Counter", "Gapples", Items.GOLDEN_APPLE);
        counter("egapple_counter", "Enchanted Apple Counter", "Enchanted apples", Items.ENCHANTED_GOLDEN_APPLE);
        counter("xp_bottle_counter", "XP Bottle Counter", "XP bottles", Items.EXPERIENCE_BOTTLE);
        counter("arrow_counter", "Arrow Counter", "Arrows", Items.ARROW);
        counter("firework_counter", "Rocket Counter", "Rockets", Items.FIREWORK_ROCKET);
        counter("cobweb_counter", "Cobweb Counter", "Cobwebs", Items.COBWEB);

        // ---------- Joueur ----------
        info("health_display", "Health", "Shows your health as a number.", Items.RED_DYE,
            mc -> String.format(Locale.ROOT, "Health: %.1f / %.0f", mc.player.getHealth() + mc.player.getAbsorptionAmount(), mc.player.getMaxHealth()));
        info("hunger_display", "Hunger", "Shows your food level.", Items.BREAD,
            mc -> "Food: " + mc.player.getHungerManager().getFoodLevel() + " / 20");
        info("armor_points", "Armor Points", "Shows your armor value.", Items.DIAMOND_CHESTPLATE,
            mc -> "Armor: " + mc.player.getArmor());
        info("xp_display", "XP Level", "Shows your level and progress.", Items.EXPERIENCE_BOTTLE,
            mc -> "Level " + mc.player.experienceLevel + " (" + (int) (mc.player.experienceProgress * 100) + "%)");
        info("air_display", "Air Timer", "Shows your air while underwater.", Items.PUFFERFISH,
            mc -> mc.player.getAir() < mc.player.getMaxAir() ? "Air: " + Math.max(0, mc.player.getAir() / 20) + "s" : "");
        info("attack_cooldown", "Attack Cooldown", "Shows how charged your attack is.", Items.IRON_SWORD,
            mc -> "Attack: " + (int) (mc.player.getAttackCooldownProgress(0f) * 100) + "%");
        info("held_durability", "Held Durability", "Durability of the item in your hand.", Items.IRON_PICKAXE,
            mc -> durability("Held", mc.player.getMainHandStack()));
        info("offhand_item", "Offhand", "Shows what is in your other hand.", Items.SHIELD, mc -> {
            ItemStack st = mc.player.getOffHandStack();
            return st.isEmpty() ? "" : "Offhand: " + st.getName().getString() + " x" + st.getCount();
        });
        info("elytra_durability", "Elytra Durability", "Durability of your elytra.", Items.ELYTRA, mc -> {
            ItemStack st = mc.player.getEquippedStack(EquipmentSlot.CHEST);
            return st.isOf(Items.ELYTRA) ? durability("Elytra", st) : "";
        });
        info("free_slots", "Free Slots", "Counts your empty inventory slots.", Items.CHEST, mc -> {
            int n = 0;
            for (int i = 0; i < 36; i++) {
                if (mc.player.getInventory().getStack(i).isEmpty()) n++;
            }
            return "Free slots: " + n;
        });

        // ---------- Position et mouvement ----------
        info("rotation", "Yaw / Pitch", "Shows where you are looking, in degrees.", Items.COMPASS,
            mc -> String.format(Locale.ROOT, "Yaw: %.1f  Pitch: %.1f", wrap(mc.player.getYaw()), mc.player.getPitch()));
        info("axis", "Axis", "Shows which axis you are walking along.", Items.RAIL, mc -> {
            String[] axes = {"+Z", "-X", "-Z", "+X"};
            return "Axis: " + axes[Math.floorMod(Math.round(mc.player.getYaw() / 90f), 4)];
        });
        info("chunk_position", "Chunk Position", "Shows your chunk and position inside it.", Items.GRASS_BLOCK, mc -> {
            int x = mc.player.getBlockX();
            int z = mc.player.getBlockZ();
            return hidden("Chunk: " + (x >> 4) + ", " + (z >> 4) + " [" + (x & 15) + ", " + (z & 15) + "]");
        });
        info("nether_coords", "Nether Coordinates", "Converts coordinates for the other dimension.", Items.NETHERRACK, mc -> {
            boolean nether = dimension(mc).equals("the_nether");
            double f = nether ? 8.0 : 0.125;
            int x = (int) Math.floor(mc.player.getX() * f);
            int z = (int) Math.floor(mc.player.getZ() * f);
            return hidden((nether ? "Overworld: " : "Nether: ") + x + ", " + z);
        });
        info("vertical_speed", "Vertical Speed", "Shows how fast you go up or down.", Items.LADDER,
            mc -> String.format(Locale.ROOT, "Vertical: %.1f b/s", mc.player.getVelocity().y * 20.0));
        info("fall_distance", "Fall Distance", "Shows how far you are falling.", Items.FEATHER,
            mc -> mc.player.fallDistance > 1 ? String.format(Locale.ROOT, "Fall: %.1f", (double) mc.player.fallDistance) : "");

        // ---------- Cible ----------
        info("target_info", "Target Info", "Name and health of what you aim at.", Items.TARGET, mc -> {
            if (!(mc.crosshairTarget instanceof EntityHitResult hit)) return "";
            Entity e = hit.getEntity();
            String t = e.getName().getString();
            if (e instanceof LivingEntity l) {
                t += String.format(Locale.ROOT, "\n%.1f / %.0f HP", l.getHealth(), l.getMaxHealth());
            }
            return t;
        });
        info("block_info", "Block Info", "Name of the block you aim at.", Items.STONE, mc -> {
            if (!(mc.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return "";
            return mc.world.getBlockState(hit.getBlockPos()).getBlock().getName().getString();
        });

        // ---------- Monde ----------
        info("dimension_display", "Dimension", "Shows the current dimension.", Items.END_PORTAL_FRAME,
            mc -> "Dimension: " + dimension(mc).replace("the_", "").replace('_', ' '));
        info("game_time", "Game Time", "Shows the in-game time of day.", Items.DAYLIGHT_DETECTOR, mc -> {
            long t = (mc.world.getTimeOfDay() + 6000L) % 24000L;
            return String.format(Locale.ROOT, "Time: %02d:%02d", t / 1000, (t % 1000) * 60 / 1000);
        });
        info("weather_display", "Weather", "Shows the current weather.", Items.WATER_BUCKET,
            mc -> "Weather: " + (mc.world.isThundering() ? "Thunder" : mc.world.isRaining() ? "Rain" : "Clear"));
        info("entity_count", "Entity Count", "Counts loaded entities.", Items.ARMOR_STAND, mc -> {
            int n = 0;
            for (Entity e : mc.world.getEntities()) n++;
            return "Entities: " + n;
        });
        info("online_players", "Online Players", "Counts players on the server.", Items.PLAYER_HEAD,
            mc -> mc.getNetworkHandler() == null ? "" : "Online: " + mc.getNetworkHandler().getPlayerList().size());
        info("date_display", "Date", "Shows today's date.", Items.PAPER,
            mc -> LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));

        // ---------- Performances ----------
        info("frame_time", "Frame Time", "Average time per frame.", Items.REPEATER,
            mc -> String.format(Locale.ROOT, "Frame: %.1f ms", 1000.0 / Math.max(1, mc.getCurrentFps())));
        info("fps_stats", "FPS Min / Avg", "Lowest and average FPS over 10 seconds.", Items.REDSTONE_TORCH, mc -> {
            if (fpsSamples.isEmpty()) return "";
            int min = Integer.MAX_VALUE;
            long sum = 0;
            for (int f : fpsSamples) {
                min = Math.min(min, f);
                sum += f;
            }
            return "Min: " + min + "  Avg: " + (sum / fpsSamples.size());
        });
        ModRegistry.get("fps_stats").tick(mc -> {
            fpsSamples.add(mc.getCurrentFps());
            while (fpsSamples.size() > 200) fpsSamples.poll();
        }).onDisable(mc -> fpsSamples.clear());

        // ---------- Gameplay ----------
        ModRegistry.game("auto_respawn", "Auto Respawn", "Respawns you right after you die.", Items.RED_BED)
            .tick(mc -> {
                if (!mc.player.isAlive() && mc.player.deathTime == 20) mc.player.requestRespawn();
            });
        gameOption("toggle_sneak", "Toggle Sneak", "Press once to sneak, again to stop.", Items.LEATHER_BOOTS,
            mc -> mc.options.getSneakToggled(), m -> true);
        gameOption("no_auto_jump", "No Auto Jump", "Turns auto jump off.", Items.RABBIT_FOOT,
            mc -> mc.options.getAutoJump(), m -> false);
        gameOption("subtitles", "Subtitles", "Shows where sounds come from.", Items.NOTE_BLOCK,
            mc -> mc.options.getShowSubtitles(), m -> true);

        // ---------- Visuel et performances ----------
        visualOption("no_view_bobbing", "No View Bobbing", "Stops the camera from bouncing.", Items.IRON_BOOTS,
            mc -> mc.options.getBobView(), m -> false);
        visualOption("no_entity_shadows", "No Entity Shadows", "Removes shadows under entities.", Items.BLACK_WOOL,
            mc -> mc.options.getEntityShadows(), m -> false);
        visualOption("no_darkness", "No Darkness Pulse", "Removes the darkness effect pulse.", Items.SCULK,
            mc -> mc.options.getDarknessEffectScale(), m -> 0.0);
        visualOption("static_fov", "Static FOV", "FOV no longer changes with speed.", Items.SUGAR,
            mc -> mc.options.getFovEffectScale(), m -> 0.0);
        visualOption("no_lightning_flash", "No Lightning Flash", "Hides bright lightning flashes.", Items.LIGHTNING_ROD,
            mc -> mc.options.getHideLightningFlashes(), m -> true);
        visualOption("no_glint", "No Enchant Glint", "Removes the enchantment shine.", Items.ENCHANTED_BOOK,
            mc -> mc.options.getGlintStrength(), m -> 0.0);
        visualOption("flat_lighting", "Flat Lighting", "Turns smooth lighting off for more FPS.", Items.TORCH,
            mc -> mc.options.getAo(), m -> false);
        visualOption("vsync_off", "No VSync", "Unlocks your frame rate.", Items.CLOCK,
            mc -> mc.options.getEnableVsync(), m -> false);
    }

    /** Widget de texte, eteint par defaut, range en colonnes pour eviter les superpositions. */
    private static void info(String id, String name, String desc, Item icon, Function<MinecraftClient, String> text) {
        float x = 0.16f + 0.17f * (placed / 14);
        float y = 0.012f + 0.055f * (placed % 14);
        placed++;
        ModRegistry.hud(id, name, desc, icon).text(text).textStyle().at(x, y);
    }

    private static void counter(String id, String name, String label, Item item) {
        info(id, name, "Counts your " + label.toLowerCase(Locale.ROOT) + ".", item, mc -> {
            int n = 0;
            for (int i = 0; i < mc.player.getInventory().size(); i++) {
                ItemStack st = mc.player.getInventory().getStack(i);
                if (st.isOf(item)) n += st.getCount();
            }
            return label + ": " + n;
        });
    }

    private static <T> void gameOption(String id, String name, String desc, Item icon,
            ExtraMods.OptionGetter<T> option, ExtraMods.ValueGetter<T> value) {
        ModRegistry.game(id, name, desc, icon);
        ExtraMods.option(id, option, value);
    }

    private static <T> void visualOption(String id, String name, String desc, Item icon,
            ExtraMods.OptionGetter<T> option, ExtraMods.ValueGetter<T> value) {
        ModRegistry.vis(id, name, desc, icon);
        ExtraMods.option(id, option, value);
    }

    private static String durability(String label, ItemStack st) {
        if (!st.isDamageable()) return "";
        return label + ": " + (st.getMaxDamage() - st.getDamage()) + " / " + st.getMaxDamage();
    }

    private static String dimension(MinecraftClient mc) {
        return mc.world.getRegistryKey().getValue().getPath();
    }

    private static String hidden(String s) {
        return ModRegistry.isOn("streamer_mode") ? "hidden" : s;
    }

    private static float wrap(float yaw) {
        float y = yaw % 360f;
        if (y >= 180f) y -= 360f;
        if (y < -180f) y += 360f;
        return y;
    }
}

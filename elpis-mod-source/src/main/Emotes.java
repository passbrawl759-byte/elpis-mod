package com.elpisclient;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.random.Random;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Emotes : catalogue, qui danse en ce moment, camera, et roue du joueur. Tout se passe sur le thread du jeu. */
public final class Emotes {
    /** Le personnage de la garde-robe : aucun vrai joueur n'a cet identifiant. */
    static final int PREVIEW = Integer.MIN_VALUE + 7;
    static final int SLOTS = 8, PAGES = 4;
    private static final long FADE = 160_000_000L;
    private static final String[] START = {
            "e_twerk", "e_dab", "e_floss", "e_wave", "e_orange", "e_moonwalk", "e_robot", "e_elpis_groove",
            "e_cherry_blossom", "e_backflip", "e_disco", "e_headbang", "e_clap", "e_bow", "e_facepalm", "e_laugh",
            "e_sit", "e_sit_cross", "e_meditate", "e_kneel", "e_lie_back", "e_sleep", "e_guitar", "e_drums",
            "", "", "", "", "", "", "", ""};

    private static final class Play {
        final Emote emote;
        final long start;
        long stop;   // 0 tant que l'emote continue
        Play before; // l'emote d'avant, le temps du fondu
        double x = Double.NaN, y, z;

        Play(Emote emote, long start) {
            this.emote = emote;
            this.start = start;
        }

        float seconds(long now) {
            return Math.max(0, now - start) / 1e9f;
        }
    }

    static final Map<String, Emote> ALL = new LinkedHashMap<>();
    private static final Map<String, Play> plays = new HashMap<>(); // pseudo en minuscules
    private static final String[] wheel = START.clone();
    private static Play preview;
    private static Perspective before;
    private static int ticks;

    private Emotes() {}

    static void start() {
        try (Reader r = new InputStreamReader(Emotes.class.getResourceAsStream("/assets/elpis/emotes.json"), StandardCharsets.UTF_8)) {
            for (JsonElement e : JsonParser.parseReader(r).getAsJsonObject().getAsJsonArray("emotes")) {
                Emote emote = new Emote(e.getAsJsonObject());
                ALL.put(emote.id, emote);
            }
        } catch (Exception e) {
            throw new IllegalStateException("emotes.json", e);
        }
        loadWheel();
        EmoteLink.start();
    }

    // ---------- Roue ----------

    private static Path file() {
        return ElpisConfig.dir().resolve("emotes.json");
    }

    private static void loadWheel() {
        if (!Files.exists(file())) return;
        try {
            JsonArray list = JsonParser.parseString(Files.readString(file())).getAsJsonObject().getAsJsonArray("wheel");
            for (int i = 0; i < wheel.length && i < list.size(); i++) {
                String id = list.get(i).getAsString();
                wheel[i] = ALL.containsKey(id) ? id : "";
            }
        } catch (Exception e) { // fichier abime : la roue de depart reste en place
            System.err.println("[Elpis] Roue d'emotes illisible : " + e);
        }
    }

    static Emote slot(int i) {
        return ALL.get(wheel[i]);
    }

    static void slot(int i, Emote emote) {
        wheel[i] = emote == null ? "" : emote.id;
        saveWheel();
    }

    static void swap(int a, int b) {
        String id = wheel[a];
        wheel[a] = wheel[b];
        wheel[b] = id;
        saveWheel();
    }

    static void resetWheel() {
        System.arraycopy(START, 0, wheel, 0, wheel.length);
        saveWheel();
    }

    private static void saveWheel() {
        try {
            Files.writeString(file(), ElpisConfig.GSON.toJson(Map.of("wheel", Arrays.asList(wheel))));
        } catch (Exception e) {
            System.err.println("[Elpis] Roue d'emotes non enregistree : " + e);
        }
    }

    // ---------- Danser ----------

    private static String me() {
        return MinecraftClient.getInstance().getSession().getUsername().toLowerCase(Locale.ROOT);
    }

    static boolean dancing() {
        Play p = plays.get(me());
        return p != null && p.stop == 0;
    }

    /** Le joueur lance une emote. */
    static void play(Emote emote) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !canDance(mc.player) || !Shop.owns(emote)) return;
        begin(me(), emote, 0);
        EmoteLink.send(emote.id);
        int view = ModRegistry.get("emotes").s("camera").intValue();
        if (view == 2 || ExtraMods3.freelook) return;
        // La camera tourne autour du danseur sans le faire tourner, comme le mod Freelook
        before = mc.options.getPerspective();
        mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        ExtraMods3.yaw = mc.player.getYaw() + (view == 0 ? 180 : 0);
        ExtraMods3.pitch = 12;
        ExtraMods3.freelook = true;
    }

    static void stop() {
        if (!dancing()) return;
        end(me());
        EmoteLink.send(null);
    }

    static void begin(String name, Emote emote, long agoMs) {
        Play p = new Play(emote, System.nanoTime() - agoMs * 1_000_000), old = plays.put(name, p);
        if (old == null) return;
        old.before = null;
        p.before = old;
    }

    static void end(String name) {
        Play p = plays.get(name);
        if (p != null && p.stop == 0) p.stop = System.nanoTime();
    }

    static void clearOthers() {
        String me = me();
        plays.keySet().removeIf(name -> !name.equals(me));
    }

    /** L'emote essayee dans la garde-robe, ou null. */
    static void preview(Emote emote) {
        preview = emote == null ? null : new Play(emote, System.nanoTime());
    }

    private static boolean canDance(ClientPlayerEntity p) {
        return p.isAlive() && !p.isSpectator() && !p.hasVehicle() && !p.isGliding() && !p.isSleeping() && !p.isSwimming();
    }

    static void tick(MinecraftClient mc) {
        ElpisModule mod = ModRegistry.get("emotes");
        if (mc.world == null || mc.player == null) {
            plays.clear();
            camera(mc);
            return;
        }
        int key = mod.s("wheel").intValue();
        if (mod.enabled && ExtraMods.pressed(mc, key)) mc.setScreen(new EmoteWheelScreen(key));

        GameOptions o = mc.options;
        if (dancing() && (!canDance(mc.player) || mc.player.hurtTime > 0 || o.forwardKey.isPressed() || o.backKey.isPressed()
                || o.leftKey.isPressed() || o.rightKey.isPressed() || o.jumpKey.isPressed() || o.sneakKey.isPressed()
                || o.attackKey.isPressed())) stop();

        ticks++;
        long now = System.nanoTime();
        if (!plays.isEmpty()) for (AbstractClientPlayerEntity player : mc.world.getPlayers()) {
            Play p = plays.get(player.getGameProfile().name().toLowerCase(Locale.ROOT));
            if (p == null || p.stop != 0) continue;
            if (Double.isNaN(p.x)) {
                p.x = player.getX();
                p.y = player.getY();
                p.z = player.getZ();
            } else if (player.squaredDistanceTo(p.x, p.y, p.z) > 1) { // il marche : son emote est finie, meme sans message
                if (player == mc.player) stop();
                else p.stop = now;
            }
            if (p.emote.fx != null && ticks % 4 == 0 && mod.s("particles").bool() && !player.isInvisible()) particle(mc, player, p.emote.fx);
        }
        List<String> done = new ArrayList<>();
        plays.forEach((name, p) -> {
            if (p.emote.once && p.stop == 0 && p.seconds(now) >= p.emote.len) p.stop = now;
            if (p.stop != 0 && now - p.stop > FADE) done.add(name);
        });
        done.forEach(plays::remove);
        camera(mc);
    }

    /** Rend la vue du joueur des que son emote est finie. */
    private static void camera(MinecraftClient mc) {
        if (before == null || dancing()) return;
        mc.options.setPerspective(before);
        before = null;
        ExtraMods3.freelook = false;
    }

    static boolean holdsCamera() {
        return before != null;
    }

    private static void particle(MinecraftClient mc, PlayerEntity p, String fx) {
        ParticleEffect kind = switch (fx) {
            case "heart" -> ParticleTypes.HEART;
            case "note" -> ParticleTypes.NOTE;
            case "flame" -> ParticleTypes.FLAME;
            case "cloud" -> ParticleTypes.CLOUD;
            case "glow" -> ParticleTypes.END_ROD;
            case "bubble" -> ParticleTypes.BUBBLE_POP;
            case "splash" -> ParticleTypes.SPLASH;
            case "soul" -> ParticleTypes.SOUL;
            case "spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "happy" -> ParticleTypes.HAPPY_VILLAGER;
            case "crit" -> ParticleTypes.CRIT;
            case "angry" -> ParticleTypes.ANGRY_VILLAGER;
            case "snow" -> ParticleTypes.SNOWFLAKE;
            case "witch" -> ParticleTypes.WITCH;
            case "firework" -> ParticleTypes.FIREWORK;
            case "sweep" -> ParticleTypes.SWEEP_ATTACK;
            default -> ParticleTypes.CHERRY_LEAVES;
        };
        Random r = mc.world.random;
        double angle = r.nextDouble() * Math.PI * 2, low = fx.equals("cloud") || fx.equals("flame") ? 0.1 : 0.7;
        mc.world.addParticleClient(kind, p.getX() + Math.cos(angle) * 0.7, p.getY() + low + r.nextDouble() * 1.4,
                p.getZ() + Math.sin(angle) * 0.7, fx.equals("note") ? r.nextDouble() : 0, 0.02, 0);
    }

    // ---------- Rendu ----------

    /** Appele par EmoteMixin apres les animations de Minecraft. */
    public static void pose(PlayerEntityModel model, int entityId) {
        long now = System.nanoTime();
        if (entityId == PREVIEW) {
            if (preview != null) preview.emote.apply(model, preview.emote.demo(preview.seconds(now)), Math.min(1f, (now - preview.start) / (float) FADE));
            return;
        }
        if (plays.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || !(mc.world.getEntityById(entityId) instanceof PlayerEntity player)) return;
        Play p = plays.get(player.getGameProfile().name().toLowerCase(Locale.ROOT));
        if (p == null || player != mc.player && !ModRegistry.isOn("emotes")) return;
        float in = Math.min(1f, (now - p.start) / (float) FADE);
        if (p.before != null && in < 1f) p.before.emote.apply(model, p.before.seconds(now), weight(p.before, now));
        p.emote.apply(model, p.seconds(now), in * weight(p, now));
    }

    private static float weight(Play p, long now) {
        return p.stop == 0 ? 1f : Math.max(0f, 1f - (now - p.stop) / (float) FADE);
    }

    static void received(JsonObject m) {
        if (!m.get("t").getAsString().equals("emotes")) {
            show(m, 0);
            return;
        }
        clearOthers();
        for (JsonElement e : m.getAsJsonArray("list")) show(e.getAsJsonObject(), e.getAsJsonObject().get("ago").getAsLong());
    }

    private static void show(JsonObject m, long ago) {
        String name = m.get("name").getAsString();
        if (name.equals(me())) return;
        Emote emote = m.get("id").isJsonNull() ? null : ALL.get(m.get("id").getAsString()); // emote d'une version plus recente : ignoree
        if (emote == null) end(name);
        else begin(name, emote, ago);
    }
}

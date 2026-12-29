package com.elpisclient;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ElpisConfig {
    public static int menuKey = 344; // Right Shift
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    static class Data {
        int menuKey = 344;
        List<String> enabled = new ArrayList<>();
        List<String> favorites = new ArrayList<>();
        Map<String, Map<String, Double>> settings = new LinkedHashMap<>();
        Map<String, Map<String, String>> texts = new LinkedHashMap<>();
        Map<String, float[]> hud = new LinkedHashMap<>();
    }

    static Path dir() {
        try {
            Path d = FabricLoader.getInstance().getConfigDir().resolve("elpis");
            Files.createDirectories(d);
            return d;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static void load() {
        for (ElpisModule m : ModRegistry.ALL) m.enabled = m.defaultOn;
        Path f = dir().resolve("config.json");
        if (!Files.exists(f)) {
            save();
            return;
        }
        try (BufferedReader r = Files.newBufferedReader(f)) {
            Data d = GSON.fromJson(r, Data.class);
            if (d == null) return;
            if (d.menuKey > 0) menuKey = d.menuKey;
            if (d.enabled != null) {
                for (ElpisModule m : ModRegistry.ALL) m.enabled = d.enabled.contains(m.id) || isNew(m, d);
            }
            if (d.favorites != null) {
                for (ElpisModule m : ModRegistry.ALL) m.favorite = d.favorites.contains(m.id);
            }
            if (d.settings != null) {
                List<ElpisModule> all = new ArrayList<>(ModRegistry.ALL);
                all.add(Look.MOD);
                for (ElpisModule m : all) {
                    Map<String, String> words = d.texts == null ? null : d.texts.get(m.id);
                    for (Setting s : m.settings) {
                        if (words != null && s.type == Setting.Type.TEXT && words.get(s.id) != null) s.text = words.get(s.id);
                    }
                    Map<String, Double> vals = d.settings.get(m.id);
                    if (vals == null) continue;
                    for (Setting s : m.settings) {
                        Double v = vals.get(s.id);
                        if (v != null) s.set(v);
                    }
                }
            }
            if (d.hud != null) {
                for (ElpisModule m : ModRegistry.ALL) {
                    float[] p = d.hud.get(m.id);
                    // Ancienne place par defaut des potions : la mini-carte y est maintenant
                    if (m.id.equals("potion_effects") && p != null && p.length > 1 && p[0] == 0.86f && p[1] == 0.012f) p = null;
                    if (p != null && p.length >= 2) {
                        m.hx = p[0];
                        m.hy = p[1];
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** Un mod ajoute par une mise a jour : absent du fichier, il garde son etat par defaut. */
    private static boolean isNew(ElpisModule m, Data d) {
        return m.defaultOn && !m.settings.isEmpty() && d.settings != null && !d.settings.containsKey(m.id);
    }

    public static void save() {
        try {
            Data d = new Data();
            d.menuKey = menuKey;
            List<ElpisModule> all = new ArrayList<>(ModRegistry.ALL);
            all.add(Look.MOD);
            for (ElpisModule m : all) {
                if (m.enabled) d.enabled.add(m.id);
                if (m.favorite) d.favorites.add(m.id);
                if (!m.settings.isEmpty()) {
                    Map<String, Double> vals = new LinkedHashMap<>();
                    for (Setting s : m.settings) {
                        if (s.type == Setting.Type.TEXT) d.texts.computeIfAbsent(m.id, k -> new LinkedHashMap<>()).put(s.id, s.text);
                        else vals.put(s.id, s.value);
                    }
                    d.settings.put(m.id, vals);
                }
                if (m.isHud()) d.hud.put(m.id, new float[] {m.hx, m.hy});
            }
            Files.writeString(dir().resolve("config.json"), GSON.toJson(d));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

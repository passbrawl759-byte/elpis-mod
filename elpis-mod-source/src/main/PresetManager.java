package com.elpisclient;

import com.google.gson.reflect.TypeToken;
import net.minecraft.client.MinecraftClient;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PresetManager {
    static final Map<String, List<String>> PRESETS = new LinkedHashMap<>();

    static Path file() {
        return ElpisConfig.dir().resolve("presets.json");
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try (BufferedReader r = Files.newBufferedReader(f)) {
            Map<String, List<String>> m = ElpisConfig.GSON.fromJson(r, new TypeToken<Map<String, List<String>>>() {}.getType());
            if (m != null) {
                PRESETS.clear();
                PRESETS.putAll(m);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    static void write() {
        try {
            Files.writeString(file(), ElpisConfig.GSON.toJson(PRESETS));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static List<String> names() {
        return new ArrayList<>(PRESETS.keySet());
    }

    public static void save(String name) {
        name = name == null ? "" : name.trim();
        if (name.isEmpty()) name = "Preset " + (PRESETS.size() + 1);
        List<String> ids = new ArrayList<>();
        for (ElpisModule m : ModRegistry.ALL) {
            if (m.enabled) ids.add(m.id);
        }
        PRESETS.put(name, ids);
        write();
    }

    public static void apply(String name) {
        List<String> ids = PRESETS.get(name);
        if (ids == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        for (ElpisModule m : ModRegistry.ALL) {
            ModRegistry.set(m, ids.contains(m.id), mc, false);
        }
        ElpisConfig.save();
    }

    public static void delete(String name) {
        PRESETS.remove(name);
        write();
    }
}

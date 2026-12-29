package com.elpisclient;

import com.google.gson.reflect.TypeToken;
import net.minecraft.client.MinecraftClient;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class WaypointManager {
    public static class Waypoint {
        public String name;
        public int x;
        public int y;
        public int z;
        public String dim;
        public String world;
        public int color;       // 0 = couleur par defaut
        public boolean hidden;
    }

    public static final List<Waypoint> LIST = new ArrayList<>();

    static Path file() {
        return ElpisConfig.dir().resolve("waypoints.json");
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try (BufferedReader r = Files.newBufferedReader(f)) {
            List<Waypoint> l = ElpisConfig.GSON.fromJson(r, new TypeToken<List<Waypoint>>() {}.getType());
            LIST.clear();
            if (l != null) LIST.addAll(l);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void write() {
        try {
            Files.writeString(file(), ElpisConfig.GSON.toJson(LIST));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static String dim(MinecraftClient mc) {
        if (mc.world == null) return "minecraft:overworld";
        return mc.world.getRegistryKey().getValue().toString();
    }

    public static String worldKey(MinecraftClient mc) {
        if (mc.getCurrentServerEntry() != null) return mc.getCurrentServerEntry().address;
        return "singleplayer";
    }

    public static String dimLabel(String dim) {
        if (dim == null) return "Overworld";
        if (dim.endsWith("the_nether")) return "Nether";
        if (dim.endsWith("the_end")) return "End";
        if (dim.endsWith("overworld")) return "Overworld";
        return dim;
    }

    public static int colorOf(Waypoint w) {
        return w.color == 0 ? Ui.ACCENT : w.color;
    }

    /** Ajoute un waypoint a la position du joueur. */
    public static Waypoint addHere(MinecraftClient mc, String name) {
        if (mc.player == null || mc.world == null) return null;
        return add(mc, name, mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ());
    }

    static Waypoint add(MinecraftClient mc, String name, int x, int y, int z) {
        Waypoint w = new Waypoint();
        w.name = (name == null || name.isBlank()) ? "Waypoint " + (LIST.size() + 1) : name.trim();
        w.x = x;
        w.y = y;
        w.z = z;
        w.dim = dim(mc);
        w.world = worldKey(mc);
        LIST.add(w);
        write();
        return w;
    }

    public static void remove(Waypoint w) {
        LIST.remove(w);
        write();
    }

    /** Waypoints du monde et de la dimension actuels. */
    public static List<Waypoint> here(MinecraftClient mc) {
        List<Waypoint> out = new ArrayList<>();
        String dim = dim(mc);
        String world = worldKey(mc);
        for (Waypoint w : LIST) {
            if (w.dim != null && !w.dim.equals(dim)) continue;
            if (w.world != null && !w.world.equals(world)) continue;
            out.add(w);
        }
        return out;
    }

    public static double distance(MinecraftClient mc, Waypoint w) {
        if (mc.player == null) return 0;
        double dx = w.x + 0.5 - mc.player.getX();
        double dy = w.y - mc.player.getY();
        double dz = w.z + 0.5 - mc.player.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static String distText(double d) {
        if (d >= 1000) return String.format("%.1fkm", d / 1000.0);
        return Math.round(d) + "m";
    }
}

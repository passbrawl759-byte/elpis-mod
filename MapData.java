package com.elpisclient;

import com.elpisclient.mixin.SpriteAccessor;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FluidBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LightType;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Terrain vu du dessus, partage par la mini-carte et la carte plein ecran.
 * Chaque bloc pointe vers une petite image 16x16 fabriquee avec sa vraie texture : le zoom reste detaille.
 */
final class MapData {
    /** 128 x 128 blocs : hauteur et numero d'image de chaque colonne. */
    static final class Region {
        final int rx;
        final int rz;
        final short[] height = new short[SIZE * SIZE];
        final char[] tile = new char[SIZE * SIZE];

        Region(int rx, int rz) {
            this.rx = rx;
            this.rz = rz;
        }
    }

    /** Texture du dessus d'un bloc. top = false : une plante, posee sur le bloc du dessous. */
    private record Top(int[] px, int tint, boolean top) { }

    private record Key(BlockState ground, int tint, BlockState over, int overTint, int depth) { }

    /** Cadre de la vue : centre, axes "droite" et "haut" de l'ecran, pixels par bloc. */
    record View(double x, double z, double rx, double rz, double ux, double uz, double scale) {
        static View north(double x, double z, double scale) {
            return new View(x, z, 1, 0, 0, -1, scale);
        }
    }

    static final int SIZE = 128;
    private static final int MAX_REGIONS = 300;
    private static final int WALL = -1;
    private static final int UNKNOWN = 0xFF17141A;

    static final Long2ObjectOpenHashMap<Region> SURFACE = new Long2ObjectOpenHashMap<>();
    static final Long2ObjectOpenHashMap<Region> CAVE = new Long2ObjectOpenHashMap<>();
    private static final List<int[]> TILES = new ArrayList<>();
    private static final List<Integer> AVERAGE = new ArrayList<>();
    private static final Map<Key, Character> KEYS = new HashMap<>();
    private static final Map<BlockState, Top> TOPS = new HashMap<>();
    private static final LongOpenHashSet PENDING = new LongOpenHashSet();

    private static ClientWorld world;
    private static BlockStateModel modelMark;
    private static int round;
    private static int dark;
    private static long lastTick;
    /** Change a chaque lecture de terrain : la carte sait quand se redessiner. */
    static int version;
    static boolean cave;
    static int caveY;

    private MapData() {}

    static void register() {
        clearTiles();
        ClientChunkEvents.CHUNK_LOAD.register((w, chunk) -> {
            if (w != world) reset(w);
            PENDING.add(chunk.getPos().toLong());
        });
    }

    private static void reset(ClientWorld w) {
        world = w;
        SURFACE.clear();
        CAVE.clear();
        PENDING.clear();
        cave = false;
        dark = 0;
        version++;
    }

    private static void clearTiles() {
        TILES.clear();
        AVERAGE.clear();
        KEYS.clear();
        TOPS.clear();
        SURFACE.clear();
        CAVE.clear();
        int[] none = new int[256];
        java.util.Arrays.fill(none, UNKNOWN);
        TILES.add(none); // 0 : pas encore explore
        AVERAGE.add(UNKNOWN);
        version++;
    }

    static boolean used() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return ModRegistry.isOn("minimap") || mc.currentScreen instanceof MapScreen;
    }

    /** Lit un peu de terrain a chaque tick, 2 ms au plus : jamais de saccade. */
    static void tick(MinecraftClient mc) {
        if (mc.world == null) {
            if (world != null) reset(null);
            return;
        }
        if (mc.player == null || !used() && !Map3D.used()) return;
        if (mc.world != world) reset(mc.world);
        updateCave(mc);
        if (!used()) return;
        BlockStateModel mark = mc.getBakedModelManager().getBlockModels().getModel(Blocks.STONE.getDefaultState());
        ChunkPos at = mc.player.getChunkPos();
        if (mark != modelMark || SURFACE.isEmpty() && PENDING.isEmpty()) {
            modelMark = mark; // premiere utilisation ou nouveau pack de textures
            clearTiles();
            int r = mc.options.getClampedViewDistance() + 1;
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) PENDING.add(ChunkPos.toLong(at.x + x, at.z + z));
        }

        long end = System.nanoTime() + 2_000_000L;
        // D'abord ce qui bouge pres du joueur, puis les nouveaux chunks du plus proche au plus loin
        int side = cave ? 9 : 7;
        for (int i = 0; i < (cave ? 4 : 1); i++) {
            int n = round++ % (side * side);
            read(at.x + n % side - side / 2, at.z + n / side - side / 2);
        }
        while (!PENDING.isEmpty() && System.nanoTime() < end) {
            long best = 0;
            long bestD = Long.MAX_VALUE;
            for (long p : PENDING) {
                long dx = ChunkPos.getPackedX(p) - at.x, dz = ChunkPos.getPackedZ(p) - at.z;
                if (dx * dx + dz * dz < bestD) {
                    bestD = dx * dx + dz * dz;
                    best = p;
                }
            }
            PENDING.remove(best);
            surface(ChunkPos.getPackedX(best), ChunkPos.getPackedZ(best));
        }
    }

    private static void updateCave(MinecraftClient mc) {
        BlockPos p = mc.player.getBlockPos();
        boolean closed = world.getDimension().hasCeiling()
                || world.getDimension().hasSkyLight() && world.getLightLevel(LightType.SKY, p) == 0 && p.getY() < 200;
        // Carte ouverte a l'instant : on sait tout de suite si le joueur est sous terre
        long time = System.currentTimeMillis();
        if (time - lastTick > 1000) dark = closed ? 20 : 0;
        lastTick = time;
        dark = closed ? Math.min(20, dark + 1) : Math.max(0, dark - 1);
        boolean now = cave ? dark > 0 : dark >= 20 || world.getDimension().hasCeiling();
        if (now != cave) {
            cave = now;
            CAVE.clear();
            Reach.clear();
            version++;
        }
        if (cave) Reach.tick(world, p);
        caveY = p.getY() + 1;
    }

    private static void read(int cx, int cz) {
        if (cave) scan(CAVE, cx, cz, true);
        else surface(cx, cz);
    }

    private static void surface(int cx, int cz) {
        scan(SURFACE, cx, cz, false);
    }

    private static void scan(Long2ObjectOpenHashMap<Region> layer, int cx, int cz, boolean under) {
        WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz, false);
        if (chunk == null) return;
        Region r = region(layer, cx, cz);
        BlockPos.Mutable p = new BlockPos.Mutable();
        int bottom = chunk.getBottomY();
        for (int i = 0; i < 256; i++) {
            int x = (cx << 4) + (i & 15), z = (cz << 4) + (i >> 4);
            int y = under ? caveY : chunk.sampleHeightmap(Heightmap.Type.WORLD_SURFACE, x, z);
            BlockState s = chunk.getBlockState(p.set(x, y, z));
            int at = (z & SIZE - 1) * SIZE + (x & SIZE - 1);
            if (under && s.isOpaqueFullCube()) { // mur de la grotte : seulement s'il touche l'endroit ou l'on est
                if (!Reach.open(x + 1, y, z) && !Reach.open(x - 1, y, z) && !Reach.open(x, y, z + 1) && !Reach.open(x, y, z - 1)) continue;
                r.height[at] = (short) y;
                r.tile[at] = tile(new Key(s, tint(s, p), null, 0, WALL));
                continue;
            }
            if (under && !Reach.open(x, y, z)) continue;
            int stop = under ? Math.max(bottom, y - 48) : bottom;
            while (s.isAir() && y > stop) s = chunk.getBlockState(p.setY(--y));
            if (s.isAir()) {
                r.tile[at] = 0;
                continue;
            }
            BlockState over = null;
            int overTint = 0;
            int depth = 0;
            int show = y;
            FluidState fluid = s.getFluidState();
            if (!fluid.isEmpty() && !(top(s).top() && !(s.getBlock() instanceof FluidBlock))) {
                over = fluid.getBlockState();
                overTint = fluid.isIn(FluidTags.WATER) ? BiomeColors.getWaterColor(world, p) : -1;
                while (!s.getFluidState().isEmpty() && y > bottom && depth < 12) {
                    s = chunk.getBlockState(p.setY(--y));
                    depth++;
                }
                depth = Math.max(1, depth);
            } else {
                for (int n = 0; n < 6 && !top(s).top() && y > bottom; n++) {
                    if (over == null && !s.isAir()) {
                        over = s;
                        overTint = tint(s, p);
                    }
                    s = chunk.getBlockState(p.setY(--y));
                }
                show = y;
            }
            r.height[at] = (short) show;
            r.tile[at] = tile(new Key(s, tint(s, p), over, soft(overTint), depth));
        }
        version++;
    }

    private static Region region(Long2ObjectOpenHashMap<Region> layer, int cx, int cz) {
        int rx = cx >> 3, rz = cz >> 3;
        Region r = layer.get(ChunkPos.toLong(rx, rz));
        if (r != null) return r;
        if (layer.size() >= MAX_REGIONS) {
            Region far = null;
            long worst = -1;
            for (Region o : layer.values()) {
                long dx = o.rx - rx, dz = o.rz - rz;
                if (dx * dx + dz * dz > worst) {
                    worst = dx * dx + dz * dz;
                    far = o;
                }
            }
            layer.remove(ChunkPos.toLong(far.rx, far.rz));
        }
        r = new Region(rx, rz);
        layer.put(ChunkPos.toLong(rx, rz), r);
        return r;
    }

    // ---------- Images des blocs ----------

    /** Les teintes de biome proches partagent la meme image. */
    private static int soft(int color) {
        return color == -1 ? -1 : color & 0xF8F8F8 | 0x040404;
    }

    private static int tint(BlockState s, BlockPos p) {
        int index = top(s).tint();
        return index < 0 ? -1 : soft(MinecraftClient.getInstance().getBlockColors().getColor(s, world, p, index));
    }

    private static Top top(BlockState state) {
        return TOPS.computeIfAbsent(state, s -> {
            try {
                BlockStateModel model = MinecraftClient.getInstance().getBakedModelManager().getBlockModels().getModel(s);
                BakedQuad best = null;
                int tint = -1;
                for (BlockModelPart part : model.getParts(Random.create(42))) {
                    for (Direction d : new Direction[] {Direction.UP, null}) {
                        for (BakedQuad q : part.getQuads(d)) {
                            if (q.hasTint()) tint = Math.max(tint, q.tintIndex());
                            if (q.face() == Direction.UP && (best == null || q.getPosition(0).y() > best.getPosition(0).y())) best = q;
                        }
                    }
                }
                if (best != null) return new Top(pixels(best.sprite()), best.hasTint() ? best.tintIndex() : -1, true);
                // Coffres, lits, panneaux : pas de modele, on montre leur matiere
                boolean solid = s.isOpaque() && s.getOutlineShape(world, BlockPos.ORIGIN).getMax(Direction.Axis.Y) > 0.4 && tint < 0
                        && model.getParts(Random.create(42)).stream().allMatch(part -> part.getQuads(null).isEmpty());
                return new Top(pixels(model.particleSprite()), tint, solid);
            } catch (Exception e) {
                int[] flat = new int[256];
                java.util.Arrays.fill(flat, 0xFF000000 | s.getMapColor(world, BlockPos.ORIGIN).color);
                return new Top(flat, -1, true);
            }
        });
    }

    private static int[] pixels(Sprite sprite) {
        NativeImage img = ((SpriteAccessor) sprite.getContents()).elpis$image();
        int w = sprite.getContents().getWidth(), h = sprite.getContents().getHeight();
        int[] out = new int[256];
        for (int i = 0; i < 256; i++) out[i] = img.getColorArgb((i & 15) * w / 16, (i >> 4) * h / 16);
        return out;
    }

    private static char tile(Key k) {
        Character known = KEYS.get(k);
        if (known != null) return known;
        if (TILES.size() >= 60000) return 1; // shortcut: 60000 images differentes au plus (60 Mo), a purger si un pack les depasse
        Top g = top(k.ground());
        int[] px = new int[256];
        int mean = average(g.px());
        for (int i = 0; i < 256; i++) {
            int c = over(shade(mean, 0.55f), g.px()[i]);
            px[i] = multiply(c, k.tint());
        }
        if (k.over() != null) {
            Top o = top(k.over());
            boolean water = k.depth() > 0 && k.over().getFluidState().isIn(FluidTags.WATER);
            boolean fluid = k.depth() > 0;
            int a = !fluid ? 255 : water ? Math.min(238, 120 + k.depth() * 14) : 255;
            for (int i = 0; i < 256; i++) {
                int c = multiply(o.px()[i], k.overTint());
                if (fluid) c = c & 0xFFFFFF | a << 24;
                px[i] = over(px[i], c);
            }
        }
        if (k.depth() == WALL) for (int i = 0; i < 256; i++) px[i] = shade(px[i], 0.28f);
        char id = (char) TILES.size();
        TILES.add(px);
        AVERAGE.add(average(px));
        KEYS.put(k, id);
        return id;
    }

    private static int average(int[] px) {
        long r = 0, g = 0, b = 0, n = 0;
        for (int c : px) {
            if (c >>> 24 < 128) continue;
            r += c >> 16 & 255;
            g += c >> 8 & 255;
            b += c & 255;
            n++;
        }
        return n == 0 ? 0xFF808080 : 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    private static int over(int under, int c) {
        int a = c >>> 24;
        if (a == 255) return c;
        int b = 255 - a;
        return 0xFF000000 | ((c >> 16 & 255) * a + (under >> 16 & 255) * b) / 255 << 16
                | ((c >> 8 & 255) * a + (under >> 8 & 255) * b) / 255 << 8 | ((c & 255) * a + (under & 255) * b) / 255;
    }

    private static int multiply(int c, int tint) {
        if (tint == -1) return c;
        return c & 0xFF000000 | (c >> 16 & 255) * (tint >> 16 & 255) / 255 << 16
                | (c >> 8 & 255) * (tint >> 8 & 255) / 255 << 8 | (c & 255) * (tint & 255) / 255;
    }

    private static int shade(int c, float f) {
        return c & 0xFF000000 | Math.min(255, (int) ((c >> 16 & 255) * f)) << 16
                | Math.min(255, (int) ((c >> 8 & 255) * f)) << 8 | Math.min(255, (int) ((c & 255) * f));
    }

    // ---------- Dessin ----------

    /** Hauteur du terrain connu, ou null. */
    static Integer height(int x, int z) {
        Region r = layer().get(ChunkPos.toLong(x >> 7, z >> 7));
        int i = (z & SIZE - 1) * SIZE + (x & SIZE - 1);
        return r == null || r.tile[i] == 0 ? null : (int) r.height[i];
    }

    private static Long2ObjectOpenHashMap<Region> layer() {
        return cave ? CAVE : SURFACE;
    }

    /** Remplit l'image. mask : opacite de chaque pixel (forme ronde ou coins arrondis), ou null. */
    static void paint(NativeImage img, View v, boolean textures, boolean relief, boolean grid, byte[] mask) {
        int w = img.getWidth(), h = img.getHeight();
        Long2ObjectOpenHashMap<Region> layer = layer();
        boolean fine = textures && v.scale() >= 4;
        double step = 1 / v.scale();
        IntStream.range(0, h).parallel().forEach(row -> {
            double py = (h / 2.0 - row - 0.5) * step;
            double px = (0.5 - w / 2.0) * step;
            double x = v.x() + px * v.rx() + py * v.ux(), z = v.z() + px * v.rz() + py * v.uz();
            double dx = v.rx() * step, dz = v.rz() * step;
            Region r = null;
            int lastX = Integer.MIN_VALUE, lastZ = 0, flat = UNKNOWN, light = 256;
            int[] tile = null;
            for (int col = 0; col < w; col++, x += dx, z += dz) {
                int a = mask == null ? 255 : mask[row * w + col] & 255;
                if (a == 0) {
                    img.setColorArgb(col, row, 0);
                    continue;
                }
                int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
                if (bx != lastX || bz != lastZ) {
                    lastX = bx;
                    lastZ = bz;
                    int kx = bx >> 7, kz = bz >> 7;
                    if (r == null || r.rx != kx || r.rz != kz) r = layer.get(ChunkPos.toLong(kx, kz));
                    int at = (bz & SIZE - 1) * SIZE + (bx & SIZE - 1);
                    int id = r == null ? 0 : r.tile[at];
                    tile = TILES.get(id);
                    flat = AVERAGE.get(id);
                    light = id == 0 || !relief ? 256 : relief(layer, r, bx, bz, at);
                    if (grid && id != 0 && ((bx & 15) == 0 || (bz & 15) == 0)) light = light * 3 / 4;
                }
                int c = fine ? tile[((int) ((z - bz) * 16) & 15) << 4 | (int) ((x - bx) * 16) & 15] : flat;
                if (light != 256) {
                    c = Math.min(255, (c >> 16 & 255) * light >> 8) << 16 | Math.min(255, (c >> 8 & 255) * light >> 8) << 8
                            | Math.min(255, (c & 255) * light >> 8);
                }
                img.setColorArgb(col, row, a << 24 | c & 0xFFFFFF);
            }
        });
    }

    /** Un bloc plus haut que son voisin du nord est eclaire, un bloc plus bas est dans l'ombre. */
    private static int relief(Long2ObjectOpenHashMap<Region> layer, Region r, int bx, int bz, int at) {
        int north;
        if ((bz & SIZE - 1) != 0) {
            if (r.tile[at - SIZE] == 0) return 256;
            north = r.height[at - SIZE];
        } else {
            Region up = layer.get(ChunkPos.toLong(bx >> 7, (bz >> 7) - 1));
            int i = (SIZE - 1) * SIZE + (bx & SIZE - 1);
            if (up == null || up.tile[i] == 0) return 256;
            north = up.height[i];
        }
        int d = Math.max(-4, Math.min(4, r.height[at] - north));
        return d == 0 ? 244 : d > 0 ? 268 + d * 8 : 214 + d * 11;
    }
}

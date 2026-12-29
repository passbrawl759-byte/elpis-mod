package com.elpisclient;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.FluidBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.color.world.BiomeColors;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RawProjectionMatrix;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.BlockModelPart;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.Vector2f;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.Heightmap;
import net.minecraft.world.LightType;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/** Carte en 3D : les vrais blocs autour du joueur, ranges par chunk dans la carte graphique. */
final class Map3D {
    /** Camera qui tourne autour d'un point. */
    static final class Cam {
        double x;
        double y;
        double z;
        float yaw;
        float pitch = 38;
        float dist = 90;
        final Matrix4f matrix = new Matrix4f();

        /** Position a l'ecran (0 a 1) d'un point du monde, ou null derriere la camera. */
        float[] project(double px, double py, double pz) {
            Vector4f v = matrix.transform(new Vector4f((float) (px - x), (float) (py - y), (float) (pz - z), 1));
            if (v.w <= 0.05f) return null;
            return new float[] {v.x / v.w * 0.5f + 0.5f, 0.5f - v.y / v.w * 0.5f, v.w};
        }
    }

    private static final class Mesh implements AutoCloseable {
        final int cx;
        final int cz;
        final int edges;
        final int reach = Reach.version;
        final long built = System.currentTimeMillis();
        GpuBuffer solid;
        GpuBuffer water;
        int solidCount;
        int waterCount;
        int low = 1000;
        int high = -1000;

        Mesh(int cx, int cz, int edges) {
            this.cx = cx;
            this.cz = cz;
            this.edges = edges;
        }

        @Override
        public void close() {
            if (solid != null) solid.close();
            if (water != null) water.close();
        }
    }

    /** L'image 3D, vue comme une texture normale par l'interface. */
    private static final class Target extends AbstractTexture {
        void show(Framebuffer f) {
            glTexture = f.getColorAttachment();
            glTextureView = f.getColorAttachmentView();
            sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        }

        @Override
        public void close() {
        }
    }

    private static final RenderPipeline SOLID = pipeline("map3d_solid").withShaderDefine("CUTOUT").withoutBlend().withDepthWrite(true).build();
    private static final RenderPipeline WATER = pipeline("map3d_water").withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).build();
    private static final Identifier TEXTURE = Identifier.of("elpis", "dynamic/map3d");
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final int EDGE = 13; // epaisseur de sol montree au bord de la carte

    private static final Long2ObjectOpenHashMap<Mesh> MESHES = new Long2ObjectOpenHashMap<>();
    private static ElpisModule mod;
    private static ClientWorld world;
    private static BlockStateModel modelMark;
    private static boolean cave;
    private static int caveY;
    private static int floor;
    private static Framebuffer frame;
    private static Target target;
    private static RawProjectionMatrix projection;
    private static long lastBuild;
    static int quads; // dernier dessin, pour les tests

    private Map3D() {}

    private static RenderPipeline.Builder pipeline(String name) {
        return RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(Identifier.of("elpis", "pipeline/" + name))
                .withVertexShader("core/position_tex_color").withFragmentShader(Identifier.of("elpis", "core/map3d"))
                .withSampler("Sampler0").withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST).withCull(true);
    }

    static void register() {
        mod = ModRegistry.get("map_3d").tick(Map3D::tick)
                .set(Setting.key("open", "Open the 3D map", GLFW.GLFW_KEY_N),
                        Setting.slider("radius", "Radius", 2, 10, 1, 5, " chunks"),
                        Setting.slider("water", "Water opacity", 20, 100, 5, 90, "%"),
                        Setting.bool("light", "Shadows", true),
                        Setting.bool("smooth", "Smooth edges", true),
                        Setting.bool("waypoints", "Show waypoints", true),
                        Setting.choice("mobs", "Show mobs", 1, "Off", "Dots", "Icons"),
                        Setting.bool("players", "Show players (some servers forbid it)", false));
    }

    static boolean used() {
        return MinecraftClient.getInstance().currentScreen instanceof Map3DScreen;
    }

    private static void tick(MinecraftClient mc) {
        if (ExtraMods.pressed(mc, mod.s("open").intValue())) mc.setScreen(new Map3DScreen());
    }

    /** Appele a chaque tick, meme mod eteint : rend la memoire quand la carte ne sert plus. */
    static void housekeeping(MinecraftClient mc) {
        if (MESHES.isEmpty() || used() && mc.world == world) return;
        clear();
    }

    private static void clear() {
        MESHES.values().forEach(Mesh::close);
        MESHES.clear();
    }

    /** Joueur, creatures et waypoints, poses sur l'image 3D. */
    static void overlay(DrawContext c, MinecraftClient mc, Cam cam, ElpisModule m, int w, int h, int radius) {
        double reach = radius * 16 + 12;
        for (net.minecraft.entity.Entity e : mc.world.getEntities()) {
            if (e == mc.player || !(e instanceof net.minecraft.entity.LivingEntity) || e.isInvisible()) continue;
            if (e instanceof net.minecraft.entity.player.PlayerEntity ? !m.s("players").bool() : m.s("mobs").intValue() == 0) continue;
            if (Math.hypot(e.getX() - mc.player.getX(), e.getZ() - mc.player.getZ()) > reach || Math.abs(e.getY() - mc.player.getY()) > 32 || !Reach.seen(e)) continue;
            float[] p = cam.project(e.getX(), e.getY() + e.getHeight() / 2, e.getZ());
            if (inside(p)) MiniMap.entity(c, e, p[0] * w, p[1] * h, m.s("mobs").intValue() == 2);
        }
        if (m.s("waypoints").bool()) {
            for (WaypointManager.Waypoint wp : WaypointManager.here(mc)) {
                if (wp.hidden || Math.hypot(wp.x - mc.player.getX(), wp.z - mc.player.getZ()) > reach) continue;
                float[] p = cam.project(wp.x + 0.5, wp.y + 1, wp.z + 0.5);
                if (!inside(p)) continue;
                int x = Math.round(p[0] * w), y = Math.round(p[1] * h);
                c.fill(x, y - 9, x + 1, y, WaypointManager.colorOf(wp));
                WaypointRenderer.marker(c, x, y - 11, 2, WaypointManager.colorOf(wp));
                if (w > 250) {
                    float tw = HudDraw.width(wp.name, 7, true);
                    HudDraw.rect(c, x - tw / 2 - 4, y - 26, tw + 8, 10, 5, 0xC00B0B0E);
                    HudDraw.text(c, wp.name, x - tw / 2, y - 21, 7, true, Ui.TEXT);
                }
            }
        }
        Vec3d at = mc.player.getLerpedPos(mc.getRenderTickCounter().getTickProgress(true));
        float[] p = cam.project(at.x, at.y + 1, at.z);
        if (!inside(p)) return;
        double yaw = Math.toRadians(mc.player.getYaw());
        float[] q = cam.project(at.x - Math.sin(yaw), at.y + 1, at.z + Math.cos(yaw));
        float angle = q == null ? 0 : (float) Math.atan2((q[0] - p[0]) * w, (p[1] - q[1]) * h);
        MiniMap.arrow(c, p[0] * w, p[1] * h, w > 250 ? 16 : 10, angle, Ui.ACCENT);
    }

    private static boolean inside(float[] p) {
        return p != null && p[0] > 0.01f && p[0] < 0.99f && p[1] > 0.01f && p[1] < 0.99f;
    }

    // ---------- Terrain ----------

    /** Prepare les chunks qui manquent, du plus proche au plus loin. Renvoie le nombre qui reste. */
    static int update(MinecraftClient mc, int radius, long nanos) {
        long end = System.nanoTime() + nanos;
        BlockStateModel mark = mc.getBakedModelManager().getBlockModels().getModel(net.minecraft.block.Blocks.STONE.getDefaultState());
        boolean under = MapData.cave;
        if (mc.world != world || mark != modelMark || under != cave) clear();
        world = mc.world;
        modelMark = mark;
        cave = under;
        BlockPos at = mc.player.getBlockPos();
        if (cave && Math.abs(caveY - at.getY()) > 3 || MESHES.isEmpty()) caveY = at.getY();
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        if (MESHES.isEmpty()) floor = Math.min(world.getTopY(Heightmap.Type.WORLD_SURFACE, at.getX(), at.getZ()), 70) - EDGE;

        Iterator<Mesh> it = MESHES.values().iterator();
        while (it.hasNext()) {
            Mesh m = it.next();
            if (disk(m.cx - cx, m.cz - cz, radius)) continue;
            m.close();
            it.remove();
        }
        List<int[]> todo = new ArrayList<>();
        Mesh oldest = null;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (!disk(x, z, radius) || !loaded(cx + x, cz + z)) continue;
                int edges = 0;
                for (int i = 0; i < 4; i++) {
                    int nx = x + SIDES[i].getOffsetX(), nz = z + SIDES[i].getOffsetZ();
                    if (!disk(nx, nz, radius) || !loaded(cx + nx, cz + nz)) edges |= 1 << i;
                }
                Mesh m = MESHES.get(ChunkPos.toLong(cx + x, cz + z));
                if (m == null || m.edges != edges || cave && m.reach != Reach.version) todo.add(new int[] {cx + x, cz + z, edges, x * x + z * z});
                else if (x * x + z * z <= 5 && (oldest == null || m.built < oldest.built)) oldest = m;
            }
        }
        if (todo.isEmpty()) {
            // Les blocs poses ou casses pres du joueur apparaissent en moins de 3 secondes
            if (oldest != null && System.currentTimeMillis() - lastBuild > 130) build(oldest.cx, oldest.cz, oldest.edges);
            return 0;
        }
        todo.sort((a, b) -> a[3] - b[3]);
        int done = 0;
        do {
            int[] t = todo.get(done++);
            build(t[0], t[1], t[2]);
        } while (done < todo.size() && System.nanoTime() < end);
        return todo.size() - done;
    }

    private static boolean disk(int x, int z, int r) {
        return x * x + z * z <= (r + 0.5) * (r + 0.5);
    }

    private static boolean loaded(int cx, int cz) {
        return world.getChunkManager().getWorldChunk(cx, cz, false) != null;
    }

    private static void build(int cx, int cz, int edges) {
        lastBuild = System.currentTimeMillis();
        Mesh mesh = new Mesh(cx, cz, edges);
        try (BufferAllocator a = new BufferAllocator(1 << 18); BufferAllocator b = new BufferAllocator(1 << 14)) {
            BufferBuilder solid = new BufferBuilder(a, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            BufferBuilder water = new BufferBuilder(b, VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            new Builder(mesh, solid, water).run();
            try (BuiltBuffer s = solid.endNullable(); BuiltBuffer w = water.endNullable()) {
                if (s != null) {
                    mesh.solid = RenderSystem.getDevice().createBuffer(() -> "elpis map3d", GpuBuffer.USAGE_VERTEX, s.getBuffer());
                    mesh.solidCount = s.getDrawParameters().indexCount();
                }
                if (w != null) {
                    mesh.water = RenderSystem.getDevice().createBuffer(() -> "elpis map3d water", GpuBuffer.USAGE_VERTEX, w.getBuffer());
                    mesh.waterCount = w.getDrawParameters().indexCount();
                }
            }
        }
        Mesh old = MESHES.put(ChunkPos.toLong(cx, cz), mesh);
        if (old != null) old.close();
    }

    /** Transforme un chunk en faces visibles. */
    private static final class Builder {
        private final Mesh mesh;
        private final BufferBuilder solid;
        private final BufferBuilder water;
        private final WorldChunk chunk;
        private final BlockPos.Mutable p = new BlockPos.Mutable();
        private final BlockPos.Mutable n = new BlockPos.Mutable();
        private final Random random = Random.create();
        private final boolean sky = world.getDimension().hasSkyLight();
        private final boolean shadows = mod.s("light").bool();
        private final int ceiling = cave ? caveY + 3 : 10000;
        private final int[] heights = new int[18 * 18];
        private int surface;

        Builder(Mesh mesh, BufferBuilder solid, BufferBuilder water) {
            this.mesh = mesh;
            this.solid = solid;
            this.water = water;
            this.chunk = world.getChunkManager().getWorldChunk(mesh.cx, mesh.cz, false);
        }

        void run() {
            int x0 = mesh.cx << 4, z0 = mesh.cz << 4;
            for (int i = 0; i < heights.length; i++) heights[i] = world.getTopY(Heightmap.Type.WORLD_SURFACE, x0 + i % 18 - 1, z0 + i / 18 - 1) - 1;
            int bottom = world.getBottomY();
            // Le sol eclaire sous les arbres et les surplombs, plus bas que la surface vue du ciel
            int[] grounds = heights.clone();
            for (int i = 0; i < grounds.length && sky && !cave; i++) {
                n.set(x0 + i % 18 - 1, grounds[i], z0 + i / 18 - 1);
                while (n.getY() > bottom && world.getLightLevel(LightType.SKY, n) > 0 && world.getFluidState(n).isEmpty()) n.move(0, -1, 0);
                grounds[i] = n.getY();
            }
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int at = (z + 1) * 18 + x + 1;
                    surface = heights[at];
                    int low = grounds[at];
                    for (int d : new int[] {-1, 1, -18, 18}) {
                        if (grounds[at + d] >= bottom) low = Math.min(low, grounds[at + d]);
                    }
                    low -= sky ? 1 : 6;
                    int top = surface;
                    if (cave) {
                        top = Math.min(surface, ceiling);
                        low = caveY - 24;
                    } else if (edge(x, z)) {
                        low = Math.min(low, floor);
                    }
                    for (int y = top; y >= bottom; y--) {
                        BlockState s = chunk.getBlockState(p.set(x0 + x, y, z0 + z));
                        if (y < low && s.getFluidState().isEmpty()) break;
                        if (!s.isAir()) block(s, x, y, z);
                    }
                }
            }
        }

        private boolean edge(int x, int z) {
            return z == 0 && (mesh.edges & 1) != 0 || z == 15 && (mesh.edges & 2) != 0
                    || x == 0 && (mesh.edges & 4) != 0 || x == 15 && (mesh.edges & 8) != 0;
        }

        private boolean cut(Direction d, int x, int z) {
            return d == Direction.NORTH && z == 0 && (mesh.edges & 1) != 0 || d == Direction.SOUTH && z == 15 && (mesh.edges & 2) != 0
                    || d == Direction.WEST && x == 0 && (mesh.edges & 4) != 0 || d == Direction.EAST && x == 15 && (mesh.edges & 8) != 0;
        }

        private void block(BlockState s, int x, int y, int z) {
            float[] light = new float[6];
            float best = 0;
            FluidState fluid = s.getFluidState();
            boolean liquid = s.getBlock() instanceof FluidBlock;
            for (Direction d : Direction.values()) {
                float l = visible(s, d, x, y, z, liquid);
                light[d.getIndex()] = l;
                best = Math.max(best, l);
            }
            if (best == 0) return;
            mesh.low = Math.min(mesh.low, y);
            mesh.high = Math.max(mesh.high, y + 1);
            if (!fluid.isEmpty()) liquid(fluid, light, x, y, z);
            if (liquid || s.getRenderType() == BlockRenderType.INVISIBLE && s.getOutlineShape(world, p).isEmpty()) return;

            BlockStateModel model = MinecraftClient.getInstance().getBakedModelManager().getBlockModels().getModel(s);
            random.setSeed(s.getRenderingSeed(p));
            Vec3d off = s.getModelOffset(p);
            float ox = x + (float) off.x, oy = y + (float) off.y, oz = z + (float) off.z;
            boolean any = false;
            int tintIndex = -2;
            int tint = -1;
            for (BlockModelPart part : model.getParts(random)) {
                for (int i = 0; i <= 6; i++) {
                    Direction d = i == 6 ? null : Direction.byIndex(i);
                    List<BakedQuad> list = part.getQuads(d);
                    any |= !list.isEmpty();
                    float l = d == null ? best : light[i];
                    if (l == 0) continue;
                    for (BakedQuad q : list) {
                        if (q.hasTint() && q.tintIndex() != tintIndex) {
                            tintIndex = q.tintIndex();
                            tint = MinecraftClient.getInstance().getBlockColors().getColor(s, world, p, tintIndex);
                        }
                        int color = color(l * (q.shade() ? face(q.face()) : 1), q.hasTint() ? tint : -1, 255);
                        for (int v = 0; v < 4; v++) {
                            Vector3fc at = q.getPosition(v);
                            long uv = q.getTexcoords(v);
                            solid.vertex(ox + at.x(), oy + at.y(), oz + at.z()).texture(Vector2f.getX(uv), Vector2f.getY(uv)).color(color);
                        }
                    }
                }
            }
            if (!any) box(s, model.particleSprite(), light, x, y, z);
        }

        /** Coffres, lits... : pas de modele de bloc, on dessine leur forme avec leur matiere. */
        private void box(BlockState s, Sprite sprite, float[] light, int x, int y, int z) {
            VoxelShape shape = s.getOutlineShape(world, p);
            if (shape.isEmpty()) return;
            Box b = shape.getBoundingBox();
            for (Direction d : Direction.values()) {
                float l = Math.max(light[d.getIndex()], light[1]);
                if (l > 0) side(solid, sprite, d, x, y, z, b, color(l * face(d), -1, 255));
            }
        }

        private void liquid(FluidState fluid, float[] light, int x, int y, int z) {
            boolean isWater = fluid.isIn(FluidTags.WATER);
            Sprite sprite = MinecraftClient.getInstance().getBakedModelManager().getBlockModels().getModelParticleSprite(fluid.getBlockState());
            int tint = isWater ? BiomeColors.getWaterColor(world, p) : -1;
            boolean covered = world.getFluidState(n.set(p).move(0, 1, 0)).getFluid().matchesType(fluid.getFluid());
            Box b = new Box(0, 0, 0, 1, covered ? 1 : 0.88, 1);
            for (Direction d : Direction.values()) {
                float l = light[d.getIndex()];
                if (l == 0 || d == Direction.DOWN || d == Direction.UP && covered) continue;
                int alpha = isWater ? (int) (mod.s("water").value * 2.55) : 255;
                side(isWater ? water : solid, sprite, d, x, y, z, b, color(isWater ? l * face(d) : 1, tint, alpha));
            }
        }

        /** Lumiere d'une face (0 = cachee). Les grottes sous la surface ne sont pas dessinees. */
        private float visible(BlockState s, Direction d, int x, int y, int z, boolean liquid) {
            int ny = y + d.getOffsetY();
            if (cave) {
                int bx = p.getX(), bz = p.getZ();
                if (ny > ceiling) {
                    // Dessus coupe des murs de la grotte, sans reveler le reste de la roche
                    return Reach.open(bx, y, bz) || Reach.open(bx + 1, y, bz) || Reach.open(bx - 1, y, bz)
                            || Reach.open(bx, y, bz + 1) || Reach.open(bx, y, bz - 1) ? 0.3f : 0;
                }
                if (!Reach.open(bx + d.getOffsetX(), ny, bz + d.getOffsetZ())) return 0;
            } else if (cut(d, x, z)) {
                return liquid ? 0.9f : 0.8f;
            }
            n.set(p).move(d);
            BlockState o = world.getBlockState(n);
            if (o.isOpaqueFullCube()) return 0;
            if (o.getBlock() == s.getBlock() && (liquid || !s.isOpaqueFullCube())) return 0;
            if (liquid && !o.getFluidState().isEmpty()) return 0;
            int skyLight = sky ? world.getLightLevel(LightType.SKY, n) : 0;
            if (!cave) {
                boolean wet = !o.getFluidState().isEmpty();
                if (sky ? skyLight == 0 && !wet : ny < surface - 24) return 0;
                if (!sky) skyLight = 13;
                if (wet) return 0.55f + 0.03f * skyLight;
            }
            if (!shadows) return 1;
            int l = Math.max(skyLight, world.getLightLevel(LightType.BLOCK, n));
            return cave ? 0.5f + 0.5f * l / 15f : 0.4f + 0.6f * l / 15f;
        }

        private static float face(Direction d) {
            return switch (d) {
                case UP -> 1f;
                case DOWN -> 0.5f;
                case NORTH, SOUTH -> 0.8f;
                default -> 0.64f;
            };
        }

        private static int color(float l, int tint, int alpha) {
            int r = (int) ((tint >> 16 & 255) * l), g = (int) ((tint >> 8 & 255) * l), b = (int) ((tint & 255) * l);
            return alpha << 24 | r << 16 | g << 8 | b;
        }

        private static void side(BufferBuilder out, Sprite t, Direction d, int x, int y, int z, Box b, int color) {
            float x0 = x + (float) b.minX, x1 = x + (float) b.maxX, y0 = y + (float) b.minY, y1 = y + (float) b.maxY,
                    z0 = z + (float) b.minZ, z1 = z + (float) b.maxZ;
            float[] v = switch (d) {
                case UP -> new float[] {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0};
                case DOWN -> new float[] {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1};
                case NORTH -> new float[] {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0};
                case SOUTH -> new float[] {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1};
                case WEST -> new float[] {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1};
                default -> new float[] {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0};
            };
            for (int i = 0; i < 4; i++) {
                out.vertex(v[i * 3], v[i * 3 + 1], v[i * 3 + 2])
                        .texture(i < 2 ? t.getMinU() : t.getMaxU(), i == 0 || i == 3 ? t.getMinV() : t.getMaxV()).color(color);
            }
        }
    }

    // ---------- Dessin ----------

    static void render(DrawContext c, Cam cam, int radius, int w, int h, int pw, int ph) {
        int k = mod.s("smooth").bool() && pw * (long) ph * 4 <= 10_000_000 ? 2 : 1;
        int fw = Math.max(1, pw * k), fh = Math.max(1, ph * k);
        if (frame == null || frame.textureWidth != fw || frame.textureHeight != fh) {
            if (frame != null) frame.delete();
            frame = new SimpleFramebuffer("elpis map3d", fw, fh, true);
            if (target == null) {
                target = new Target();
                MinecraftClient.getInstance().getTextureManager().registerTexture(TEXTURE, target);
                projection = new RawProjectionMatrix("elpis map3d");
            }
            target.show(frame);
        }
        double yaw = Math.toRadians(cam.yaw), pitch = Math.toRadians(cam.pitch);
        Vector3f eye = new Vector3f((float) (Math.sin(yaw) * Math.cos(pitch)), (float) Math.sin(pitch), (float) (-Math.cos(yaw) * Math.cos(pitch))).mul(cam.dist);
        Matrix4f look = new Matrix4f().lookAt(eye, new Vector3f(), new Vector3f(0, 1, 0));
        Matrix4f proj = new Matrix4f().setPerspective((float) Math.toRadians(40), fw / (float) fh, Math.max(0.5f, cam.dist / 60), cam.dist + radius * 16 + 420);
        proj.mul(look, cam.matrix);
        FrustumIntersection frustum = new FrustumIntersection(cam.matrix);

        List<Mesh> shown = new ArrayList<>();
        List<GpuBufferSlice> places = new ArrayList<>();
        int most = 0;
        quads = 0;
        for (Mesh m : MESHES.values()) {
            float x = (float) (m.cx * 16 - cam.x), y = (float) -cam.y, z = (float) (m.cz * 16 - cam.z);
            if (m.low > m.high || !frustum.testAab(x, y + m.low, z, x + 16, y + m.high, z + 16)) continue;
            shown.add(m);
            places.add(RenderSystem.getDynamicUniforms().write(new Matrix4f(look).translate(x, y, z), new Vector4f(1), new Vector3f(), new Matrix4f()));
            most = Math.max(most, Math.max(m.solidCount, m.waterCount));
            quads += (m.solidCount + m.waterCount) / 6;
        }
        GpuBufferSlice lens = projection.set(proj);
        RenderSystem.ShapeIndexBuffer order = RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
        GpuBuffer index = order.getIndexBuffer(Math.max(6, most));
        AbstractTexture atlas = MinecraftClient.getInstance().getTextureManager().getTexture(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "elpis map3d", frame.getColorAttachmentView(),
                OptionalInt.of(0), frame.getDepthAttachmentView(), OptionalDouble.of(1.0))) {
            for (int layer = 0; layer < 2; layer++) {
                pass.setPipeline(layer == 0 ? SOLID : WATER);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("Projection", lens);
                pass.bindTexture("Sampler0", atlas.getGlTextureView(), RenderSystem.getSamplerCache().get(FilterMode.NEAREST, true));
                pass.setIndexBuffer(index, order.getIndexType());
                for (int i = 0; i < shown.size(); i++) {
                    Mesh m = shown.get(i);
                    int count = layer == 0 ? m.solidCount : m.waterCount;
                    if (count == 0) continue;
                    pass.setUniform("DynamicTransforms", places.get(i));
                    pass.setVertexBuffer(0, layer == 0 ? m.solid : m.water);
                    pass.drawIndexed(0, 0, count, 1);
                }
            }
        }
        // L'image de la carte graphique est a l'envers : on la retourne
        c.drawTexture(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, 0f, fh, w, h, fw, -fh, fw, fh, 0xFFFFFFFF);
    }
}
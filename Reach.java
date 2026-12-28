package com.elpisclient;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;

import java.util.Arrays;

/** Sous terre, les cartes montrent seulement la grotte ou se trouve le joueur : rien a travers les murs. */
final class Reach {
    private static final int R = 48;
    private static final int UP = 10;
    private static final int DOWN = 22;
    private static final int W = 2 * R + 1;
    private static final int H = UP + DOWN + 1;

    private static boolean[] done = new boolean[W * W * H];
    private static boolean[] next = new boolean[W * W * H];
    private static final int[] QUEUE = new int[W * W * H];
    private static int head;
    private static int tail;
    private static boolean running;
    private static long started;
    // Coin bas du volume : celui du resultat et celui du calcul en cours
    private static int ox;
    private static int oy;
    private static int oz;
    private static int nx;
    private static int ny;
    private static int nz;
    /** Change quand la zone visible change. */
    static int version;

    private Reach() {}

    static void clear() {
        Arrays.fill(done, false);
        running = false;
        started = 0;
        version++;
    }

    /** Avance le parcours, 1 ms au plus par tick. */
    static void tick(ClientWorld world, BlockPos at) {
        if (!running) {
            boolean moved = Math.abs(at.getX() - R - ox) > 3 || Math.abs(at.getZ() - R - oz) > 3 || Math.abs(at.getY() - DOWN - oy) > 1;
            if (!moved && System.currentTimeMillis() - started < 3000) return;
            running = true;
            started = System.currentTimeMillis();
            nx = at.getX() - R;
            ny = at.getY() - DOWN;
            nz = at.getZ() - R;
            Arrays.fill(next, false);
            head = 0;
            tail = 0;
            push(R, DOWN, R);
            push(R, DOWN + 1, R);
        }
        long end = System.nanoTime() + 1_000_000L;
        BlockPos.Mutable p = new BlockPos.Mutable();
        while (head < tail) {
            if ((head & 63) == 0 && System.nanoTime() > end) {
                head += visit(world, p);
                return;
            }
            head += visit(world, p);
        }
        running = false;
        boolean same = nx == ox && ny == oy && nz == oz && Arrays.equals(done, next);
        boolean[] old = done;
        done = next;
        next = old;
        ox = nx;
        oy = ny;
        oz = nz;
        if (!same) version++;
    }

    /** Traite une case de la file. Renvoie toujours 1. */
    private static int visit(ClientWorld world, BlockPos.Mutable p) {
        int i = QUEUE[head];
        int x = i % W, z = i / W % W, y = i / (W * W);
        // Les murs restent dans la file mais ne laissent pas passer
        if (y < H && world.getBlockState(p.set(nx + x, ny + y, nz + z)).isOpaqueFullCube()) {
            next[i] = false;
            return 1;
        }
        push(x + 1, y, z);
        push(x - 1, y, z);
        push(x, y + 1, z);
        push(x, y - 1, z);
        push(x, y, z + 1);
        push(x, y, z - 1);
        return 1;
    }

    private static void push(int x, int y, int z) {
        if (x < 0 || x >= W || y < 0 || y >= H || z < 0 || z >= W) return;
        int i = (y * W + z) * W + x;
        if (next[i]) return;
        next[i] = true;
        QUEUE[tail++] = i;
    }

    /** Une creature derriere un mur de grotte n'apparait pas sur les cartes. */
    static boolean seen(net.minecraft.entity.Entity e) {
        return !MapData.cave || open(e.getBlockX(), e.getBlockY(), e.getBlockZ());
    }

    /** Vrai si le joueur peut rejoindre cette case sans traverser un mur. */
    static boolean open(int x, int y, int z) {
        x -= ox;
        y -= oy;
        z -= oz;
        return x >= 0 && x < W && y >= 0 && y < H && z >= 0 && z < W && done[(y * W + z) * W + x];
    }
}
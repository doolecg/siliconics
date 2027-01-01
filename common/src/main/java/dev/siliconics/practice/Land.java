package dev.siliconics.practice;

import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The forest that the example stations stand in: hills that rise behind the bays and run over their roofs, trees, flowers, a pond and a
 * trail to the places in the woods. It is the same each time, so that nothing the stations need is ever in the way.
 */
final class Land {
    /** The ground that a bay takes up, with its walls, and how its open front lies. */
    record Plot(int west, int east, int north, int south, boolean frontSouth) {
        double from(double x, double z) { return outside(x, z, west, east, north, south); }
        boolean has(int x, int z) { return x >= west && x <= east && z >= north && z <= south; }
        boolean front(int z) { return z == (frontSouth ? south : north); }
    }
    private static final int Y = Builder.Y;
    private static final int STRIP = 32;
    private static final int BEFORE = 46, BEYOND = 26, NORTH = -86, SOUTH = 50, TOP = Y + 34;
    /** Blocks set by the thousand are only sent to the players: nothing beside them has to know. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), AIR = Blocks.AIR.defaultBlockState();
    private static final Block[] PATH = {Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.DIRT_PATH, Blocks.COARSE_DIRT, Blocks.MOSSY_COBBLESTONE, Blocks.GRAVEL};
    private static final Block[] ROAD = {Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.ANDESITE, Blocks.COBBLESTONE};
    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.DANDELION, Blocks.AZURE_BLUET, Blocks.PINK_TULIP, Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY};
    private static final String[] TREES = {"oak", "oak", "oak", "birch", "birch", "fancy_oak"};

    private final Builder b;
    private final List<Plot> plots;
    /** The middle of the street is at z 0 between these. */
    private final int gate, end, kerb, roof;
    private final int west, east;
    /** The trail from the gate round the hills to the places in the woods, as corners. */
    private final int[][] trail;
    /** Round open places: x, z and how wide to each side. */
    private final int[][] glades;
    private final int[] pond;

    /** @param far where the two places in the woods lie, from west to east */
    Land(Builder b, List<Plot> plots, int gate, int end, int kerb, int roof, BlockPos... far) {
        this.b = b;
        this.plots = plots;
        this.gate = gate;
        this.end = end;
        this.kerb = kerb;
        this.roof = roof;
        west = gate - BEFORE;
        east = end + BEYOND;
        int first = far[0].getX(), last = far[1].getX();
        trail = new int[][] {{gate - 14, 0}, {gate - 19, -14}, {gate - 16, -30}, {gate - 2, -44}, {gate + 24, -49}, {first - 22, -46}, {first, -50}, {first + 22, -47}, {last - 14, -51}, {last, far[1].getZ() + 8}};
        glades = new int[][] {{gate - 13, 0, 11}, {first, far[0].getZ(), 13}, {last, far[1].getZ(), 11}};
        pond = new int[] {end - 13, kerb + 13, 9, 6};
    }

    /** How many strips there are for a street between two places. */
    static int strips(int gate, int end) { return (end + BEYOND - gate + BEFORE) / STRIP + 1; }

    BlockPos low() { return new BlockPos(west, Y, NORTH); }
    BlockPos high() { return new BlockPos(east, TOP, SOUTH); }

    // ------------------------------------------------------------------ the shape of the ground
    private static double outside(double x, double z, double west, double east, double north, double south) {
        return Math.hypot(Math.max(0, Math.max(west - x, x - east)), Math.max(0, Math.max(north - z, z - south)));
    }
    private double toTrail(double x, double z) {
        double least = Double.MAX_VALUE;
        for (int i = 1; i < trail.length; i++) {
            double ax = trail[i - 1][0], az = trail[i - 1][1], dx = trail[i][0] - ax, dz = trail[i][1] - az;
            double along = Mth.clamp(((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz), 0, 1);
            least = Math.min(least, Math.hypot(x - ax - along * dx, z - az - along * dz));
        }
        // It winds a little.
        return least + 0.7 * Math.sin(x * 0.3 + z * 0.2);
    }
    /** Below 1 in the pond, and more the further away. */
    private double toPond(double x, double z) { return Math.hypot((x - pond[0]) / pond[2], (z - pond[1]) / pond[3]); }
    /** How far it is to the next place that has to stay flat. */
    private double open(double x, double z) {
        double least = Math.min(outside(x, z, gate - 13, end, -kerb, kerb), toTrail(x, z) - 1.5);
        for (int[] g : glades) least = Math.min(least, Math.hypot(x - g[0], z - g[1]) - g[2]);
        return Math.min(least, (toPond(x, z) - 1) * pond[3] - 1);
    }
    /** How many blocks the ground is higher than the street. */
    private int hill(int x, int z) {
        double bay = Double.MAX_VALUE;
        for (Plot p : plots) bay = Math.min(bay, p.from(x, z));
        double rolling = 2.6 + 2 * Math.sin(x * 0.083 + z * 0.05) + 2 * Math.sin(z * 0.11 - x * 0.047 + 2) + 0.7 * Math.sin(x * 0.31 + z * 0.23);
        // It meets the roof of a bay and falls away from there.
        double high = Math.max(rolling, roof - Y + 2 - 0.42 * bay + 0.6 * Math.sin(x * 0.37 + z * 0.29));
        double edge = Math.min(Math.min(x - west, east - x), Math.min(z - NORTH, SOUTH - z));
        return (int) Math.round(Mth.clamp(Math.min(high, Math.min((open(x, z) - 1) * 0.9, edge * 0.45)), 0, roof - Y + 2));
    }

    // ------------------------------------------------------------------ building it
    private void set(int x, int y, int z, BlockState state) { b.level.setBlock(new BlockPos(x, y, z), state, QUIET); }
    private void set(int x, int y, int z, Block block) { set(x, y, z, block.defaultBlockState()); }
    private static Block any(Random r, Block[] of) { return of[r.nextInt(of.length)]; }

    /** The ground between two lines across the street, with what grows on it. */
    void strip(int number) {
        Random r = new Random(7 + number);
        for (int x = west + number * STRIP; x < Math.min(east + 1, west + (number + 1) * STRIP); x++) {
            for (int z = NORTH; z <= SOUTH; z++) column(r, x, z);
        }
    }
    private void column(Random r, int x, int z) {
        for (Plot p : plots) {
            if (!p.has(x, z)) continue;
            set(x, Y - 1, z, GRASS);
            // Its roof carries on the hill behind it, and bushes stand along the front.
            if (!p.front(z)) {
                set(x, roof + 1, z, GRASS);
                grow(r, x, roof + 2, z);
            } else if (r.nextInt(3) == 0) leaves(r, x, roof + 1, z);
            return;
        }
        if (x >= gate - 5 && x <= end && Math.abs(z) <= kerb) {
            street(r, x, z);
            return;
        }
        double water = toPond(x, z);
        if (water < 1) {
            set(x, Y - 2, z, water < 0.7 ? Blocks.CLAY : Blocks.SAND);
            set(x, Y - 1, z, Blocks.WATER);
            if (r.nextInt(9) == 0) set(x, Y, z, Blocks.LILY_PAD);
            return;
        }
        // From the first glade a path leads to the gate, and the end of the tunnel stands on open ground.
        boolean flat = toTrail(x, z) < 1.6 || x >= glades[0][0] && x < gate && Math.abs(z) < 3 || Math.hypot(x - glades[2][0], (z - glades[2][1]) * 1.2) < 9;
        int high = flat ? 0 : hill(x, z);
        for (int y = Y - 1; y < Y - 1 + high; y++) set(x, y, z, DIRT);
        if (flat) set(x, Y - 1, z, any(r, PATH));
        else {
            set(x, Y - 1 + high, z, GRASS);
            if (water < 1.25 && high == 0 && r.nextInt(3) == 0) {
                set(x, Y, z, Blocks.SUGAR_CANE);
                set(x, Y + 1, z, Blocks.SUGAR_CANE);
            } else grow(r, x, Y + high, z);
        }
    }
    /** Old stones down the middle, and grass with flowers along both sides. */
    private void street(Random r, int x, int z) {
        int side = Math.abs(z);
        if (side == kerb) set(x, Y - 1, z, Blocks.POLISHED_ANDESITE);
        else if (side == kerb - 1) {
            set(x, Y - 1, z, GRASS);
            if (r.nextInt(5) < 2) set(x, Y, z, r.nextInt(3) == 0 ? flower(x, z) : Blocks.GRASS);
        } else set(x, Y - 1, z, any(r, ROAD));
    }
    /** Each kind of flower keeps to its own part of the forest. */
    private static Block flower(int x, int z) { return FLOWERS[Math.floorMod((int) Math.floor(x / 11.0 + 0.6 * Math.sin(z * 0.2)) * 3 + Math.floorDiv(z, 13) * 5, FLOWERS.length)]; }
    private void grow(Random r, int x, int y, int z) {
        double patch = Math.sin(x * 0.42 + 1) * Math.cos(z * 0.37) + 0.8 * r.nextDouble();
        int what = r.nextInt(100);
        if (patch > 1.05 && what < 60) set(x, y, z, flower(x, z));
        else if (what < 26) set(x, y, z, Blocks.GRASS);
        else if (what < 29) set(x, y, z, Blocks.FERN);
        else if (what < 31) {
            leaves(r, x, y, z);
            if (r.nextInt(3) == 0) leaves(r, x, y + 1, z);
        }
    }
    private void leaves(Random r, int x, int y, int z) {
        set(x, y, z, (r.nextInt(3) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES).defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true));
    }

    /** Trees where nothing has to stay open, and lanterns along the trail. */
    void trees() {
        Random r = new Random(11);
        int apart = 6;
        for (int gx = west + 2; gx < east - 2; gx += apart) {
            for (int gz = NORTH + 2; gz < SOUTH - 2; gz += apart) {
                int x = gx + r.nextInt(apart - 1), z = gz + r.nextInt(apart - 1);
                String tree = TREES[r.nextInt(TREES.length)];
                if (r.nextInt(6) == 0 || open(x, z) < 4 || plots.stream().anyMatch(p -> p.from(x, z) < 4)) continue;
                b.run("place feature minecraft:%s %d %d %d".formatted(tree, x, Y + hill(x, z), z));
            }
        }
        for (int i = 1; i < trail.length - 1; i++) lantern(trail[i][0] + 3, trail[i][1] + (i < 3 ? 0 : 3));
        lantern(pond[0] - pond[2] - 2, pond[1] - 3);
        lantern(pond[0] + pond[2] + 1, pond[1] - 3);
    }
    void lantern(int x, int z) {
        for (int y = Y; y < Y + 5; y++) set(x, y, z, AIR);
        set(x, Y - 1, z, GRASS);
        set(x, Y, z, Blocks.SPRUCE_FENCE);
        set(x, Y + 1, z, Blocks.SPRUCE_FENCE);
        set(x, Y + 2, z, Blocks.LANTERN);
    }
}

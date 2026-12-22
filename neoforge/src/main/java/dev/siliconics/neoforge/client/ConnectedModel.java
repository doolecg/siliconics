package dev.siliconics.neoforge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.core.clean.Joined;
import dev.siliconics.core.look.Relief;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.apache.commons.lang3.mutable.MutableObject;
import org.joml.Vector3f;

/**
 * A block whose faces run on into neighbouring blocks of the same kind, chosen quarter by quarter. The frame around a joined area
 * stands out from it.
 */
public final class ConnectedModel implements DynamicBlockStateModel {
    /**
     * The texture may be a plain identifier or, as vanilla glass declares it, a sprite with force_translucent.
     *
     * @param relief how far each of the sixteen rows inside the frame lies behind it
     * @param glow the parts that give light, as left, top, right and bottom, by the name of the tile in lower case
     */
    public record Unbaked(Material texture, List<Double> relief, Map<String, List<List<Integer>>> glow) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Material.CODEC.fieldOf("texture").forGetter(Unbaked::texture),
                Codec.DOUBLE.listOf(16, 16).fieldOf("relief").forGetter(Unbaked::relief),
                Codec.unboundedMap(Codec.STRING, Codec.INT.listOf(4, 4).listOf()).optionalFieldOf("glow", Map.of()).forGetter(Unbaked::glow)).apply(i, Unbaked::new));
        @Override public MapCodec<Unbaked> codec() { return CODEC; }
        @Override public void resolveDependencies(ResolvableModel.Resolver resolver) {}
        @Override public BlockStateModel bake(ModelBaker baker) { return new ConnectedModel(baker, texture, relief, glow); }
    }

    /** Which way a face's texture runs: the world direction of increasing u and of increasing v. */
    private record Axes(Direction face, Direction right, Direction down) {}
    private static final List<Axes> FACES = List.of(
            new Axes(Direction.DOWN, Direction.EAST, Direction.NORTH),
            new Axes(Direction.UP, Direction.EAST, Direction.SOUTH),
            new Axes(Direction.NORTH, Direction.WEST, Direction.DOWN),
            new Axes(Direction.SOUTH, Direction.EAST, Direction.DOWN),
            new Axes(Direction.WEST, Direction.SOUTH, Direction.DOWN),
            new Axes(Direction.EAST, Direction.NORTH, Direction.DOWN));
    private static final int TILES = Joined.Tile.values().length;

    private record Key(ConnectedModel model, long tiles) {}

    // Every quad is baked up front, because chunks are meshed on several threads and the baker is not made for that.
    private final List<List<List<List<BakedQuad>>>> quarters = new ArrayList<>();
    private final List<List<List<BakedQuad>>> whole = new ArrayList<>();
    private final Cache<Long, BlockStateModelPart> parts = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();
    private final Material.Baked particle;
    private final int materialFlags;

    private ConnectedModel(ModelBaker baker, Material texture, List<Double> relief, Map<String, List<List<Integer>>> glow) {
        Material.Baked[] materials = new Material.Baked[TILES];
        for (Joined.Tile t : Joined.Tile.values()) {
            materials[t.ordinal()] = baker.materials().get(texture.withSuffix(t.suffix()), () -> "siliconics connected");
        }
        particle = materials[Joined.Tile.BASE.ordinal()];
        for (Axes a : FACES) {
            List<List<BakedQuad>> all = new ArrayList<>();
            List<List<List<BakedQuad>>> parts = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
            for (Joined.Tile t : Joined.Tile.values()) {
                Relief.Depth depth = (u, v) -> t.frame(u, v) ? 0 : relief.get(Math.floorMod(v, 16));
                List<List<Integer>> lamps = glow.getOrDefault(t.name().toLowerCase(Locale.ROOT), List.of());
                Relief.Lit lit = (u, v) -> lamps.stream().anyMatch(l -> u >= l.get(0) && v >= l.get(1) && u < l.get(2) && v < l.get(3));
                Material.Baked material = materials[t.ordinal()];
                all.add(quads(baker, a, Relief.cut(0, 0, 16, 16, depth, lit), material));
                for (int q = 0; q < 4; q++) {
                    int u = (q & 1) * 8, v = (q >> 1) * 8;
                    parts.get(q).add(quads(baker, a, Relief.cut(u, v, u + 8, v + 8, depth, lit), material));
                }
            }
            whole.add(all);
            quarters.add(parts);
        }
        materialFlags = part(0).materialFlags();
    }

    private static List<BakedQuad> quads(ModelBaker baker, Axes a, List<Relief.Piece> pieces, Material.Baked material) {
        return pieces.stream().map(p -> quad(baker, a, p, material)).toList();
    }

    private static BakedQuad quad(ModelBaker baker, Axes a, Relief.Piece p, Material.Baked material) {
        Vector3f from = new Vector3f(), to = new Vector3f();
        span(from, to, a.right(), p.u0(), p.u1());
        span(from, to, a.down(), p.v0(), p.v1());
        span(from, to, a.face().getOpposite(), p.near(), p.far());
        Direction side = switch (p.edge()) {
            case FRONT -> a.face();
            case LEFT -> a.right().getOpposite();
            case RIGHT -> a.right();
            case UP -> a.down().getOpposite();
            case DOWN -> a.down();
        };
        double[] uv = p.picture();
        // The strip of picture on a wall runs along the wall. On some sides that is across the way the game lays pictures.
        boolean upright = p.edge() == Relief.Edge.LEFT || p.edge() == Relief.Edge.RIGHT;
        Direction.Axis along = (upright ? a.down() : a.right()).getAxis();
        boolean straight = p.edge() == Relief.Edge.FRONT || (FACES.get(side.ordinal()).down().getAxis() == along) == upright;
        CuboidFace face = new CuboidFace(null, -1, "", new CuboidFace.UVs((float) uv[0], (float) uv[1], (float) uv[2], (float) uv[3]),
                straight ? com.mojang.math.Quadrant.R0 : com.mojang.math.Quadrant.R90, p.lit() ? BoxStateModel.GLOW : null, new MutableObject<>());
        return FaceBakery.bakeQuad(baker, from, to, face, material, side, BlockModelRotation.IDENTITY, null, p.lit() ? Direction.UP : null, 0);
    }

    /** Sets one direction of a box, from distances counted along it. */
    private static void span(Vector3f from, Vector3f to, Direction along, double low, double high) {
        int axis = along.getAxis().ordinal();
        boolean up = along.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        from.setComponent(axis, (float) (up ? low : 16 - high));
        to.setComponent(axis, (float) (up ? high : 16 - low));
    }

    /** The tile of every quarter of every face, as a base-5 number, and then whether the same block is in front of each face. Both fit in a long. */
    private static long tiles(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int same = 0;
        for (int i = 0; i < 27; i++) {
            at.setWithOffset(pos, i % 3 - 1, i / 3 % 3 - 1, i / 9 - 1);
            if (level.getBlockState(at).getBlock() == block) same |= 1 << i;
        }
        long key = 0;
        for (Axes a : FACES) {
            int front = offset(a.face());
            for (int q = 0; q < 4; q++) {
                int side = (q & 1) == 0 ? -offset(a.right()) : offset(a.right());
                int vertical = q >> 1 == 0 ? -offset(a.down()) : offset(a.down());
                key = key * TILES + Joined.tile(joins(same, side, front), joins(same, vertical, front),
                        joins(same, side + vertical, front)).ordinal();
            }
        }
        // A joined face lies behind its frame, so it can be seen past the edge of another block that stands against it.
        for (Axes a : FACES) key = key * 2 + (same >> (13 + offset(a.face())) & 1);
        return key;
    }

    private static int offset(Direction d) { return d.getStepX() + 3 * d.getStepY() + 9 * d.getStepZ(); }

    // A neighbour with a same block standing in front of it hides its own face, so there is nothing to run on into.
    private static boolean joins(int same, int neighbour, int front) {
        int centre = 13;
        return (same >> (centre + neighbour) & 1) != 0 && (same >> (centre + neighbour + front) & 1) == 0;
    }

    private BlockStateModelPart part(long tiles) {
        QuadCollection.Builder quads = new QuadCollection.Builder();
        long covered = tiles & 63, rest = tiles >> 6;
        // The key was built first face first, so it unpacks from the last one.
        for (int f = FACES.size() - 1; f >= 0; f--) {
            int[] tile = new int[4];
            for (int q = 3; q >= 0; q--) {
                tile[q] = (int) (rest % TILES);
                rest /= TILES;
            }
            boolean hidden = (covered >> (FACES.size() - 1 - f) & 1) != 0;
            if (tile[0] == tile[1] && tile[0] == tile[2] && tile[0] == tile[3]) {
                add(quads, f, tile[0] != Joined.Tile.BASE.ordinal() && !hidden, whole.get(f).get(tile[0]));
            } else {
                for (int q = 0; q < 4; q++) add(quads, f, !hidden, quarters.get(f).get(q).get(tile[q]));
            }
        }
        return new SimpleModelWrapper(quads.build(), true, particle);
    }

    private static void add(QuadCollection.Builder quads, int face, boolean always, List<BakedQuad> some) {
        for (BakedQuad q : some) if (always) quads.addUnculledFace(q); else quads.addCulledFace(FACES.get(face).face(), q);
    }

    @Override public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> output) {
        long tiles = tiles(level, pos, state);
        BlockStateModelPart part = parts.getIfPresent(tiles);
        if (part == null) parts.put(tiles, part = part(tiles));
        output.add(part);
    }

    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return new Key(this, tiles(level, pos, state));
    }
    @Override public Material.Baked particleMaterial() { return particle; }
    @Override public int materialFlags() { return materialFlags; }
}

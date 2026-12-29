package dev.siliconics.forge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.siliconics.core.clean.Joined;
import dev.siliconics.core.look.Relief;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.JsonUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.jspecify.annotations.Nullable;

/**
 * A block whose faces run on into neighbouring blocks of the same kind, chosen quarter by quarter. The frame around a joined area
 * stands out from it.
 */
final class ConnectedModel extends OwnModel {
    /** What a model file says: the texture, how far each of the sixteen rows inside the frame lies behind it, and which parts give light. */
    record Geometry(ResourceLocation texture, List<Double> relief, Map<String, List<List<Integer>>> glow) {
        static Geometry read(JsonObject json) {
            var rows = JsonUtils.getJsonArray(json, "relief");
            if (rows.size() != 16) throw new JsonParseException("relief needs 16 rows, not " + rows.size());
            List<Double> relief = new ArrayList<>();
            rows.forEach(r -> relief.add(r.getAsDouble()));
            Map<String, List<List<Integer>>> glow = new LinkedHashMap<>();
            if (json.has("glow")) {
                for (var e : JsonUtils.getJsonObject(json, "glow").entrySet()) {
                    List<List<Integer>> rects = new ArrayList<>();
                    for (var r : e.getValue().getAsJsonArray()) {
                        var a = r.getAsJsonArray();
                        rects.add(List.of(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()));
                    }
                    glow.put(e.getKey(), List.copyOf(rects));
                }
            }
            return new Geometry(new ResourceLocation(JsonUtils.getString(json, "texture")), List.copyOf(relief), Map.copyOf(glow));
        }
        List<ResourceLocation> textures() { return joined(texture); }
    }
    /** The five pictures of a texture that joins up. */
    static List<ResourceLocation> joined(ResourceLocation texture) {
        List<ResourceLocation> out = new ArrayList<>();
        for (Joined.Tile t : Joined.Tile.values()) out.add(new ResourceLocation(texture.getNamespace(), texture.getPath() + t.suffix()));
        return out;
    }

    /** Which way a face's texture runs: the world direction of increasing u and of increasing v. */
    record Axes(EnumFacing face, EnumFacing right, EnumFacing down) {}
    static final List<Axes> FACES = List.of(
            new Axes(EnumFacing.DOWN, EnumFacing.EAST, EnumFacing.NORTH),
            new Axes(EnumFacing.UP, EnumFacing.EAST, EnumFacing.SOUTH),
            new Axes(EnumFacing.NORTH, EnumFacing.WEST, EnumFacing.DOWN),
            new Axes(EnumFacing.SOUTH, EnumFacing.EAST, EnumFacing.DOWN),
            new Axes(EnumFacing.WEST, EnumFacing.SOUTH, EnumFacing.DOWN),
            new Axes(EnumFacing.EAST, EnumFacing.NORTH, EnumFacing.DOWN));
    static final int TILES = Joined.Tile.values().length;

    // Every quad is baked up front, so that meshing chunks on several threads only picks among them.
    private final List<List<List<List<BakedQuad>>>> quarters = new ArrayList<>();
    private final List<List<List<BakedQuad>>> whole = new ArrayList<>();
    private final Cache<Long, Quads> parts = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();

    ConnectedModel(Function<ResourceLocation, TextureAtlasSprite> sprites, Geometry from, BlockRenderLayer layer, ItemCameraTransforms transforms) {
        super(layer, sprites.apply(from.textures().get(Joined.Tile.BASE.ordinal())), transforms);
        List<TextureAtlasSprite> materials = from.textures().stream().map(sprites).toList();
        for (Axes a : FACES) {
            List<List<BakedQuad>> all = new ArrayList<>();
            List<List<List<BakedQuad>>> parts = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
            for (Joined.Tile t : Joined.Tile.values()) {
                Relief.Depth depth = (u, v) -> t.frame(u, v) ? 0 : from.relief.get(Math.floorMod(v, 16));
                List<List<Integer>> lamps = from.glow.getOrDefault(t.name().toLowerCase(Locale.ROOT), List.of());
                Relief.Lit lit = (u, v) -> lamps.stream().anyMatch(l -> u >= l.get(0) && v >= l.get(1) && u < l.get(2) && v < l.get(3));
                TextureAtlasSprite material = materials.get(t.ordinal());
                all.add(quads(a, Relief.cut(0, 0, 16, 16, depth, lit), material));
                for (int q = 0; q < 4; q++) {
                    int u = (q & 1) * 8, v = (q >> 1) * 8;
                    parts.get(q).add(quads(a, Relief.cut(u, v, u + 8, v + 8, depth, lit), material));
                }
            }
            whole.add(all);
            quarters.add(parts);
        }
    }

    private static List<BakedQuad> quads(Axes a, List<Relief.Piece> pieces, TextureAtlasSprite material) {
        return pieces.stream().map(p -> quad(a, p, material)).toList();
    }

    static BakedQuad quad(Axes a, Relief.Piece p, TextureAtlasSprite material) {
        double[] from = new double[3], to = new double[3];
        span(from, to, a.right(), p.u0(), p.u1());
        span(from, to, a.down(), p.v0(), p.v1());
        span(from, to, a.face().getOpposite(), p.near(), p.far());
        EnumFacing side = switch (p.edge()) {
            case FRONT -> a.face();
            case LEFT -> a.right().getOpposite();
            case RIGHT -> a.right();
            case UP -> a.down().getOpposite();
            case DOWN -> a.down();
        };
        double[] uv = p.picture();
        // The strip of picture on a wall runs along the wall. On some sides that is across the way the game lays pictures.
        boolean upright = p.edge() == Relief.Edge.LEFT || p.edge() == Relief.Edge.RIGHT;
        EnumFacing.Axis along = (upright ? a.down() : a.right()).getAxis();
        boolean straight = p.edge() == Relief.Edge.FRONT || (FACES.get(side.ordinal()).down().getAxis() == along) == upright;
        return QuadMaker.make(QuadMaker.vector(from[0], from[1], from[2]), QuadMaker.vector(to[0], to[1], to[2]), new float[] {(float) uv[0], (float) uv[1], (float) uv[2], (float) uv[3]}, straight ? 0 : 90, -1,
                material, side, ModelRotation.X0_Y0, null, true, p.lit());
    }

    /** Sets one direction of a box, from distances counted along it. */
    private static void span(double[] from, double[] to, EnumFacing along, double low, double high) {
        int axis = along.getAxis().ordinal();
        boolean up = along.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
        from[axis] = up ? low : 16 - high;
        to[axis] = up ? high : 16 - low;
    }

    /** The tile of every quarter of every face, as a base-5 number, and then whether the same block is in front of each face. Both fit in a long. */
    static long tiles(IBlockAccess level, BlockPos pos, IBlockState state) {
        Block block = state.getBlock();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int same = 0;
        for (int i = 0; i < 27; i++) {
            at.setPos(pos.getX() + i % 3 - 1, pos.getY() + i / 3 % 3 - 1, pos.getZ() + i / 9 - 1);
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

    private static int offset(EnumFacing d) { return d.getXOffset() + 3 * d.getYOffset() + 9 * d.getZOffset(); }

    // A neighbour with a same block standing in front of it hides its own face, so there is nothing to run on into.
    private static boolean joins(int same, int neighbour, int front) {
        int centre = 13;
        return (same >> (centre + neighbour) & 1) != 0 && (same >> (centre + neighbour + front) & 1) == 0;
    }

    private Quads part(long tiles) {
        Quads quads = new Quads();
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
        return quads.done();
    }

    private static void add(Quads quads, int face, boolean always, List<BakedQuad> some) {
        for (BakedQuad q : some) quads.add(always ? null : FACES.get(face).face(), q);
    }

    @Override Object look(IBlockState state, IBlockAccess level, BlockPos pos) { return tiles(level, pos, state); }
    @Override Quads quads(@Nullable Object look) {
        // Without a place, as when drawn on its own, the block shows no joins.
        Long key = look instanceof Long tiles ? tiles : 0L;
        Quads part = parts.getIfPresent(key);
        if (part == null) parts.put(key, part = part(key));
        return part;
    }
}

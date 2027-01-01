package dev.siliconics.forge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.gson.JsonParseException;
import dev.siliconics.Siliconics;
import dev.siliconics.core.clean.Joined;
import dev.siliconics.core.look.Relief;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.RenderTypeGroup;
import net.minecraftforge.client.model.ForgeFaceData;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * A block whose faces run on into neighbouring blocks of the same kind, chosen quarter by quarter. The frame around a joined area
 * stands out from it.
 */
public final class ConnectedModel implements IDynamicBakedModel {
    /** Reads a model file that names the texture and, for each of the sixteen rows inside the frame, how far it lies behind it. */
    public static final IGeometryLoader<Geometry> LOADER = (json, context) -> {
        var rows = GsonHelper.getAsJsonArray(json, "relief");
        if (rows.size() != 16) throw new JsonParseException("relief needs 16 rows, not " + rows.size());
        List<Double> relief = new ArrayList<>();
        rows.forEach(r -> relief.add(r.getAsDouble()));
        Map<String, List<List<Integer>>> glow = new LinkedHashMap<>();
        if (json.has("glow")) {
            for (var e : GsonHelper.getAsJsonObject(json, "glow").entrySet()) {
                List<List<Integer>> rects = new ArrayList<>();
                for (var r : e.getValue().getAsJsonArray()) {
                    var a = r.getAsJsonArray();
                    rects.add(List.of(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()));
                }
                glow.put(e.getKey(), List.copyOf(rects));
            }
        }
        return new Geometry(new ResourceLocation(GsonHelper.getAsString(json, "texture")), List.copyOf(relief), Map.copyOf(glow));
    };

    public record Geometry(ResourceLocation texture, List<Double> relief, Map<String, List<List<Integer>>> glow) implements IUnbakedGeometry<Geometry> {
        @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides, ResourceLocation model) {
            RenderTypeGroup group = context.getRenderTypeHint() == null ? RenderTypeGroup.EMPTY : context.getRenderType(context.getRenderTypeHint());
            return new ConnectedModel(t -> sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, texture.withSuffix(t.suffix()))), relief, glow,
                    group.isEmpty() ? null : ChunkRenderTypeSet.of(group.block()));
        }
    }

    /** Which way a face's texture runs: the world direction of increasing u and of increasing v. */
    record Axes(Direction face, Direction right, Direction down) {}
    static final List<Axes> FACES = List.of(
            new Axes(Direction.DOWN, Direction.EAST, Direction.NORTH),
            new Axes(Direction.UP, Direction.EAST, Direction.SOUTH),
            new Axes(Direction.NORTH, Direction.WEST, Direction.DOWN),
            new Axes(Direction.SOUTH, Direction.EAST, Direction.DOWN),
            new Axes(Direction.WEST, Direction.SOUTH, Direction.DOWN),
            new Axes(Direction.EAST, Direction.NORTH, Direction.DOWN));
    static final int TILES = Joined.Tile.values().length;

    private static final ModelProperty<Long> TILES_HERE = new ModelProperty<>();
    private static final FaceBakery FACE_BAKERY = new FaceBakery();
    private static final ForgeFaceData GLOW = new ForgeFaceData(0xFFFFFFFF, 15, 15, false);
    /** What the baker names in an error about one of these quads. */
    private static final ResourceLocation NAME = Siliconics.id("connected");

    /** The quads of one way of joining, by the side they are culled against; the last list is never culled. */
    private record Part(List<List<BakedQuad>> sides) {}

    // Every quad is baked up front, so that meshing chunks on several threads only picks among them.
    private final List<List<List<List<BakedQuad>>>> quarters = new ArrayList<>();
    private final List<List<List<BakedQuad>>> whole = new ArrayList<>();
    private final Cache<Long, Part> parts = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();
    private final TextureAtlasSprite particle;
    private final @Nullable ChunkRenderTypeSet renderTypes;

    private ConnectedModel(Function<Joined.Tile, TextureAtlasSprite> sprites, List<Double> relief, Map<String, List<List<Integer>>> glow, @Nullable ChunkRenderTypeSet renderTypes) {
        this.renderTypes = renderTypes;
        TextureAtlasSprite[] materials = new TextureAtlasSprite[TILES];
        for (Joined.Tile t : Joined.Tile.values()) materials[t.ordinal()] = sprites.apply(t);
        particle = materials[Joined.Tile.BASE.ordinal()];
        for (Axes a : FACES) {
            List<List<BakedQuad>> all = new ArrayList<>();
            List<List<List<BakedQuad>>> parts = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
            for (Joined.Tile t : Joined.Tile.values()) {
                Relief.Depth depth = (u, v) -> t.frame(u, v) ? 0 : relief.get(Math.floorMod(v, 16));
                List<List<Integer>> lamps = glow.getOrDefault(t.name().toLowerCase(Locale.ROOT), List.of());
                Relief.Lit lit = (u, v) -> lamps.stream().anyMatch(l -> u >= l.get(0) && v >= l.get(1) && u < l.get(2) && v < l.get(3));
                TextureAtlasSprite material = materials[t.ordinal()];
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
        BlockElementFace face = new BlockElementFace(null, -1, "", new BlockFaceUV(new float[] {(float) uv[0], (float) uv[1], (float) uv[2], (float) uv[3]}, straight ? 0 : 90), p.lit() ? GLOW : null);
        return FACE_BAKERY.bakeQuad(from, to, face, material, side, BlockModelRotation.X0_Y0, null, !p.lit(), NAME);
    }

    /** Sets one direction of a box, from distances counted along it. */
    private static void span(Vector3f from, Vector3f to, Direction along, double low, double high) {
        int axis = along.getAxis().ordinal();
        boolean up = along.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        from.setComponent(axis, (float) (up ? low : 16 - high));
        to.setComponent(axis, (float) (up ? high : 16 - low));
    }

    /** The tile of every quarter of every face, as a base-5 number, and then whether the same block is in front of each face. Both fit in a long. */
    static long tiles(BlockAndTintGetter level, BlockPos pos, BlockState state) {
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

    private Part part(long tiles) {
        List<List<BakedQuad>> quads = new ArrayList<>();
        for (int i = 0; i <= FACES.size(); i++) quads.add(new ArrayList<>());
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
        return new Part(quads.stream().map(List::copyOf).toList());
    }

    private static void add(List<List<BakedQuad>> quads, int face, boolean always, List<BakedQuad> some) {
        quads.get(always ? FACES.size() : FACES.get(face).face().ordinal()).addAll(some);
    }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data.derive().with(TILES_HERE, tiles(level, pos, state)).build();
    }

    @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType renderType) {
        Long tiles = data.get(TILES_HERE);
        // Without a place, as when drawn on its own, the block shows no joins.
        long key = tiles == null ? 0 : tiles;
        Part part = parts.getIfPresent(key);
        if (part == null) parts.put(key, part = part(key));
        return part.sides().get(side == null ? FACES.size() : side.ordinal());
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return renderTypes != null ? renderTypes : IDynamicBakedModel.super.getRenderTypes(state, random, data);
    }
    @Override public boolean useAmbientOcclusion() { return true; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return true; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return particle; }
    @Override public ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }
    @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
}

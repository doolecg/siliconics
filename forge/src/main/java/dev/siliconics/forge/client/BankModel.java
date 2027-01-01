package dev.siliconics.forge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.siliconics.core.Side;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.core.bank.Windows.Pane;
import dev.siliconics.core.clean.Joined;
import dev.siliconics.core.look.Relief;
import dev.siliconics.energy.BankEntity;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.RenderTypeGroup;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.client.model.geometry.IGeometryBakingContext;
import net.minecraftforge.client.model.geometry.IGeometryLoader;
import net.minecraftforge.client.model.geometry.IUnbakedGeometry;
import org.jspecify.annotations.Nullable;

/**
 * A power bank: steel that joins up with the blocks round it, and in it the part of a window that this block shows. The level
 * behind the glass is not in here, because it moves.
 */
public final class BankModel implements IDynamicBakedModel {
    /**
     * @param side the steel of the upright sides, {@code vent} that of its lowest row and {@code lid} that of the top and the bottom, each as five joined pictures
     * @param frame round a window, {@code recess} on the inner sides of that and {@code back} behind the glass
     * @param glass the glints in its upper left and lower right corner, which go into the same corners of a window
     */
    public record Geometry(ResourceLocation side, ResourceLocation vent, ResourceLocation lid, ResourceLocation frame, ResourceLocation recess, ResourceLocation back,
            ResourceLocation glass) implements IUnbakedGeometry<Geometry> {
        @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides, ResourceLocation model) {
            RenderTypeGroup group = context.getRenderTypeHint() == null ? RenderTypeGroup.EMPTY : context.getRenderType(context.getRenderTypeHint());
            return new BankModel(t -> sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, t)), this, group.isEmpty() ? null : ChunkRenderTypeSet.of(group.block()));
        }
    }
    public static final IGeometryLoader<Geometry> LOADER = (json, context) -> {
        Function<String, ResourceLocation> picture = name -> new ResourceLocation(GsonHelper.getAsString(json, name));
        return new Geometry(picture.apply("side"), picture.apply("vent"), picture.apply("lid"), picture.apply("frame"), picture.apply("recess"), picture.apply("back"), picture.apply("glass"));
    };

    private static final ModelProperty<Key> KEY = new ModelProperty<>();

    /** Sixteenths behind the outer edge of the bank. The level lies between the glass and the back. */
    private static final double GLASS = 1, BACK = 2.5;
    /** Pixels of the glint in the upper corner and of the one in the lower corner, and the smallest pane that has room for both. */
    private static final int UPPER = 6, LOWER = 4, BOTH_WIDE = 8, BOTH_HIGH = 10;
    /** The middle of the picture of the frame. Its corners are darker, which would show as specks along a frame of one pixel. */
    private static final double[] MIDDLE = {7, 7, 9, 9};

    /** Where a vent begins and ends across its block. */
    private static final int VENT_FROM = 3, VENT_TO = 13;

    private record Key(long tiles, Map<Side, Pane> panes) {}
    /** The quads by the side they are culled against; the last list is never culled. */
    private record Part(List<List<BakedQuad>> sides) {
        Part() { this(new ArrayList<>()); for (int i = 0; i <= Direction.values().length; i++) sides.add(new ArrayList<>()); }
        void addCulledFace(Direction d, BakedQuad q) { sides.get(d.ordinal()).add(q); }
        void addUnculledFace(BakedQuad q) { sides.get(sides.size() - 1).add(q); }
    }

    private final TextureAtlasSprite[] side, vent, lid;
    private final TextureAtlasSprite frame, recess, back, glass;
    private final @Nullable ChunkRenderTypeSet renderTypes;
    private final Cache<Key, Part> parts = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();
    /** What a block shows that stands in no world, such as in the pictures of the guidebook. */
    private final Map<Side, Pane> alone;

    private BankModel(Function<ResourceLocation, TextureAtlasSprite> sprites, Geometry from, @Nullable ChunkRenderTypeSet renderTypes) {
        this.renderTypes = renderTypes;
        side = joined(sprites, from.side);
        vent = joined(sprites, from.vent);
        lid = joined(sprites, from.lid);
        frame = sprites.apply(from.frame);
        recess = sprites.apply(from.recess);
        back = sprites.apply(from.back);
        glass = sprites.apply(from.glass);
        Map<Side, Pane> all = new EnumMap<>(Side.class);
        for (Side s : Windows.SIDES) all.put(s, Windows.pane(1, 1));
        alone = Map.copyOf(all);
    }
    private static TextureAtlasSprite[] joined(Function<ResourceLocation, TextureAtlasSprite> sprites, ResourceLocation name) {
        TextureAtlasSprite[] out = new TextureAtlasSprite[ConnectedModel.TILES];
        for (Joined.Tile t : Joined.Tile.values()) out[t.ordinal()] = sprites.apply(name.withSuffix(t.suffix()));
        return out;
    }

    private Part bake(long tiles, Map<Side, Pane> panes) {
        Part quads = new Part();
        List<ConnectedModel.Axes> faces = ConnectedModel.FACES;
        long covered = tiles & 63, rest = tiles >> 6;
        // The key was built first face first, so it unpacks from the last one.
        for (int f = faces.size() - 1; f >= 0; f--) {
            int[] tile = new int[4];
            for (int q = 3; q >= 0; q--) {
                tile[q] = (int) (rest % ConnectedModel.TILES);
                rest /= ConnectedModel.TILES;
            }
            // Behind another block of the bank nobody sees anything.
            if ((covered >> (faces.size() - 1 - f) & 1) != 0) continue;
            ConnectedModel.Axes a = faces.get(f);
            Pane pane = panes.get(Side.ALL[a.face().ordinal()]);
            TextureAtlasSprite[] steel = a.face().getAxis().isVertical() ? lid : vented(tile, pane) ? vent : side;
            if (tile[0] == tile[1] && tile[0] == tile[2] && tile[0] == tile[3]) face(quads, a, pane, 0, 0, 16, steel[tile[0]]);
            else for (int q = 0; q < 4; q++) face(quads, a, pane, (q & 1) * 8, (q >> 1) * 8, 8, steel[tile[q]]);
            if (pane != null) glints(quads, a, pane);
        }
        return quads;
    }

    /** The lowest row of the bank has vents, except where a window would cut through them. */
    private static boolean vented(int[] tile, @Nullable Pane pane) {
        for (int q = 2; q < 4; q++) if (tile[q] != Joined.Tile.BASE.ordinal() && tile[q] != Joined.Tile.H.ordinal()) return false;
        return pane == null || pane.left() - BankEntity.RING >= VENT_TO || pane.right() + BankEntity.RING <= VENT_FROM;
    }

    /** A square part of one side: the steel, and what it has of a window. */
    private void face(Part quads, ConnectedModel.Axes a, @Nullable Pane pane, int u, int v, int size, TextureAtlasSprite steel) {
        // Marks the frame as lit, only to keep it apart from the steel, which is just as deep.
        Relief.Lit ring = (x, y) -> pane != null && !pane.has(x, 15 - y) && frames(pane, x, 15 - y);
        Relief.Depth depth = (x, y) -> pane != null && pane.has(x, 15 - y) ? BACK : 0;
        for (Relief.Piece p : Relief.cut(u, v, u + size, v + size, depth, ring)) {
            if (p.edge() != Relief.Edge.FRONT) quads.addUnculledFace(quad(a, p, p.picture(), recess));
            else if (p.near() == BACK) quads.addUnculledFace(quad(a, p, p.picture(), back));
            else quads.addCulledFace(a.face(), p.lit() ? quad(a, p, MIDDLE, frame) : quad(a, p, p.picture(), steel));
        }
    }
    private static boolean frames(Pane p, int x, int y) {
        int w = BankEntity.RING;
        return x >= p.left() - w && x < p.right() + w && y >= p.bottom() - w && y < p.top() + w;
    }

    private void glints(Part quads, ConnectedModel.Axes a, Pane pane) {
        // From the top down, as pictures run.
        int left = pane.left(), top = 16 - pane.top(), right = pane.right(), foot = 16 - pane.bottom();
        stroke(quads, a, left, top, UPPER, 0);
        if (right - left >= BOTH_WIDE && foot - top >= BOTH_HIGH) stroke(quads, a, right - LOWER, foot - LOWER, LOWER, 16 - LOWER);
    }
    /** The part of a stroke that lies on this block. {@code x} and {@code y} are where the stroke starts, and {@code from} its place in the picture both ways. */
    private void stroke(Part quads, ConnectedModel.Axes a, int x, int y, int size, int from) {
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(16, x + size), y1 = Math.min(16, y + size);
        if (x0 >= x1 || y0 >= y1) return;
        double[] picture = {from + x0 - x, from + y0 - y, from + x1 - x, from + y1 - y};
        quads.addUnculledFace(quad(a, new Relief.Piece(Relief.Edge.FRONT, x0, y0, x1, y1, GLASS, GLASS, picture, false), picture, glass));
    }

    private BakedQuad quad(ConnectedModel.Axes a, Relief.Piece p, double[] picture, TextureAtlasSprite material) {
        return ConnectedModel.quad(a, new Relief.Piece(p.edge(), p.u0(), p.v0(), p.u1(), p.v1(), p.near(), p.far(), picture, false), material);
    }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return data.derive().with(KEY, new Key(ConnectedModel.tiles(level, pos, state), level.getBlockEntity(pos) instanceof BankEntity bank ? bank.panes() : alone)).build();
    }
    @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType renderType) {
        Key key = data.get(KEY);
        if (key == null) key = new Key(0, alone);
        Part part = parts.getIfPresent(key);
        if (part == null) parts.put(key, part = bake(key.tiles, key.panes));
        return side == null ? part.sides.get(part.sides.size() - 1) : part.sides.get(side.ordinal());
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        return renderTypes != null ? renderTypes : IDynamicBakedModel.super.getRenderTypes(state, random, data);
    }
    @Override public boolean useAmbientOcclusion() { return true; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return true; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return side[0]; }
    @Override public ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }
    @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
}

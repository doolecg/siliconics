package dev.siliconics.neoforge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.core.Side;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.core.bank.Windows.Pane;
import dev.siliconics.core.clean.Joined;
import dev.siliconics.core.look.Relief;
import dev.siliconics.energy.BankEntity;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.jspecify.annotations.Nullable;

/**
 * A power bank: steel that joins up with the blocks round it, and in it the part of a window that this block shows. The level
 * behind the glass is not in here, because it moves.
 */
public final class BankModel implements DynamicBlockStateModel {
    /**
     * @param side the steel of the upright sides, {@code vent} that of its lowest row and {@code lid} that of the top and the bottom, each as five joined pictures
     * @param frame round a window, {@code recess} on the inner sides of that and {@code back} behind the glass
     * @param glass the glints in its upper left and lower right corner, which go into the same corners of a window
     */
    public record Unbaked(Material side, Material vent, Material lid, Material frame, Material recess, Material back, Material glass) implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Material.CODEC.fieldOf("side").forGetter(Unbaked::side), Material.CODEC.fieldOf("vent").forGetter(Unbaked::vent), Material.CODEC.fieldOf("lid").forGetter(Unbaked::lid),
                Material.CODEC.fieldOf("frame").forGetter(Unbaked::frame), Material.CODEC.fieldOf("recess").forGetter(Unbaked::recess),
                Material.CODEC.fieldOf("back").forGetter(Unbaked::back), Material.CODEC.fieldOf("glass").forGetter(Unbaked::glass)).apply(i, Unbaked::new));
        @Override public MapCodec<Unbaked> codec() { return CODEC; }
        @Override public void resolveDependencies(ResolvableModel.Resolver resolver) {}
        @Override public BlockStateModel bake(ModelBaker baker) { return new BankModel(baker, this); }
    }

    /** Sixteenths behind the outer edge of the bank. The level lies between the glass and the back. */
    private static final double GLASS = 1, BACK = 2.5;
    /** Pixels of the glint in the upper corner and of the one in the lower corner, and the smallest pane that has room for both. */
    private static final int UPPER = 6, LOWER = 4, BOTH_WIDE = 8, BOTH_HIGH = 10;
    /** The middle of the picture of the frame. Its corners are darker, which would show as specks along a frame of one pixel. */
    private static final double[] MIDDLE = {7, 7, 9, 9};

    /** Where a vent begins and ends across its block. */
    private static final int VENT_FROM = 3, VENT_TO = 13;

    private record Key(BankModel model, long tiles, Map<Side, Pane> panes) {}

    private final ModelBaker baker;
    private final Material.Baked[] side, vent, lid;
    private final Material.Baked frame, recess, back, glass;
    private final int materialFlags;
    private final Cache<Key, BlockStateModelPart> parts = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();
    /** What a block shows that stands in no world, such as in the pictures of the guidebook. */
    private final Map<Side, Pane> alone;

    private BankModel(ModelBaker baker, Unbaked from) {
        this.baker = baker;
        side = joined(from.side);
        vent = joined(from.vent);
        lid = joined(from.lid);
        frame = material(from.frame);
        recess = material(from.recess);
        back = material(from.back);
        glass = material(from.glass);
        Map<Side, Pane> all = new EnumMap<>(Side.class);
        for (Side s : Windows.SIDES) all.put(s, Windows.pane(1, 1));
        alone = Map.copyOf(all);
        materialFlags = bake(0, alone).materialFlags();
    }
    private Material.Baked material(Material m) { return baker.materials().get(m, () -> "siliconics power bank"); }
    private Material.Baked[] joined(Material m) {
        Material.Baked[] out = new Material.Baked[ConnectedModel.TILES];
        for (Joined.Tile t : Joined.Tile.values()) out[t.ordinal()] = material(new Material(m.sprite().withSuffix(t.suffix()), m.forceTranslucent()));
        return out;
    }

    private BlockStateModelPart bake(long tiles, Map<Side, Pane> panes) {
        QuadCollection.Builder quads = new QuadCollection.Builder();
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
            Material.Baked[] steel = a.face().getAxis().isVertical() ? lid : vented(tile, pane) ? vent : side;
            if (tile[0] == tile[1] && tile[0] == tile[2] && tile[0] == tile[3]) face(quads, a, pane, 0, 0, 16, steel[tile[0]]);
            else for (int q = 0; q < 4; q++) face(quads, a, pane, (q & 1) * 8, (q >> 1) * 8, 8, steel[tile[q]]);
            if (pane != null) glints(quads, a, pane);
        }
        return new SimpleModelWrapper(quads.build(), true, side[0]);
    }

    /** The lowest row of the bank has vents, except where a window would cut through them. */
    private static boolean vented(int[] tile, @Nullable Pane pane) {
        for (int q = 2; q < 4; q++) if (tile[q] != Joined.Tile.BASE.ordinal() && tile[q] != Joined.Tile.H.ordinal()) return false;
        return pane == null || pane.left() - BankEntity.RING >= VENT_TO || pane.right() + BankEntity.RING <= VENT_FROM;
    }

    /** A square part of one side: the steel, and what it has of a window. */
    private void face(QuadCollection.Builder quads, ConnectedModel.Axes a, @Nullable Pane pane, int u, int v, int size, Material.Baked steel) {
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

    private void glints(QuadCollection.Builder quads, ConnectedModel.Axes a, Pane pane) {
        // From the top down, as pictures run.
        int left = pane.left(), top = 16 - pane.top(), right = pane.right(), foot = 16 - pane.bottom();
        stroke(quads, a, left, top, UPPER, 0);
        if (right - left >= BOTH_WIDE && foot - top >= BOTH_HIGH) stroke(quads, a, right - LOWER, foot - LOWER, LOWER, 16 - LOWER);
    }
    /** The part of a stroke that lies on this block. {@code x} and {@code y} are where the stroke starts, and {@code from} its place in the picture both ways. */
    private void stroke(QuadCollection.Builder quads, ConnectedModel.Axes a, int x, int y, int size, int from) {
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(16, x + size), y1 = Math.min(16, y + size);
        if (x0 >= x1 || y0 >= y1) return;
        double[] picture = {from + x0 - x, from + y0 - y, from + x1 - x, from + y1 - y};
        quads.addUnculledFace(quad(a, new Relief.Piece(Relief.Edge.FRONT, x0, y0, x1, y1, GLASS, GLASS, picture, false), picture, glass));
    }

    private BakedQuad quad(ConnectedModel.Axes a, Relief.Piece p, double[] picture, Material.Baked material) {
        return ConnectedModel.quad(baker, a, new Relief.Piece(p.edge(), p.u0(), p.v0(), p.u1(), p.v1(), p.near(), p.far(), picture, false), material);
    }

    private Key key(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return new Key(this, ConnectedModel.tiles(level, pos, state), level.getBlockEntity(pos) instanceof BankEntity bank ? bank.panes() : alone);
    }
    @Override public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> output) {
        Key key = key(level, pos, state);
        BlockStateModelPart part = parts.getIfPresent(key);
        if (part == null) parts.put(key, part = bake(key.tiles, key.panes));
        output.add(part);
    }
    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return key(level, pos, state); }
    @Override public Material.Baked particleMaterial() { return side[0]; }
    @Override public int materialFlags() { return materialFlags; }
}

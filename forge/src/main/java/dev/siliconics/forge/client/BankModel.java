package dev.siliconics.forge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.gson.JsonObject;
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
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.JsonUtils;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.jspecify.annotations.Nullable;

/**
 * A power bank: steel that joins up with the blocks round it, and in it the part of a window that this block shows. The level
 * behind the glass is not in here, because it moves.
 */
final class BankModel extends OwnModel {
    /**
     * @param side the steel of the upright sides, {@code vent} that of its lowest row and {@code lid} that of the top and the bottom, each as five joined pictures
     * @param frame round a window, {@code recess} on the inner sides of that and {@code back} behind the glass
     * @param glass the glints in its upper left and lower right corner, which go into the same corners of a window
     */
    record Geometry(ResourceLocation side, ResourceLocation vent, ResourceLocation lid, ResourceLocation frame, ResourceLocation recess, ResourceLocation back, ResourceLocation glass) {
        static Geometry read(JsonObject json) {
            Function<String, ResourceLocation> picture = name -> new ResourceLocation(JsonUtils.getString(json, name));
            return new Geometry(picture.apply("side"), picture.apply("vent"), picture.apply("lid"), picture.apply("frame"), picture.apply("recess"), picture.apply("back"), picture.apply("glass"));
        }
        List<ResourceLocation> textures() {
            List<ResourceLocation> out = new ArrayList<>(List.of(frame, recess, back, glass));
            for (ResourceLocation joined : List.of(side, vent, lid)) out.addAll(ConnectedModel.joined(joined));
            return out;
        }
    }

    /** Sixteenths behind the outer edge of the bank. The level lies between the glass and the back. */
    private static final double GLASS = 1, BACK = 2.5;
    /** Pixels of the glint in the upper corner and of the one in the lower corner, and the smallest pane that has room for both. */
    private static final int UPPER = 6, LOWER = 4, BOTH_WIDE = 8, BOTH_HIGH = 10;
    /** The middle of the picture of the frame. Its corners are darker, which would show as specks along a frame of one pixel. */
    private static final double[] MIDDLE = {7, 7, 9, 9};

    /** Where a vent begins and ends across its block. */
    private static final int VENT_FROM = 3, VENT_TO = 13;

    private record Key(long tiles, Map<Side, Pane> panes) {}

    private final TextureAtlasSprite[] side, vent, lid;
    private final TextureAtlasSprite frame, recess, back, glass;
    private final Cache<Key, Quads> parts = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();
    /** What a block shows that stands in no world, such as in the pictures of the guidebook. */
    private final Map<Side, Pane> alone;

    BankModel(Function<ResourceLocation, TextureAtlasSprite> sprites, Geometry from, BlockRenderLayer layer, ItemCameraTransforms transforms) {
        super(layer, sprites.apply(ConnectedModel.joined(from.side).get(Joined.Tile.BASE.ordinal())), transforms);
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
        return ConnectedModel.joined(name).stream().map(sprites).toArray(TextureAtlasSprite[]::new);
    }

    private Quads bake(long tiles, Map<Side, Pane> panes) {
        Quads quads = new Quads();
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
        return quads.done();
    }

    /** The lowest row of the bank has vents, except where a window would cut through them. */
    private static boolean vented(int[] tile, @Nullable Pane pane) {
        for (int q = 2; q < 4; q++) if (tile[q] != Joined.Tile.BASE.ordinal() && tile[q] != Joined.Tile.H.ordinal()) return false;
        return pane == null || pane.left() - BankEntity.RING >= VENT_TO || pane.right() + BankEntity.RING <= VENT_FROM;
    }

    /** A square part of one side: the steel, and what it has of a window. */
    private void face(Quads quads, ConnectedModel.Axes a, @Nullable Pane pane, int u, int v, int size, TextureAtlasSprite steel) {
        // Marks the frame as lit, only to keep it apart from the steel, which is just as deep.
        Relief.Lit ring = (x, y) -> pane != null && !pane.has(x, 15 - y) && frames(pane, x, 15 - y);
        Relief.Depth depth = (x, y) -> pane != null && pane.has(x, 15 - y) ? BACK : 0;
        for (Relief.Piece p : Relief.cut(u, v, u + size, v + size, depth, ring)) {
            if (p.edge() != Relief.Edge.FRONT) quads.add(null, quad(a, p, p.picture(), recess));
            else if (p.near() == BACK) quads.add(null, quad(a, p, p.picture(), back));
            else quads.add(a.face(), p.lit() ? quad(a, p, MIDDLE, frame) : quad(a, p, p.picture(), steel));
        }
    }
    private static boolean frames(Pane p, int x, int y) {
        int w = BankEntity.RING;
        return x >= p.left() - w && x < p.right() + w && y >= p.bottom() - w && y < p.top() + w;
    }

    private void glints(Quads quads, ConnectedModel.Axes a, Pane pane) {
        // From the top down, as pictures run.
        int left = pane.left(), top = 16 - pane.top(), right = pane.right(), foot = 16 - pane.bottom();
        stroke(quads, a, left, top, UPPER, 0);
        if (right - left >= BOTH_WIDE && foot - top >= BOTH_HIGH) stroke(quads, a, right - LOWER, foot - LOWER, LOWER, 16 - LOWER);
    }
    /** The part of a stroke that lies on this block. {@code x} and {@code y} are where the stroke starts, and {@code from} its place in the picture both ways. */
    private void stroke(Quads quads, ConnectedModel.Axes a, int x, int y, int size, int from) {
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(16, x + size), y1 = Math.min(16, y + size);
        if (x0 >= x1 || y0 >= y1) return;
        double[] picture = {from + x0 - x, from + y0 - y, from + x1 - x, from + y1 - y};
        quads.add(null, quad(a, new Relief.Piece(Relief.Edge.FRONT, x0, y0, x1, y1, GLASS, GLASS, picture, false), picture, glass));
    }

    private BakedQuad quad(ConnectedModel.Axes a, Relief.Piece p, double[] picture, TextureAtlasSprite material) {
        return ConnectedModel.quad(a, new Relief.Piece(p.edge(), p.u0(), p.v0(), p.u1(), p.v1(), p.near(), p.far(), picture, false), material);
    }

    @Override Object look(IBlockState state, IBlockAccess level, BlockPos pos) { return new Key(ConnectedModel.tiles(level, pos, state), level.getTileEntity(pos) instanceof BankEntity bank ? bank.panes() : alone); }
    @Override Quads quads(@Nullable Object look) {
        Key key = look instanceof Key k ? k : new Key(0, alone);
        Quads part = parts.getIfPresent(key);
        if (part == null) parts.put(key, part = bake(key.tiles, key.panes));
        return part;
    }
}

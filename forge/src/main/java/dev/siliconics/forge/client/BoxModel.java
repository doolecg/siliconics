package dev.siliconics.forge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.siliconics.Siliconics;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.ModelBox;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Slant;
import dev.siliconics.core.cable.Turn;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockPartRotation;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ModelRotation;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.MinecraftForgeClient;
import org.jspecify.annotations.Nullable;

/** Draws a block from the boxes its block entity lists, and the block it is made to look like. Each different list is baked once and then shared. */
final class BoxModel extends OwnModel {
    static final ResourceLocation PARTICLE = Siliconics.id("block/machine_side");
    /** @param cover a block drawn as well as the boxes, with what its own model asked for at this place */
    private record Look(List<ModelBox> boxes, @Nullable IBlockState cover, @Nullable IBakedModel model) {}

    private final Function<ResourceLocation, TextureAtlasSprite> atlas;
    private final Map<String, TextureAtlasSprite> sprites = new ConcurrentHashMap<>();
    private final Cache<List<ModelBox>, Quads> baked = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();

    BoxModel(Function<ResourceLocation, TextureAtlasSprite> atlas, BlockRenderLayer layer, ItemCameraTransforms transforms) {
        super(layer, atlas.apply(PARTICLE), transforms);
        this.atlas = atlas;
    }

    private TextureAtlasSprite sprite(String texture) { return sprites.computeIfAbsent(texture, t -> atlas.apply(t.indexOf(':') < 0 ? Siliconics.id(t) : new ResourceLocation(t))); }

    @Override @Nullable Object look(IBlockState state, IBlockAccess level, BlockPos pos) {
        if (!(level.getTileEntity(pos) instanceof BoxSource s)) return null;
        IBlockState cover = s.cover();
        if (cover == null) return new Look(s.boxes(), null, null);
        IBlockAccess there = CoverView.at(level, pos, cover);
        IBlockState actual = cover.getActualState(there, pos);
        IBakedModel model = Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(actual);
        return new Look(s.boxes(), cover.getBlock().getExtendedState(actual, there, pos), model);
    }

    /** A covered block may need the see-through or animated layers of the block it looks like. */
    @Override boolean draws(BlockRenderLayer in) { return true; }
    @Override Quads quads(@Nullable Object look) {
        if (!(look instanceof Look l) || l.boxes.isEmpty()) return NONE;
        Quads quads = baked.getIfPresent(l.boxes);
        if (quads == null) baked.put(l.boxes, quads = bake(l.boxes));
        return quads;
    }
    private static final Quads NONE = new Quads().done();

    @Override public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long random) {
        BlockRenderLayer now = MinecraftForgeClient.getRenderLayer();
        Object look = look(state);
        // Boxes are never culled against their neighbours: they rarely fill the block.
        List<BakedQuad> own = side != null ? List.of() : now == null || super.draws(now) ? super.getQuads(state, null, random) : List.of();
        if (!(look instanceof Look l) || l.cover == null || now != null && !l.cover.getBlock().canRenderInLayer(l.cover, now)) return own;
        List<BakedQuad> cover = l.model.getQuads(l.cover, side, random);
        if (own.isEmpty()) return cover;
        List<BakedQuad> both = new ArrayList<>(cover);
        both.addAll(own);
        return both;
    }

    private Quads bake(List<ModelBox> boxes) {
        Quads quads = new Quads();
        for (ModelBox b : boxes) {
            BlockPartRotation turn = b.turn() == null ? null
                    : new BlockPartRotation(QuadMaker.vector(b.turn().ox() / 16, b.turn().oy() / 16, b.turn().oz() / 16), EnumFacing.Axis.values()[b.turn().axis()], (float) b.turn().degrees(), false);
            for (Side s : Side.ALL) {
                ModelBox.Face f = b.face(s);
                if (f == null) continue;
                ModelBox.Uv uv = b.uv(s);
                BakedQuad quad = QuadMaker.make(QuadMaker.vector(b.x0(), b.y0(), b.z0()), QuadMaker.vector(b.x1(), b.y1(), b.z1()), new float[] {uv.u0(), uv.v0(), uv.u1(), uv.v1()}, f.rotation(), -1,
                        sprite(f.texture()), EnumFacing.values()[s.ordinal()], ModelRotation.X0_Y0, turn, true, f.glow());
                quads.add(null, b.slant() == null ? quad : QuadMaker.moved(quad, corner -> corner.set(slanted(corner.x, corner.y, corner.z, b)), false));
            }
        }
        return quads.done();
    }

    private static float[] slanted(float x, float y, float z, ModelBox b) {
        Slant s = b.slant();
        Turn t = b.turn();
        double[] p = {x * 16, y * 16, z * 16};
        if (t != null) turn(p, t, -Math.toRadians(t.degrees()));
        double low = s.axis() == 0 ? b.x0() : s.axis() == 1 ? b.y0() : b.z0(), high = s.axis() == 0 ? b.x1() : s.axis() == 1 ? b.y1() : b.z1();
        p[s.axis()] += (p[s.axis()] < (low + high) / 2 ? s.low() : s.high()) * (p[s.across()] - s.middle());
        if (t != null) turn(p, t, Math.toRadians(t.degrees()));
        return new float[] {(float) p[0] / 16, (float) p[1] / 16, (float) p[2] / 16};
    }
    private static void turn(double[] p, Turn t, double angle) {
        double[] o = {t.ox(), t.oy(), t.oz()};
        int along = (t.axis() + 1) % 3, across = (t.axis() + 2) % 3;
        double u = p[along] - o[along], v = p[across] - o[across];
        p[along] = o[along] + u * Math.cos(angle) - v * Math.sin(angle);
        p[across] = o[across] + u * Math.sin(angle) + v * Math.cos(angle);
    }
}

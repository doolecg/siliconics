package dev.siliconics.neoforge.client;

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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockElementRotation;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.apache.commons.lang3.mutable.MutableObject;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Draws a block from the boxes its block entity lists, and the block it is made to look like. Each different list is baked once and then shared. */
public final class BoxStateModel implements IDynamicBakedModel {
    public static final IGeometryLoader<Geometry> LOADER = (json, context) -> new Geometry();

    public record Geometry() implements IUnbakedGeometry<Geometry> {
        @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
            RenderTypeGroup group = context.getRenderTypeHint() == null ? RenderTypeGroup.EMPTY : context.getRenderType(context.getRenderTypeHint());
            return new BoxStateModel(sprites.apply(new Material(TextureAtlas.LOCATION_BLOCKS, Siliconics.id("block/machine_side"))),
                    group.isEmpty() ? null : ChunkRenderTypeSet.of(group.block()));
        }
    }

    private static final ModelProperty<List<ModelBox>> BOXES = new ModelProperty<>();
    private static final ModelProperty<Cover> COVER = new ModelProperty<>();
    /** A block drawn in place of the boxes, with what its own model asked for at this place. */
    private record Cover(BlockState state, BakedModel model, ModelData data) {}

    private static final FaceBakery FACES = new FaceBakery();
    private static final ExtraFaceData GLOW = new ExtraFaceData(0xFFFFFFFF, 15, 15, true);

    private final Map<String, TextureAtlasSprite> sprites = new ConcurrentHashMap<>();
    private final Cache<List<ModelBox>, List<BakedQuad>> baked = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();
    private final TextureAtlasSprite particle;
    private final @Nullable ChunkRenderTypeSet renderTypes;

    private BoxStateModel(TextureAtlasSprite particle, @Nullable ChunkRenderTypeSet renderTypes) {
        this.particle = particle;
        this.renderTypes = renderTypes;
    }

    // Boxes may name any block texture, and chunks are meshed on several threads, so sprites are looked up from the atlas as they are met.
    private TextureAtlasSprite sprite(String texture) {
        return sprites.computeIfAbsent(texture, t -> Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(t.indexOf(':') < 0 ? Siliconics.id(t) : ResourceLocation.parse(t)));
    }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        if (!(level.getBlockEntity(pos) instanceof BoxSource s)) return data;
        ModelData.Builder out = data.derive().with(BOXES, s.boxes());
        BlockState cover = s.cover();
        if (cover != null) {
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(cover);
            BlockAndTintGetter view = CoverView.at(level, pos, cover);
            ModelData coverData = view instanceof CoverView wrapped ? wrapped.render().data() : ModelData.EMPTY;
            out.with(COVER, new Cover(cover, model, model.getModelData(view, pos, cover, coverData)));
        }
        return out.build();
    }

    @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType renderType) {
        Cover cover = data.get(COVER);
        // Each of the two is only drawn in the layers it asks for, or one would be drawn twice.
        List<BakedQuad> look = cover == null || renderType != null && !cover.model().getRenderTypes(cover.state(), random, cover.data()).contains(renderType) ? List.of()
                : cover.model().getQuads(cover.state(), side, random, cover.data(), renderType);
        List<ModelBox> boxes = data.get(BOXES);
        // Boxes are never culled against their neighbours: they rarely fill the block.
        if (side != null || boxes == null || boxes.isEmpty() || cover != null && renderType != null && !own(state, random, data).contains(renderType)) return look;
        List<BakedQuad> quads = baked.getIfPresent(boxes);
        if (quads == null) baked.put(boxes, quads = bake(boxes));
        if (look.isEmpty()) return quads;
        List<BakedQuad> both = new ArrayList<>(look);
        both.addAll(quads);
        return both;
    }

    /** A covered block may need the see-through or animated layers of the block it looks like. */
    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        Cover cover = data.get(COVER);
        return cover == null ? own(state, random, data) : ChunkRenderTypeSet.union(cover.model().getRenderTypes(cover.state(), random, cover.data()), own(state, random, data));
    }
    private ChunkRenderTypeSet own(BlockState state, RandomSource random, ModelData data) {
        return renderTypes != null ? renderTypes : IDynamicBakedModel.super.getRenderTypes(state, random, data);
    }

    private List<BakedQuad> bake(List<ModelBox> boxes) {
        List<BakedQuad> quads = new ArrayList<>();
        for (ModelBox b : boxes) {
            Vector3f from = new Vector3f((float) b.x0(), (float) b.y0(), (float) b.z0()), to = new Vector3f((float) b.x1(), (float) b.y1(), (float) b.z1());
            BlockElementRotation turn = b.turn() == null ? null : new BlockElementRotation(
                    new Vector3f((float) b.turn().ox() / 16, (float) b.turn().oy() / 16, (float) b.turn().oz() / 16),
                    Direction.Axis.VALUES[b.turn().axis()], (float) b.turn().degrees(), false);
            for (Side s : Side.ALL) {
                ModelBox.Face f = b.face(s);
                if (f == null) continue;
                Direction d = Direction.values()[s.ordinal()];
                float[] uv = f.uv() == null ? uvs(d, from, to) : new float[] {f.uv().u0(), f.uv().v0(), f.uv().u1(), f.uv().v1()};
                BlockElementFace face = new BlockElementFace(null, -1, "", new BlockFaceUV(uv, f.rotation()), f.glow() ? GLOW : null, new MutableObject<>());
                BakedQuad quad = FACES.bakeQuad(from, to, face, sprite(f.texture()), d, BlockModelRotation.X0_Y0, turn, true);
                quads.add(b.slant() == null ? quad : slanted(quad, b));
            }
        }
        return List.copyOf(quads);
    }

    /** The picture a model file gives a face when it names none: the part of the texture the face covers. */
    private static float[] uvs(Direction face, Vector3f from, Vector3f to) {
        return switch (face) {
            case DOWN -> new float[] {from.x(), 16 - to.z(), to.x(), 16 - from.z()};
            case UP -> new float[] {from.x(), from.z(), to.x(), to.z()};
            case NORTH -> new float[] {16 - to.x(), 16 - to.y(), 16 - from.x(), 16 - from.y()};
            case SOUTH -> new float[] {from.x(), 16 - to.y(), to.x(), 16 - from.y()};
            case WEST -> new float[] {from.z(), 16 - to.y(), to.z(), 16 - from.y()};
            case EAST -> new float[] {16 - to.z(), 16 - to.y(), 16 - from.z(), 16 - from.y()};
        };
    }

    // Each corner of a block quad takes eight ints, of which the first three are its place.
    private static final int STRIDE = 8;

    /** The quad with its corners moved to the angled ends of its box. */
    private static BakedQuad slanted(BakedQuad q, ModelBox b) {
        int[] vertices = q.getVertices().clone();
        for (int i = 0; i < 4; i++) {
            int at = i * STRIDE;
            float[] corner = slanted(Float.intBitsToFloat(vertices[at]), Float.intBitsToFloat(vertices[at + 1]), Float.intBitsToFloat(vertices[at + 2]), b);
            for (int k = 0; k < 3; k++) vertices[at + k] = Float.floatToRawIntBits(corner[k]);
        }
        return new BakedQuad(vertices, q.getTintIndex(), q.getDirection(), q.getSprite(), q.isShade(), q.hasAmbientOcclusion());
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

    @Override public boolean useAmbientOcclusion() { return true; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return true; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return particle; }
    @Override public TextureAtlasSprite getParticleIcon(ModelData data) {
        Cover cover = data.get(COVER);
        return cover != null ? cover.model().getParticleIcon(cover.data()) : particle;
    }
    @Override public ItemTransforms getTransforms() { return ItemTransforms.NO_TRANSFORMS; }
    @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
}

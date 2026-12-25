package dev.siliconics.neoforge.client;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.serialization.MapCodec;
import dev.siliconics.Siliconics;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.ModelBox;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Slant;
import dev.siliconics.core.cable.Turn;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.CuboidRotation;
import net.minecraft.client.resources.model.cuboid.FaceBakery;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.apache.commons.lang3.mutable.MutableObject;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/** Draws a block from the boxes its block entity lists, and the block it is made to look like. Each different list is baked once and then shared. */
public final class BoxStateModel implements DynamicBlockStateModel {
    public record Unbaked() implements CustomUnbakedBlockStateModel {
        public static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());
        @Override public MapCodec<Unbaked> codec() { return CODEC; }
        @Override public void resolveDependencies(ResolvableModel.Resolver resolver) {}
        @Override public BlockStateModel bake(ModelBaker baker) { return new BoxStateModel(baker); }
    }

    /** Full brightness, without the dark corners beside other blocks. */
    static final ExtraFaceData GLOW = new ExtraFaceData(0xFFFFFFFF, 15, false);

    private final ModelBaker baker;
    private final Map<String, Material.Baked> materials = new HashMap<>();
    private final Cache<List<ModelBox>, BlockStateModelPart> baked = CacheBuilder.newBuilder().maximumSize(4_096).softValues().build();
    private final Material.Baked particle;

    private BoxStateModel(ModelBaker baker) {
        this.baker = baker;
        this.particle = material("block/machine_side");
    }

    private synchronized Material.Baked material(String texture) {
        return materials.computeIfAbsent(texture, t -> baker.materials().get(new Material(t.indexOf(':') < 0 ? Siliconics.id(t) : Identifier.parse(t)), () -> "siliconics boxes"));
    }

    @Override public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
        BlockState cover = cover(level, pos);
        if (cover != null) {
            model(cover).collectParts(CoverView.at(level, pos, cover), pos, cover, random, parts);
        }
        List<ModelBox> boxes = level.getBlockEntity(pos) instanceof BoxSource s ? s.boxes() : List.of();
        if (boxes.isEmpty()) return;
        BlockStateModelPart part = baked.getIfPresent(boxes);
        if (part == null) baked.put(boxes, part = bake(boxes));
        parts.add(part);
    }

    private static @Nullable BlockState cover(BlockAndTintGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BoxSource s ? s.cover() : null;
    }
    private static BlockStateModel model(BlockState state) { return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state); }

    private BlockStateModelPart bake(List<ModelBox> boxes) {
        QuadCollection.Builder quads = new QuadCollection.Builder();
        for (ModelBox b : boxes) {
            Vector3f from = new Vector3f((float) b.x0(), (float) b.y0(), (float) b.z0()), to = new Vector3f((float) b.x1(), (float) b.y1(), (float) b.z1());
            CuboidRotation turn = b.turn() == null ? null : new CuboidRotation(new Vector3f((float) b.turn().ox() / 16, (float) b.turn().oy() / 16, (float) b.turn().oz() / 16),
                    new CuboidRotation.SingleAxisRotation(Direction.Axis.VALUES[b.turn().axis()], (float) b.turn().degrees()), false);
            for (Side s : Side.ALL) {
                ModelBox.Face f = b.face(s);
                if (f == null) continue;
                Direction d = Direction.values()[s.ordinal()];
                var uv = f.uv() == null ? null : new CuboidFace.UVs(f.uv().u0(), f.uv().v0(), f.uv().u1(), f.uv().v1());
                CuboidFace face = new CuboidFace(null, -1, "", uv, com.mojang.math.Quadrant.parseJson(f.rotation()), f.glow() ? GLOW : null, new MutableObject<>());
                BakedQuad quad = FaceBakery.bakeQuad(baker, from, to, face, material(f.texture()), d, BlockModelRotation.IDENTITY, turn, f.glow() ? Direction.UP : null, 0);
                quads.addUnculledFace(b.slant() == null ? quad : slanted(quad, b));
            }
        }
        return new SimpleModelWrapper(quads.build(), true, particle);
    }

    /** The quad with its corners moved to the angled ends of its box. */
    private static BakedQuad slanted(BakedQuad q, ModelBox b) {
        return new BakedQuad(slanted(q.position0(), b), slanted(q.position1(), b), slanted(q.position2(), b), slanted(q.position3(), b),
                q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(), q.materialInfo(), q.bakedNormals(), q.bakedColors());
    }
    private static Vector3f slanted(Vector3fc corner, ModelBox b) {
        Slant s = b.slant();
        Turn t = b.turn();
        double[] p = {corner.x() * 16, corner.y() * 16, corner.z() * 16};
        if (t != null) turn(p, t, -Math.toRadians(t.degrees()));
        double low = s.axis() == 0 ? b.x0() : s.axis() == 1 ? b.y0() : b.z0(), high = s.axis() == 0 ? b.x1() : s.axis() == 1 ? b.y1() : b.z1();
        p[s.axis()] += (p[s.axis()] < (low + high) / 2 ? s.low() : s.high()) * (p[s.across()] - s.middle());
        if (t != null) turn(p, t, Math.toRadians(t.degrees()));
        return new Vector3f((float) p[0] / 16, (float) p[1] / 16, (float) p[2] / 16);
    }
    private static void turn(double[] p, Turn t, double angle) {
        double[] o = {t.ox(), t.oy(), t.oz()};
        int along = (t.axis() + 1) % 3, across = (t.axis() + 2) % 3;
        double u = p[along] - o[along], v = p[across] - o[across];
        p[along] = o[along] + u * Math.cos(angle) - v * Math.sin(angle);
        p[across] = o[across] + u * Math.sin(angle) + v * Math.cos(angle);
    }

    private record Covered(BlockState cover, List<ModelBox> boxes) {}
    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        List<ModelBox> boxes = level.getBlockEntity(pos) instanceof BoxSource s ? s.boxes() : List.of();
        BlockState cover = cover(level, pos);
        if (cover == null) return boxes;
        BlockAndTintGetter view = CoverView.at(level, pos, cover);
        if (view instanceof CoverView) return null;
        return new Covered(cover, boxes);
    }
    /** A covered block may need the see-through or animated layers of the block it looks like. */
    @Override public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        BlockState cover = cover(level, pos);
        return cover == null ? 0 : model(cover).materialFlags(CoverView.at(level, pos, cover), pos, cover);
    }
    @Override public Material.Baked particleMaterial() { return particle; }
    @Override public int materialFlags() { return 0; }
}

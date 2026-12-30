package dev.siliconics.forge.client;

import dev.siliconics.mc.BaseBlock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.property.IExtendedBlockState;
import org.jspecify.annotations.Nullable;

/**
 * Base of the mod's models. What gives light of its own is drawn in another layer than the rest, because 1.12.2 darkens the corners of
 * a whole layer of a model or of none.
 */
abstract class OwnModel implements IBakedModel {
    private static final int SIDES = EnumFacing.values().length;

    /** Quads by the side they are culled against; the last list is never culled. */
    static final class Quads {
        private final List<List<BakedQuad>> plain = lists(), lit = lists();
        private @Nullable List<List<BakedQuad>> both;

        private static List<List<BakedQuad>> lists() {
            List<List<BakedQuad>> out = new ArrayList<>();
            for (int i = 0; i <= SIDES; i++) out.add(new ArrayList<>());
            return out;
        }
        void add(@Nullable EnumFacing culled, BakedQuad quad) { (quad.getFormat() == QuadMaker.LIT ? lit : plain).get(culled == null ? SIDES : culled.ordinal()).add(quad); }
        /** Call once, when all are there. After that it is only read, by several threads. */
        Quads done() {
            both = lists();
            for (int i = 0; i <= SIDES; i++) { both.get(i).addAll(plain.get(i)); both.get(i).addAll(lit.get(i)); }
            return this;
        }
        List<BakedQuad> plain(@Nullable EnumFacing side) { return plain.get(side == null ? SIDES : side.ordinal()); }
        List<BakedQuad> lit(@Nullable EnumFacing side) { return lit.get(side == null ? SIDES : side.ordinal()); }
        List<BakedQuad> all(@Nullable EnumFacing side) { return both.get(side == null ? SIDES : side.ordinal()); }
        boolean glows() { return lit.stream().anyMatch(l -> !l.isEmpty()); }
    }

    final BlockRenderLayer layer, lamps;
    private final TextureAtlasSprite particle;
    private final ItemCameraTransforms transforms;

    OwnModel(BlockRenderLayer layer, TextureAtlasSprite particle, ItemCameraTransforms transforms) {
        this.layer = layer;
        this.particle = particle;
        this.transforms = transforms;
        lamps = layer == BlockRenderLayer.CUTOUT ? BlockRenderLayer.CUTOUT_MIPPED : BlockRenderLayer.CUTOUT;
    }

    /** What this model has to know about a place in the world, or null. Called while a chunk is drawn, on any thread. */
    @Nullable Object look(IBlockState state, IBlockAccess level, BlockPos pos) { return null; }
    /** Whether there is anything to draw in this layer. */
    boolean draws(BlockRenderLayer in) { return in == layer || in == lamps; }
    abstract Quads quads(@Nullable Object look);

    static @Nullable Object look(@Nullable IBlockState state) { return state instanceof IExtendedBlockState x && x.getUnlistedNames().contains(BaseBlock.LOOK) ? x.getValue(BaseBlock.LOOK) : null; }

    @Override public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long random) {
        BlockRenderLayer now = MinecraftForgeClient.getRenderLayer();
        if (now != null && !draws(now)) return List.of();
        Quads quads = quads(look(state));
        // Items, and the cracks of a block that is being dug, have no layer.
        return now == null ? quads.all(side) : now == layer ? quads.plain(side) : quads.lit(side);
    }
    @Override public boolean isAmbientOcclusion() { return MinecraftForgeClient.getRenderLayer() != lamps; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean isBuiltInRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleTexture() { return particle; }
    @Override public ItemCameraTransforms getItemCameraTransforms() { return transforms; }
    @Override public ItemOverrideList getOverrides() { return ItemOverrideList.NONE; }

    /** A model that looks the same everywhere. */
    static final class Fixed extends OwnModel {
        private final Quads quads;
        private final boolean deep, drawnByCode, corners;
        private final ItemOverrideList overrides;
        private final boolean glows;
        Fixed(BlockRenderLayer layer, TextureAtlasSprite particle, ItemCameraTransforms transforms, Quads quads, boolean deep, boolean drawnByCode, boolean corners, ItemOverrideList overrides) {
            super(layer, particle, transforms);
            this.quads = quads.done();
            this.deep = deep;
            this.drawnByCode = drawnByCode;
            this.corners = corners;
            this.overrides = overrides;
            glows = quads.glows();
        }
        @Override boolean draws(BlockRenderLayer in) { return in == layer || glows && in == lamps; }
        @Override Quads quads(@Nullable Object look) { return quads; }
        @Override public boolean isGui3d() { return deep; }
        @Override public boolean isAmbientOcclusion() { return corners && super.isAmbientOcclusion(); }
        @Override public boolean isBuiltInRenderer() { return drawnByCode; }
        @Override public ItemOverrideList getOverrides() { return overrides; }
    }

    static BlockRenderLayer layer(String type) {
        return switch (type) {
            case "minecraft:cutout" -> BlockRenderLayer.CUTOUT;
            case "minecraft:translucent" -> BlockRenderLayer.TRANSLUCENT;
            case "minecraft:solid" -> BlockRenderLayer.SOLID;
            default -> throw new IllegalArgumentException("Unknown layer " + type + ", one of " + Arrays.toString(BlockRenderLayer.values()));
        };
    }
}

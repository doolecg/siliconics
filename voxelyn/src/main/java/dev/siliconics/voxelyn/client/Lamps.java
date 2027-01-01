package dev.siliconics.voxelyn.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/** Lit faces go in a part of their own, without the dark corners that other faces get beside blocks. */
record Lamps(List<BlockStateModelPart> parts, BlockStateModel base) implements BlockStateModel {
    static List<BlockStateModelPart> apart(QuadCollection quads, Material.Baked particle) {
        return apart(new SimpleModelWrapper(quads, true, particle));
    }

    private static List<BlockStateModelPart> apart(BlockStateModelPart part) {
        QuadCollection.Builder dark = new QuadCollection.Builder(), lit = new QuadCollection.Builder();
        int lamps = sort(part, null, dark, lit);
        for (Direction d : Direction.values()) lamps += sort(part, d, dark, lit);
        if (lamps == 0 || !part.useAmbientOcclusion()) return List.of(part);
        return List.of(new SimpleModelWrapper(dark.build(), true, part.particleMaterial()), new SimpleModelWrapper(lit.build(), false, part.particleMaterial()));
    }
    private static int sort(BlockStateModelPart part, @Nullable Direction side, QuadCollection.Builder dark, QuadCollection.Builder lit) {
        int lamps = 0;
        for (BakedQuad q : part.getQuads(side)) {
            boolean lamp = q.materialInfo().lightEmission() > 0;
            if (lamp) lamps++;
            if (side == null) (lamp ? lit : dark).addUnculledFace(q); else (lamp ? lit : dark).addCulledFace(side, q);
        }
        return lamps;
    }

    /** For the blocks that have ordinary models with lamps in them. */
    static BlockStateModel in(BlockStateModel model) {
        List<BlockStateModelPart> found = new ArrayList<>(), out = new ArrayList<>();
        model.collectParts(RandomSource.create(0), found);
        for (BlockStateModelPart part : found) out.addAll(apart(part));
        return out.size() == found.size() ? model : new Lamps(List.copyOf(out), model);
    }

    @Override public void collectParts(RandomSource random, List<BlockStateModelPart> out) { out.addAll(parts); }
    @Override public Material.Baked particleMaterial() { return base.particleMaterial(); }
    @Override public int materialFlags() { return base.materialFlags(); }
}

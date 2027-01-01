package dev.siliconics.neoforge.client;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.EmptyModel;
import net.neoforged.neoforge.client.model.geometry.GeometryLoaderManager;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;

/** The models of our GregTech parts, which GregTech reads. The game reads the files without GregTech too, and would log an error for each. */
final class GregTechModel {
    private GregTechModel() {}

    @SuppressWarnings("rawtypes")
    static final IGeometryLoader LOADER = (json, context) -> {
        IGeometryLoader theirs = GeometryLoaderManager.get(ResourceLocation.fromNamespaceAndPath("gtceu", "machine"));
        return (theirs == null ? EmptyModel.LOADER : theirs).read(json, context);
    };
}

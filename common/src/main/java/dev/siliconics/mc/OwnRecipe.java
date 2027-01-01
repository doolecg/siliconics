package dev.siliconics.mc;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;

/** A recipe of this mod. The serializer that reads it says what it is called, as records have no place to keep that. */
public interface OwnRecipe<C extends Container> extends Recipe<C> {
    /** Weak keys compare by identity, so two recipes that look alike keep their own names. */
    Map<Recipe<?>, ResourceLocation> IDS = new MapMaker().weakKeys().makeMap();
    ResourceLocation UNNAMED = new ResourceLocation("siliconics", "unnamed");

    @Override default ResourceLocation getId() { return IDS.getOrDefault(this, UNNAMED); }
}

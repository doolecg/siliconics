package dev.siliconics.quantum;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Siliconics;
import dev.siliconics.core.quantum.Cost;
import dev.siliconics.core.quantum.Matter;
import dev.siliconics.core.quantum.Rarity;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.Nullable;

/**
 * What a data pack says one item costs to make, read from {@code data/<namespace>/siliconics/matter_cost/<name>.json}.
 * {@code item} is an item id, or a tag id with # before it.
 */
public record MatterCost(String item, long pellets, long fe) {
    public static final ResourceKey<Registry<MatterCost>> REGISTRY = ResourceKey.createRegistryKey(Siliconics.id("matter_cost"));
    private static final TagKey<Item> STORAGE_BLOCKS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "storage_blocks"));
    public static final Codec<MatterCost> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("item").forGetter(MatterCost::item), Codec.LONG.fieldOf("pellets").forGetter(MatterCost::pellets),
            Codec.LONG.fieldOf("fe").forGetter(MatterCost::fe)).apply(i, MatterCost::new));

    /** Whether the condenser, scanner and replicator accept this stack at all. */
    public static boolean makeable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        boolean holdsItems = !stack.getItem().canFitInsideContainerItems() || stack.has(DataComponents.BUNDLE_CONTENTS) || stack.has(DataComponents.CONTAINER_LOOT)
                || stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext()
                || !stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).isEmpty();
        return Matter.makeable(stack.is(Quantum.NOT_MAKEABLE), holdsItems, !stack.getComponentsPatch().isEmpty());
    }

    /** The cost of making one of this item. An entry for the item counts before one for a tag, and the dearest tag counts. */
    static Cost of(RegistryAccess registries, ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        @Nullable Cost byItem = null, byTag = null;
        for (MatterCost entry : registries.registryOrThrow(REGISTRY)) {
            Cost cost = new Cost(entry.pellets, entry.fe);
            if (entry.item.equals(id.toString())) byItem = cost;
            else if (entry.item.startsWith("#") && stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(entry.item.substring(1))))
                    && (byTag == null || cost.fe() > byTag.fe())) byTag = cost;
        }
        return Matter.cost(Rarity.values()[Math.min(stack.getRarity().ordinal(), Rarity.values().length - 1)], byItem != null ? byItem : byTag, stack.is(STORAGE_BLOCKS), Quantum.matterSettings());
    }
}

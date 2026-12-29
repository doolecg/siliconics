package dev.siliconics.quantum;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Siliconics;
import dev.siliconics.core.quantum.Cost;
import dev.siliconics.core.quantum.Matter;
import dev.siliconics.core.quantum.Rarity;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Registry;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TagKey;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What a data pack says one item costs to make, read from {@code data/<namespace>/siliconics/matter_cost/<name>.json}.
 * {@code item} is an item id, or a tag id with # before it.
 */
public record MatterCost(String item, long pellets, long fe) {
    public static final ResourceKey<Registry<MatterCost>> REGISTRY = ResourceKey.createRegistryKey(Siliconics.id("matter_cost"));
    public static final Codec<MatterCost> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("item").forGetter(MatterCost::item), Codec.LONG.fieldOf("pellets").forGetter(MatterCost::pellets),
            Codec.LONG.fieldOf("fe").forGetter(MatterCost::fe)).apply(i, MatterCost::new));

    /** Whether the condenser, scanner and replicator accept this stack at all. */
    public static boolean makeable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        boolean holdsItems = !Stacks.canFitInsideContainerItems(stack.getItem()) || Stacks.has(stack, DataComponents.CONTAINER_LOOT)
                || Stacks.getOrDefault(stack, DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
        return Matter.makeable(Stacks.is(stack, Quantum.NOT_MAKEABLE), holdsItems, !Stacks.plain(stack));
    }

    /** The cost of making one of this item. An entry for the item counts before one for a tag, and the dearest tag counts. */
    static Cost of(RegistryAccess registries, ItemStack stack) {
        String id = Kind.of(stack).id().toString(), every = Kind.of(stack).item().getRegistryName().toString();
        @Nullable Cost byItem = null, byTag = null;
        for (MatterCost entry : registries.registryOrThrow(REGISTRY).stream().toList()) {
            Cost cost = new Cost(entry.pellets, entry.fe);
            if (entry.item.equals(id) || entry.item.equals(every) && byItem == null) byItem = cost;
            else if (entry.item.startsWith("#") && Stacks.is(stack, TagKey.create(Registries.ITEM, Ids.parse(entry.item.substring(1))))
                    && (byTag == null || cost.fe() > byTag.fe())) byTag = cost;
        }
        return Matter.cost(Rarity.values()[Math.min(stack.getRarity().ordinal(), Rarity.values().length - 1)], byItem != null ? byItem : byTag, Quantum.matterSettings());
    }
}

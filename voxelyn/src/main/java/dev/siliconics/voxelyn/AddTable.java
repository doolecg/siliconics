package dev.siliconics.voxelyn;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.voxelyn.api.loot.LootModifier;
import net.voxelyn.api.loot.LootModifierType;
import net.voxelyn.api.registry.Ref;
import net.voxelyn.api.registry.Registrar;
import net.voxelyn.api.registry.VoxelynRegistries;

/** Adds what one loot table gives to the loot of others. */
record AddTable(List<ResourceKey<LootTable>> to, ResourceKey<LootTable> table) implements LootModifier {
    static final MapCodec<AddTable> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceKey.codec(Registries.LOOT_TABLE).listOf().fieldOf("to").forGetter(AddTable::to),
            ResourceKey.codec(Registries.LOOT_TABLE).fieldOf("table").forGetter(AddTable::table)).apply(i, AddTable::new));
    static final Registrar<LootModifierType<?>> TYPES = Registrar.create(VoxelynRegistries.LOOT_MODIFIER_TYPE, "siliconics");
    private static final Ref<LootModifierType<?>, LootModifierType<AddTable>> TYPE = TYPES.register("add_table", () -> new LootModifierType<>(CODEC));

    /** With Fabric API installed {@link FabricLoot} does this, and it must not be done twice. */
    @Override public void apply(List<ItemStack> loot, LootContext context, ResourceKey<LootTable> rolled) { if (!SiliconicsVoxelyn.FABRIC_API) add(loot, context, rolled); }
    void add(List<ItemStack> loot, LootContext context, ResourceKey<LootTable> rolled) {
        if (to.contains(rolled)) context.getLevel().getServer().reloadableRegistries().getLootTable(table).getRandomItemsRaw(context, loot::add);
    }
    @Override public LootModifierType<?> type() { return TYPE.get(); }
}

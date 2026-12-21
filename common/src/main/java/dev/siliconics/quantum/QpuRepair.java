package dev.siliconics.quantum;

import dev.siliconics.Siliconics;
import dev.siliconics.making.Lithography;
import dev.siliconics.making.Making;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Gives a damaged QPU its qubits back in the lithography machine. It is no recipe, because the item keeps what else it carries. */
final class QpuRepair implements Lithography.Job {
    /** What a repair uses up, one item each time. */
    private static final TagKey<Item> MATERIAL = TagKey.create(Registries.ITEM, Siliconics.id("repairs_qpu"));

    @Override public boolean takes(int slot, ItemStack stack) {
        return switch (slot) {
            case Lithography.WAFER -> Qpus.damaged(stack);
            case Lithography.EXTRA -> stack.is(MATERIAL);
            default -> false;
        };
    }

    @Override public Lithography.@Nullable Work match(ServerLevel level, ItemStack input, ItemStack extra, ItemStack mask) {
        if (!extra.is(MATERIAL) || !mask.is(Making.QUANTUM_MASK.get())) return null;
        ItemStack mended = input.copyWithCount(1);
        return Qpus.repair(mended) ? new Lithography.Work(1, 1, mended, Quantum.REPAIR_FE.get(), Quantum.REPAIR_TICKS.get(), true) : null;
    }
}

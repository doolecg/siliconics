package dev.siliconics.quantum;

import dev.siliconics.Siliconics;
import dev.siliconics.making.Lithography;
import dev.siliconics.making.Making;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TagKey;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Gives a damaged QPU its qubits back in the lithography machine. It is no recipe, because the item keeps what else it carries. */
final class QpuRepair implements Lithography.Job {
    /** What a repair uses up, one item each time. */
    private static final TagKey<Item> MATERIAL = TagKey.create(Registries.ITEM, Siliconics.id("repairs_qpu"));

    @Override public boolean takes(int slot, ItemStack stack) {
        return switch (slot) {
            case Lithography.WAFER -> Qpus.damaged(stack);
            case Lithography.EXTRA -> Stacks.is(stack, MATERIAL);
            default -> false;
        };
    }

    @Override public Lithography.@Nullable Work match(WorldServer level, ItemStack input, ItemStack extra, ItemStack mask) {
        if (!Stacks.is(extra, MATERIAL) || !Stacks.is(mask, Making.QUANTUM_MASK.get())) return null;
        ItemStack mended = Stacks.copyWithCount(input, 1);
        return Qpus.repair(mended) ? new Lithography.Work(1, 1, mended, Quantum.REPAIR_FE.get(), Quantum.REPAIR_TICKS.get(), true) : null;
    }
}

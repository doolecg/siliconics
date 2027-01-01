package dev.siliconics.neoforge.compat;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;
import com.gregtechceu.gtceu.common.machine.trait.ProgrammableCircuitSlotTrait;
import com.gregtechceu.gtceu.config.ConfigHolder;
import dev.siliconics.platform.MachineSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** GregTech's programmed circuits, set on the circuit slot of a machine or an input bus as its own parts do it. */
public final class SiliconicsGregTech implements MachineSettings {
    @Override public int number(ItemStack stack) {
        return IntCircuitBehaviour.isIntegratedCircuit(stack) ? IntCircuitBehaviour.getCircuitConfiguration(stack) : 0;
    }

    @Override public @Nullable Dial dial(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof MetaMachine machine)) return null;
        ProgrammableCircuitSlotTrait slot = machine.getTrait(ProgrammableCircuitSlotTrait.class);
        if (slot == null) return null;
        return new Dial() {
            // Its own settings, the output side of a bus and some multiblocks switch the slot off.
            @Override public boolean usable() { return slot.isEnabled() && slot.isControllerAllowsCircuits() && ConfigHolder.INSTANCE.machines.ghostCircuit; }
            @Override public int get() { return slot.getCurrentCircuit(); }
            @Override public void set(int number) { slot.setCurrentCircuit(number); }
        };
    }
}

package dev.siliconics.neoforge.compat;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IHasCircuitSlot;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;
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
        if (!(MetaMachine.getMachine(level, pos) instanceof IHasCircuitSlot machine)) return null;
        NotifiableItemStackHandler slot = machine.getCircuitInventory();
        // The output side of a bus has a circuit part without a slot in it.
        if (slot.getSlots() == 0) return null;
        return new Dial() {
            // Some multiblocks switch the slot off. With this setting off it holds a real circuit, which only a player may put in.
            @Override public boolean usable() { return machine.isCircuitSlotEnabled() && ConfigHolder.INSTANCE.machines.ghostCircuit; }
            @Override public int get() { return IntCircuitBehaviour.getCircuitConfiguration(slot.getStackInSlot(0)); }
            @Override public void set(int number) { slot.setStackInSlot(0, number == 0 ? ItemStack.EMPTY : IntCircuitBehaviour.stack(number)); }
        };
    }
}

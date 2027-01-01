package dev.siliconics.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The number that machines of another mod are set to, such as a GregTech programmed circuit. A recipe names it as an input
 * that is never used up. Without such a mod there are none.
 */
public interface MachineSettings {
    MachineSettings NONE = new MachineSettings() {
        @Override public int number(ItemStack stack) { return 0; }
        @Override public @Nullable Dial dial(ServerLevel level, BlockPos pos) { return null; }
    };

    /** The setting slot of one machine. */
    interface Dial {
        /** Whether the machine takes a setting just now. It may be switched off in that mod. */
        boolean usable();
        /** 0 for none. */
        int get();
        void set(int number);
    }

    /** The number that this item stands for, or 0 if it is an item like any other. */
    int number(ItemStack stack);
    /** The setting of the machine at a place, or null if it has none. */
    @Nullable Dial dial(ServerLevel level, BlockPos pos);
}

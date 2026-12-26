package dev.siliconics.far;

import dev.siliconics.block.MachineBlock;
import java.util.function.Supplier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

public final class LinkBlock extends MachineBlock {
    /** Unbound, joining two networks, or standing in for a block. Waiting shows amber. */
    public enum State implements StringRepresentable {
        IDLE, JOIN_WAITING, JOINED, STAND_WAITING, STANDING;

        /** Whether both ends are there. */
        public boolean works() { return this == JOINED || this == STANDING; }
        public boolean standsIn() { return this == STAND_WAITING || this == STANDING; }
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final EnumProperty<State> STATE = EnumProperty.create("state", State.class);

    LinkBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, false, null);
        registerDefaultState(defaultBlockState().setValue(STATE, State.IDLE));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(STATE);
    }
}

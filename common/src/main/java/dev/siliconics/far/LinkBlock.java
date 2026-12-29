package dev.siliconics.far;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.StateDefinition;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.IStringSerializable;

public final class LinkBlock extends MachineBlock {
    /** Unbound, joining two networks, or standing in for a block. Waiting shows amber. */
    public enum State implements IStringSerializable {
        IDLE, JOIN_WAITING, JOINED, STAND_WAITING, STANDING;

        /** Whether both ends are there. */
        public boolean works() { return this == JOINED || this == STANDING; }
        public boolean standsIn() { return this == STAND_WAITING || this == STANDING; }
        @Override public String getName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final PropertyEnum<State> STATE = PropertyEnum.create("state", State.class);

    LinkBlock(BlockProperties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, null);
        registerDefaultState(getDefaultState().withProperty(STATE, State.IDLE));
    }

    @Override protected Set<IProperty<?>> shown() { return Set.of(STATE); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(STATE);
    }
}

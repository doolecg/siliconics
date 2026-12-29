package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;

public final class StateDefinition {
    private final BlockStateContainer states;
    StateDefinition(BlockStateContainer states) { this.states = states; }
    public IBlockState any() { return states.getBaseState(); }
    public static final class Builder<B, S> {
        final List<IProperty<?>> properties = new ArrayList<>();
        public Builder<B, S> add(IProperty<?>... more) { properties.addAll(Arrays.asList(more)); return this; }
    }
}

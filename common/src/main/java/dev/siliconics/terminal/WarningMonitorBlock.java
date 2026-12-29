package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.StateDefinition;
import java.util.Locale;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.IStringSerializable;

/** A desk monitor whose screen shows from afar how bad things are. */
public final class WarningMonitorBlock extends MachineBlock {
    public enum Alarm implements IStringSerializable {
        NONE, WARNING, FAULT;
        @Override public String getName() { return name().toLowerCase(Locale.ROOT); }
    }
    public static final PropertyEnum<Alarm> ALARM = PropertyEnum.create("alarm", Alarm.class);

    WarningMonitorBlock(BlockProperties properties) {
        super(properties, () -> Terminals.WARNING_ENTITY.get(), JobMonitorEntity.SHAPE);
        registerDefaultState(getDefaultState().withProperty(ALARM, Alarm.NONE));
    }

    @Override protected Set<IProperty<?>> shown() { return Set.of(ALARM); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(ALARM);
    }
}

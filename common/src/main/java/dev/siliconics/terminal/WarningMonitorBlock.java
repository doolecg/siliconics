package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import java.util.Locale;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** A desk monitor whose screen shows from afar how bad things are. */
public final class WarningMonitorBlock extends MachineBlock {
    public enum Alarm implements StringRepresentable {
        NONE, WARNING, FAULT;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }
    public static final EnumProperty<Alarm> ALARM = EnumProperty.create("alarm", Alarm.class);

    WarningMonitorBlock(Properties properties) {
        super(properties, () -> Terminals.WARNING_ENTITY.get(), false, JobMonitorEntity.SHAPE);
        registerDefaultState(defaultBlockState().setValue(ALARM, Alarm.NONE));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(ALARM);
    }
}

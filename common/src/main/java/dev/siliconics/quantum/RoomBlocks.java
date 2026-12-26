package dev.siliconics.quantum;

import dev.siliconics.sound.Sounds;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;

/** The blocks a clean room is made of. They tell nearby controllers to look again as soon as one of them changes. */
public final class RoomBlocks {
    private RoomBlocks() {}

    public static final class Wall extends Block {
        Wall(Properties properties) { super(properties); }
        @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) { CleanRooms.changed(level, pos); }
        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
            super.onRemove(state, level, pos, now, moved);
            if (!state.is(now.getBlock()) && level instanceof ServerLevel server) { CleanRooms.changed(server, pos); }
        }
    }

    public static final class Glass extends TransparentBlock {
        Glass(Properties properties) { super(properties); }
        @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) { CleanRooms.changed(level, pos); }
        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
            super.onRemove(state, level, pos, now, moved);
            if (!state.is(now.getBlock()) && level instanceof ServerLevel server) { CleanRooms.changed(server, pos); }
        }
    }

    public static final class Door extends DoorBlock {
        Door(BlockSetType type, Properties properties) { super(type, properties); }
        @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            CleanRooms.changed(level, pos);
            // Both halves change, so only the lower one is heard.
            if (old.is(this) && state.getValue(HALF) == DoubleBlockHalf.LOWER && !old.getValue(OPEN).equals(state.getValue(OPEN))) Sounds.play(level, pos, Sounds.DOOR);
        }
        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
            super.onRemove(state, level, pos, now, moved);
            if (!state.is(now.getBlock()) && level instanceof ServerLevel server) { CleanRooms.changed(server, pos); }
        }
    }
}

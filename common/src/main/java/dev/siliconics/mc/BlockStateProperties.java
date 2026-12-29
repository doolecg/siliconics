package dev.siliconics.mc;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.properties.PropertyInteger;

public final class BlockStateProperties {
    private BlockStateProperties() {}
    public static final PropertyDirection HORIZONTAL_FACING = BlockHorizontal.FACING;
    public static final PropertyBool LIT = PropertyBool.create("lit"), OPEN = BlockDoor.OPEN;
    public static final PropertyEnum<DoubleBlockHalf> DOUBLE_BLOCK_HALF = PropertyEnum.create("half", DoubleBlockHalf.class);
    public static final PropertyInteger MOISTURE = BlockFarmland.MOISTURE;
}

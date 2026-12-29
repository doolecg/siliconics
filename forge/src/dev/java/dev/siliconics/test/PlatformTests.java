package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

final class PlatformTests {
    private PlatformTests() {}

    static void register() {
        SharedGameTests.add("moveKeepsTotal", 20, PlatformTests::moveKeepsTotal);
        SharedGameTests.add("shortCommitKeepsTotal", 20, PlatformTests::shortCommitKeepsTotal);
    }

    private static IInventory chest(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos, Blocks.CHEST);
        return (IInventory) TileEntity.class.cast(h.getBlockEntity(pos));
    }

    /** Storage that promises eight and then moves five: the chest must change by five as well. */
    private static void shortCommitKeepsTotal(GameTestHelper h) {
        BlockPos at = new BlockPos(2, 1, 2);
        IInventory chest = chest(h, at);
        chest.setInventorySlotContents(0, Stacks.of(Items.COBBLESTONE, 20));
        ResourcePort port = Platform.GET.neighbour(h.getLevel(), h.absolutePos(at), EnumFacing.UP).items();
        ResKey stone = Keys.in(Levels.registryAccess(h.getLevel())).of(Stacks.of(Items.COBBLESTONE));
        h.assertValueEqual(port.take(stone::equals, 8, (key, n, commit) -> Math.min(n, commit ? 5 : 8)), 5L, "items taken");
        h.assertValueEqual(port.count(stone), 15L, "items left after taking");
        h.assertValueEqual(port.fill(stone, 8, (key, n, commit) -> Math.min(n, commit ? 5 : 8)), 5L, "items put in");
        h.assertValueEqual(port.count(stone), 20L, "items there after putting in");
        h.succeed();
    }

    private static void moveKeepsTotal(GameTestHelper h) {
        BlockPos a = new BlockPos(2, 1, 2), b = new BlockPos(6, 1, 2);
        IInventory from = chest(h, a), to = chest(h, b);
        from.setInventorySlotContents(0, Stacks.of(Items.COBBLESTONE, 64));
        from.setInventorySlotContents(1, Stacks.of(Items.COBBLESTONE, 36));
        for (int i = 0; i < to.getSizeInventory(); i++) to.setInventorySlotContents(i, Stacks.of(Items.DIRT, 64));
        to.setInventorySlotContents(5, Stacks.of(Items.COBBLESTONE, 34));
        ResourcePort out = Platform.GET.neighbour(h.getLevel(), h.absolutePos(a), EnumFacing.UP).items();
        ResourcePort in = Platform.GET.neighbour(h.getLevel(), h.absolutePos(b), EnumFacing.UP).items();
        ResKey stone = Keys.in(Levels.registryAccess(h.getLevel())).of(Stacks.of(Items.COBBLESTONE));
        h.assertValueEqual(out.move(in, stone::equals, 1_000), 30L, "items moved");
        h.assertValueEqual(out.count(stone), 70L, "items left behind");
        h.assertValueEqual(in.count(stone), 64L, "items in the second chest");
        h.succeed();
    }
}

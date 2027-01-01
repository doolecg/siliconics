package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

final class PlatformTests {
    private PlatformTests() {}

    static void register() {
        SharedGameTests.add("moveKeepsTotal", 20, PlatformTests::moveKeepsTotal);
        SharedGameTests.add("shortCommitKeepsTotal", 20, PlatformTests::shortCommitKeepsTotal);
    }

    private static Container chest(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos, Blocks.CHEST);
        return (Container) BlockEntity.class.cast(h.getBlockEntity(pos));
    }

    /** Storage that promises eight and then moves five: the chest must change by five as well. */
    private static void shortCommitKeepsTotal(GameTestHelper h) {
        BlockPos at = new BlockPos(2, 1, 2);
        Container chest = chest(h, at);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 20));
        ResourcePort port = Platform.GET.neighbour(h.getLevel(), h.absolutePos(at), Direction.UP).items();
        ResKey stone = Keys.in(h.getLevel().registryAccess()).of(new ItemStack(Items.COBBLESTONE));
        TestCalls.assertValueEqual(h, port.take(stone::equals, 8, (key, n, commit) -> Math.min(n, commit ? 5 : 8)), 5L, "items taken");
        TestCalls.assertValueEqual(h, port.count(stone), 15L, "items left after taking");
        TestCalls.assertValueEqual(h, port.fill(stone, 8, (key, n, commit) -> Math.min(n, commit ? 5 : 8)), 5L, "items put in");
        TestCalls.assertValueEqual(h, port.count(stone), 20L, "items there after putting in");
        h.succeed();
    }

    private static void moveKeepsTotal(GameTestHelper h) {
        BlockPos a = new BlockPos(2, 1, 2), b = new BlockPos(6, 1, 2);
        Container from = chest(h, a), to = chest(h, b);
        from.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        from.setItem(1, new ItemStack(Items.COBBLESTONE, 36));
        for (int i = 0; i < to.getContainerSize(); i++) to.setItem(i, new ItemStack(Items.DIRT, 64));
        to.setItem(5, new ItemStack(Items.COBBLESTONE, 34));
        ResourcePort out = Platform.GET.neighbour(h.getLevel(), h.absolutePos(a), Direction.UP).items();
        ResourcePort in = Platform.GET.neighbour(h.getLevel(), h.absolutePos(b), Direction.UP).items();
        ResKey stone = Keys.in(h.getLevel().registryAccess()).of(new ItemStack(Items.COBBLESTONE));
        TestCalls.assertValueEqual(h, out.move(in, stone::equals, 1_000), 30L, "items moved");
        TestCalls.assertValueEqual(h, out.count(stone), 70L, "items left behind");
        TestCalls.assertValueEqual(h, in.count(stone), 64L, "items in the second chest");
        h.succeed();
    }
}

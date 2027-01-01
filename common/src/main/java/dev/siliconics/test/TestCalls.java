package dev.siliconics.test;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

/** What a test helper can do on newer versions and not on this one. */
final class TestCalls {
    private TestCalls() {}

    static <T> void assertValueEqual(GameTestHelper h, T actual, T expected, String what) {
        if (!Objects.equals(actual, expected)) throw new GameTestAssertException("Expected " + what + " to be " + expected + ", but was " + actual);
    }

    /** The box of the test's platform and the room above it. */
    static AABB bounds(GameTestHelper h) { return AABB.of(BoundingBox.fromCorners(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(31, 31, 31)))); }

    private static boolean dropped(GameTestHelper h, Item item) {
        return !h.getLevel().getEntities(EntityType.ITEM, bounds(h), e -> e.isAlive() && e.getItem().is(item)).isEmpty();
    }
    static void assertItemEntityPresent(GameTestHelper h, Item item) {
        if (!dropped(h, item)) throw new GameTestAssertException("Expected a dropped " + item);
    }
    static void assertItemEntityNotPresent(GameTestHelper h, Item item) {
        if (dropped(h, item)) throw new GameTestAssertException("Did not expect a dropped " + item);
    }
}

package dev.siliconics.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ResKeyTest {
    @Test void diskSizesMatchThePlan() {
        assertEquals(1_000, ResKey.item("minecraft:stone").unitKb());
        assertEquals(8_000, new ResKey(ResKey.Kind.ITEM, "minecraft:bow", "{a:1}").unitKb());
        assertEquals(1_000, 1_000 * ResKey.fluid("minecraft:water").unitKb());
    }

    @Test void dataMakesADifferentKey() {
        assertNotEquals(ResKey.item("a:b"), new ResKey(ResKey.Kind.ITEM, "a:b", "{x:1}"));
        assertEquals(ResKey.item("a:b"), ResKey.item("a:b"));
    }

    @Test void oppositeSides() {
        for (Side s : Side.ALL) {
            assertEquals(0, s.dx + s.opposite().dx);
            assertEquals(0, s.dy + s.opposite().dy);
            assertEquals(0, s.dz + s.opposite().dz);
        }
    }
}

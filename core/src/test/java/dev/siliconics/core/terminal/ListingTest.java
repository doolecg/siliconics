package dev.siliconics.core.terminal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ListingTest {
    private static final ResKey STONE = ResKey.item("minecraft:stone"), DIRT = ResKey.item("minecraft:dirt"), SAND = ResKey.item("minecraft:sand");

    @Test
    void packetHoldsOnlyChanges() {
        Listing listing = new Listing();
        listing.count(STONE, 10);
        listing.count(DIRT, 5);
        listing.count(SAND, 1);
        List<Listing.Line> first = listing.take(10_000);
        assertEquals(3, first.size());
        assertTrue(first.stream().allMatch(l -> l.key() != null), "the first mention carries the key");
        assertFalse(listing.pending());
        assertTrue(listing.take(10_000).isEmpty());

        listing.count(STONE, 10);
        listing.count(DIRT, 9);
        listing.count(DIRT, 5);
        assertTrue(listing.take(10_000).isEmpty(), "a count that came back is not a change");

        listing.count(DIRT, 7);
        List<Listing.Line> next = listing.take(10_000);
        assertEquals(1, next.size());
        assertNull(next.getFirst().key(), "the key was sent before");
        assertEquals(id(first, DIRT), next.getFirst().id());
        assertEquals(7, next.getFirst().count());
    }

    @Test
    void goneEntryIsSentOnceAndComesBackUnderANewNumber() {
        Listing listing = new Listing();
        listing.count(STONE, 3);
        int old = listing.take(10_000).getFirst().id();
        listing.count(STONE, 0);
        List<Listing.Line> gone = listing.take(10_000);
        assertEquals(0, gone.getFirst().count());
        assertFalse(gone.getFirst().craftable());
        assertNull(listing.key(old));
        listing.count(STONE, 2);
        Listing.Line back = listing.take(10_000).getFirst();
        assertNotNull(back.key());
        assertNotEquals(old, back.id());
        assertEquals(STONE, listing.key(back.id()));
    }

    @Test
    void craftableEntriesAreListedWithoutStock() {
        Listing listing = new Listing();
        listing.craftable(Set.of(STONE));
        Listing.Line line = listing.take(10_000).getFirst();
        assertEquals(0, line.count());
        assertTrue(line.craftable());
        listing.craftable(Set.of(STONE));
        assertFalse(listing.pending());
        listing.craftable(Set.of());
        assertFalse(listing.take(10_000).getFirst().craftable());
    }

    @Test
    void firstListIsSplitIntoPacketsOfSafeSize() {
        Listing listing = new Listing();
        for (int i = 0; i < 500; i++) listing.count(ResKey.item("mod:thing_" + i), i + 1);
        listing.count(new ResKey(ResKey.Kind.ITEM, "mod:huge", "x".repeat(5_000)), 1);
        List<Listing.Line> all = new ArrayList<>();
        int packets = 0;
        while (listing.pending()) {
            List<Listing.Line> packet = listing.take(1_000);
            assertFalse(packet.isEmpty(), "a packet must make progress");
            int size = packet.stream().mapToInt(Listing::bytes).sum();
            assertTrue(size <= 1_000 || packet.size() == 1, "packet of " + size);
            all.addAll(packet);
            packets++;
        }
        assertEquals(501, all.size());
        assertTrue(packets > 10);
    }

    @Test
    void theClientSideRebuildsTheListFromPackets() {
        Listing listing = new Listing();
        Mirror mirror = new Mirror();
        listing.count(STONE, 10);
        listing.count(DIRT, 5);
        mirror.apply(listing.take(10_000));
        listing.count(STONE, 0);
        listing.count(DIRT, 6);
        mirror.apply(listing.take(10_000));
        assertEquals(List.of(DIRT), mirror.entries().stream().map(Mirror.Entry::key).toList());
        assertEquals(6, mirror.entries().iterator().next().count());
        mirror.clear();
        assertTrue(mirror.entries().isEmpty());
    }

    private static int id(List<Listing.Line> lines, ResKey key) {
        return lines.stream().filter(l -> key.equals(l.key())).findFirst().orElseThrow().id();
    }

    @Test void numbersAreNotReusedByTheListThatReplacesOne() {
        Listing first = new Listing();
        ResKey stone = new ResKey(ResKey.Kind.ITEM, "minecraft:stone", ""), dirt = new ResKey(ResKey.Kind.ITEM, "minecraft:dirt", "");
        first.count(stone, 1);
        Listing second = new Listing(first.next());
        second.count(dirt, 1);
        int old = first.take(1_000).getFirst().id(), now = second.take(1_000).getFirst().id();
        assertNotEquals(old, now);
        assertNull(second.key(old));
    }
}

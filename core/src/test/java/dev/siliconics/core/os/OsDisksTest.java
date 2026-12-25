package dev.siliconics.core.os;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OsDisksTest {
    private static final UUID ID = new UUID(0, 1), OTHER = new UUID(0, 2);

    @Test void diskKeepsItsAddressAndJobsWhenMoved() {
        OsDisks all = new OsDisks();
        OsDisk d = all.create(ID, () -> 300);
        d.job(0, "every day do\nend");
        assertTrue(all.mount(1, ID, h -> true));
        all.unmount(1);
        assertTrue(all.mount(2, ID, h -> true));
        assertSame(d, all.at(2));
        assertNull(all.at(1));
        assertEquals("10.0.1.44", OsDisks.address(all.at(2).number()));
        assertEquals(1, d.written());
    }

    @Test void createNeverResetsOrAsksForASecondNumber() {
        OsDisks all = new OsDisks();
        OsDisk d = all.create(ID, () -> 7);
        assertSame(d, all.create(ID, () -> { throw new AssertionError("asked twice"); }));
    }

    @Test void mountIsRefusedOnlyWhileTheOtherHoldsIt() {
        OsDisks all = new OsDisks();
        all.create(ID, () -> 7);
        all.mount(1, ID, h -> true);
        assertFalse(all.mount(2, ID, h -> h == 1));
        assertEquals(1, all.disk(ID).host());
        // The world was saved before the drive was moved, and the game stopped before it was saved again.
        assertTrue(all.mount(2, ID, h -> false));
        assertNull(all.at(1));
    }

    @Test void oneHostHasOneDisk() {
        OsDisks all = new OsDisks();
        all.create(ID, () -> 7);
        all.create(OTHER, () -> 8);
        all.mount(1, ID, h -> true);
        all.mount(1, OTHER, h -> true);
        assertEquals(OTHER, all.at(1).id());
        assertEquals(0, all.disk(ID).host());
    }

    @Test void unknownDiskIsNotMounted() { assertFalse(new OsDisks().mount(1, ID, h -> true)); }

    @Test void removedDiskIsGone() {
        OsDisks all = new OsDisks();
        all.create(ID, () -> 7);
        all.mount(1, ID, h -> true);
        all.remove(ID);
        assertNull(all.disk(ID));
        assertNull(all.at(1));
    }

    @Test void loadedDiskIsWhereItWas() {
        OsDisks all = new OsDisks();
        all.put(new OsDisk(ID, 7, 3, List.of("a")));
        assertEquals("a", all.at(3).job(0));
        assertEquals(1, all.all().size());
    }

    @Test void shortJobListIsPadded() { assertEquals(8, new OsDisk(ID, 1, 0, List.of("a")).jobs().size()); }

    @Test void findsADiskByItsAddress() {
        OsDisks all = new OsDisks();
        UUID id = UUID.randomUUID();
        OsDisk disk = all.create(id, () -> 70_001);
        assertSame(disk, all.at("10.1.17.113"));
        assertNull(all.at("10.1.17.114"));
        assertNull(all.at("nowhere"));
        all.remove(id);
        assertNull(all.at("10.1.17.113"));
    }

    @Test void knowsWhatItsJobsListenFor() {
        OsDisk disk = new OsDisk(UUID.randomUUID(), 1, 0, List.of("when message restock do\nend", "every second do\nend", "when message ("));
        assertEquals("restock", disk.word(0));
        assertEquals("", disk.word(1));
        assertEquals("", disk.word(2));
        disk.mail().signal(0, "restock", disk.id());
        disk.job(0, "# note\nwhen message restock do\necho hi\nend");
        assertTrue(disk.mail().waiting().containsKey(0), "the same word still has a job");
        disk.job(0, "when message other do\nend");
        assertTrue(disk.mail().waiting().isEmpty(), "nothing listens for it now");
    }
}

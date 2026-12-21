package dev.siliconics.core.storage;

import static dev.siliconics.core.storage.Rig.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Journal.Place;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JournalTest {
    private static final Place HERE = new Place("minecraft:overworld", 3, -7), THERE = new Place("minecraft:the_nether", -1, 0);
    private static final ToLongFunction<Place> AS_NOTED = p -> Long.MAX_VALUE;

    @TempDir Path folder;

    private Journal open() throws IOException { return Journal.open(folder, 7, tag -> UnaryOperator.identity()); }

    /** A vault with one drive whose moves go into a journal. */
    private final class World {
        final Rig rig = new Rig(FailureMode.PERMANENT);
        final Journal journal;
        final Drive drive;

        World() throws IOException {
            journal = open();
            drive = rig.drive(SSD);
            rig.vault.journal(journal);
        }

        long move(Place at, ResKey key, long n) throws IOException {
            journal.at(() -> at);
            if (n > 0) drive.insert(key, n, true);
            else drive.extract(key, -n, true);
            journal.at(null);
            return journal.cut().seq();
        }
    }

    private List<Path> segments() throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }

    @Test void nothingIsWrittenWithoutMoves() throws IOException {
        World w = new World();
        w.drive.insert(STONE, 5, true);
        assertNull(w.journal.cut(), "a change with no place is no move");
        w.journal.saved(HERE, 1);
        w.journal.checkpoint(0);
        assertEquals(List.of(), segments());
        assertFalse(w.journal.busy());
    }

    @Test void aMoveThePlaceSavedIsMadeAgain() throws IOException {
        World w = new World();
        long first = w.move(HERE, STONE, 40);
        w.move(THERE, BOW, 2);
        w.journal.saved(HERE, 100);
        w.move(HERE, STONE, -15);
        w.journal.close();

        Journal back = open();
        assertTrue(back.unsettled());
        // The file of the drive has nothing: only the move before the save of its place counts.
        assertEquals(Map.of(w.drive.id(), Map.of(STONE, 40L)), back.replay(id -> 0, AS_NOTED));
        // The file has the first move and no other.
        assertEquals(Map.of(), back.replay(id -> first, AS_NOTED));
    }

    @Test void aMoveThePlaceNeverSavedIsTakenBack() throws IOException {
        World w = new World();
        w.move(HERE, STONE, 40);
        w.journal.saved(HERE, 100);
        long last = w.move(HERE, STONE, -15);
        w.journal.close();

        // The file has both moves, and the place only the first.
        assertEquals(Map.of(w.drive.id(), Map.of(STONE, 15L)), open().replay(id -> last, AS_NOTED));
    }

    @Test void aSaveThatNeverReachedTheDiskDoesNotCount() throws IOException {
        World w = new World();
        long first = w.move(HERE, STONE, 40);
        w.journal.saved(HERE, 100);
        w.journal.close();

        assertEquals(Map.of(), open().replay(id -> first, p -> 100));
        assertEquals(Map.of(w.drive.id(), Map.of(STONE, -40L)), open().replay(id -> first, p -> 99));
        assertEquals(Map.of(), open().replay(id -> 0, p -> 99));
    }

    @Test void whatWentInAndOutInOneTickIsNoMove() throws IOException {
        World w = new World();
        w.journal.at(() -> HERE);
        w.drive.insert(STONE, 8, true);
        w.drive.extract(STONE, 8, true);
        assertNull(w.journal.cut());
        assertFalse(w.journal.waiting());
    }

    @Test void aFrameThatWasCutOffCountsAsNeverWritten() throws IOException {
        World w = new World();
        w.move(HERE, STONE, 40);
        w.journal.saved(HERE, 100);
        w.move(HERE, DIAMOND, 3);
        w.journal.saved(HERE, 200);
        w.journal.close();
        Path file = segments().get(0);
        byte[] whole = Files.readAllBytes(file);

        for (int cut = 1; cut < 12; cut++) {
            Files.write(file, java.util.Arrays.copyOf(whole, whole.length - cut));
            // The last save is gone, so the move before it was not seen.
            assertEquals(Map.of(w.drive.id(), Map.of(STONE, 40L)), open().replay(id -> 0, AS_NOTED), "with " + cut + " bytes missing");
        }
        byte[] damaged = whole.clone();
        damaged[whole.length - 6] ^= 0x40;
        Files.write(file, damaged);
        assertEquals(Map.of(w.drive.id(), Map.of(STONE, 40L)), open().replay(id -> 0, AS_NOTED));

        Files.write(file, new byte[] {0, 0});
        assertEquals(Map.of(), open().replay(id -> 0, AS_NOTED));
        Files.write(file, whole);
        Files.write(file, new byte[] {9, 9, 9}, StandardOpenOption.APPEND);
        assertEquals(Map.of(w.drive.id(), Map.of(STONE, 40L, DIAMOND, 3L)), open().replay(id -> 0, AS_NOTED));
    }

    @Test void aNewStartWritesAfterWhatAKillLeft() throws IOException {
        World w = new World();
        w.move(HERE, STONE, 40);
        w.journal.close();
        Path file = segments().get(0);
        byte[] whole = Files.readAllBytes(file);
        Files.write(file, java.util.Arrays.copyOf(whole, whole.length - 3));

        World next = new World();
        assertFalse(next.journal.unsettled());
        long seq = next.move(THERE, BOW, 1);
        next.journal.saved(THERE, 5);
        next.journal.close();
        assertEquals(2, segments().size());
        assertEquals(Map.of(next.drive.id(), Map.of(BOW, 1L)), open().replay(id -> 0, AS_NOTED));
        assertEquals(Map.of(), open().replay(id -> seq, AS_NOTED));
    }

    @Test void keysOfAnOlderGameAreBroughtUpToDate() throws IOException {
        World w = new World();
        w.move(HERE, STONE, 40);
        w.journal.saved(HERE, 1);
        w.journal.close();
        Journal back = Journal.open(folder, 8, tag -> key -> tag == 7 ? DIAMOND : key);
        assertEquals(Map.of(w.drive.id(), Map.of(DIAMOND, 40L)), back.replay(id -> 0, AS_NOTED));
    }

    @Test void whatAStartSettledIsNeverJudgedAgain() throws IOException {
        World w = new World();
        long first = w.move(HERE, STONE, 40);
        w.journal.close();

        // The place was not saved, and the file has the move: it is taken back.
        Journal second = open();
        Map<UUID, Map<ResKey, Long>> changes = second.replay(id -> first, AS_NOTED);
        assertEquals(Map.of(w.drive.id(), Map.of(STONE, -40L)), changes);
        long settled = second.settle(changes);
        assertFalse(second.unsettled());
        assertTrue(settled > first);
        // The chest has its 40 again. It is saved in the new run, which must not make the old move count as seen.
        second.at(() -> HERE);
        second.note(w.drive.id(), DIAMOND, 1);
        long later = second.cut().seq();
        second.saved(HERE, 5);
        second.close();

        // Killed before the file of the drive was written again: the same answer, and the new move on top.
        assertEquals(Map.of(w.drive.id(), Map.of(STONE, -40L, DIAMOND, 1L)), open().replay(id -> first, AS_NOTED));
        // Killed after it: nothing is left to do.
        assertEquals(Map.of(), open().replay(id -> later, AS_NOTED));
        assertEquals(Map.of(w.drive.id(), Map.of(DIAMOND, -1L)), open().replay(id -> later, p -> 4));
    }

    @Test void segmentsGoOnceDrivesAndPlacesAreSaved() throws IOException {
        World w = new World();
        long first = w.move(HERE, STONE, 40);
        w.journal.checkpoint(0);
        w.move(THERE, STONE, 2);
        w.journal.checkpoint(0);
        assertEquals(2, segments().size());

        // The drives are written, but no place was saved.
        w.journal.checkpoint(w.journal.seq());
        w.journal.checkpoint(w.journal.seq());
        assertEquals(2, segments().size());

        w.journal.saved(HERE, 10);
        // A save noted since the last checkpoint may not be on disk yet.
        w.journal.checkpoint(w.journal.seq());
        assertEquals(3, segments().size());
        w.journal.checkpoint(first);
        assertEquals(2, segments().size(), "the first segment is done with");
        w.journal.checkpoint(w.journal.seq());
        assertEquals(2, segments().size(), "the other place is still not saved");

        w.journal.forget(THERE);
        w.journal.checkpoint(w.journal.seq());
        w.journal.checkpoint(w.journal.seq());
        assertEquals(List.of(), segments());
        assertFalse(w.journal.busy());
        assertEquals(Map.of(), open().replay(id -> 0, AS_NOTED));
    }

    @Test void aDriveThatBreaksInAMoveLosesNothingToThePlace() throws IOException {
        World w = new World();
        w.drive.insert(STONE, 10, true);
        w.journal.at(() -> HERE);
        w.drive.insert(DIAMOND, 1, true);
        w.drive.fail();
        w.journal.at(null);
        assertEquals(0, w.rig.vault.save(true).drives().get(0).contents().size(), "the wreck has it all");
        w.journal.saved(HERE, 1);
        w.journal.cut();
        w.journal.saved(HERE, 2);
        w.journal.close();
        assertEquals(Map.of(w.drive.id(), Map.of(DIAMOND, 1L)), open().replay(id -> 0, AS_NOTED));
    }

    @Test void discardLeavesNoFiles() throws IOException {
        World w = new World();
        w.move(HERE, STONE, 40);
        w.journal.checkpoint(0);
        w.move(HERE, STONE, 1);
        w.journal.discard();
        assertEquals(List.of(), segments());
    }

    // ------------------------------------------------------------------ a server that is killed again and again
    /** Chests in chunks, two drives, and copies of all of them that are written at moments of their own. */
    private final class Server {
        static final int PLACES = 6, CYCLE = 12;
        final Random random;
        final boolean lag, rollback;
        final List<Place> places = new ArrayList<>();
        final ResKey[] kinds = {STONE, DIAMOND};
        final UUID[] ids = {UUID.randomUUID(), UUID.randomUUID()};

        // The world as it runs.
        final Map<Place, Map<ResKey, Long>> chests = new HashMap<>();
        final List<Place> dirty = new ArrayList<>();
        Vault vault;
        Journal journal;
        long time = 1_000;
        /** What the files of the drives will hold once written, and the last entry they include. */
        final Map<UUID, Map<ResKey, Long>> held = new HashMap<>();
        final Map<UUID, Long> heldSeq = new HashMap<>();

        // What is on disk.
        final Map<Place, Map<ResKey, Long>> savedChests = new HashMap<>();
        final Map<Place, Long> savedAt = new HashMap<>();
        final Map<UUID, Map<ResKey, Long>> files = new HashMap<>();
        final Map<UUID, Long> fileSeq = new HashMap<>();

        // Writes on their way to the disk: when they land, and what they are.
        private record ChunkWrite(long lands, Place place, Map<ResKey, Long> chest, long time) {}
        private record FileWrite(long lands, UUID id, Map<ResKey, Long> counts, long seq) {}
        final List<ChunkWrite> chunkWrites = new ArrayList<>();
        final List<FileWrite> fileWrites = new ArrayList<>();
        long durable, writing;
        final Map<ResKey, Long> total = new HashMap<>();
        int undone, redone, kills;

        Server(long seed, boolean lag, boolean rollback) throws IOException {
            random = new Random(seed);
            this.lag = lag;
            this.rollback = rollback;
            for (int i = 0; i < PLACES; i++) {
                Place p = new Place(i % 2 == 0 ? "minecraft:overworld" : "minecraft:the_end", i, -i);
                places.add(p);
                Map<ResKey, Long> chest = new HashMap<>();
                for (ResKey k : kinds) chest.put(k, 500L);
                savedChests.put(p, chest);
                savedAt.put(p, time);
                for (ResKey k : kinds) total.merge(k, 500L, Long::sum);
            }
            for (UUID id : ids) {
                files.put(id, new HashMap<>());
                fileSeq.put(id, 0L);
            }
            start();
        }

        /** Starts from what is on disk, as the game does, and checks that nothing was lost or doubled. */
        private void start() throws IOException {
            journal = open();
            Map<UUID, Map<ResKey, Long>> changes = journal.replay(fileSeq::get, savedAt::get);
            Map<ResKey, Long> have = new HashMap<>();
            savedChests.values().forEach(chest -> chest.forEach((k, n) -> have.merge(k, n, Long::sum)));
            for (UUID id : ids) {
                Map<ResKey, Long> counts = new HashMap<>(files.get(id));
                for (var e : changes.getOrDefault(id, Map.of()).entrySet()) {
                    if (e.getValue() < 0) undone++; else redone++;
                    long now = counts.getOrDefault(e.getKey(), 0L) + e.getValue();
                    if (now < 0) {
                        // A drive cannot owe. What it would owe exists twice, as it would with two chests and a hopper.
                        total.merge(e.getKey(), -now, Long::sum);
                        e.setValue(e.getValue() - now);
                        now = 0;
                    }
                    if (now == 0) counts.remove(e.getKey()); else counts.put(e.getKey(), now);
                }
                counts.forEach((k, n) -> have.merge(k, n, Long::sum));
                held.put(id, counts);
            }
            assertEquals(total, have, "after kill " + kills + " at " + time);
            journal.atLeast(fileSeq.values().stream().mapToLong(Long::longValue).max().orElse(0));
            if (journal.unsettled()) journal.settle(changes);
            vault = new Vault(Rig.settings(FailureMode.OFF));
            UUID host = new UUID(0, 1);
            for (UUID id : ids) {
                Drive d = vault.create(id, SSD);
                vault.mount(host, id);
                held.get(id).forEach((k, n) -> assertEquals(n, d.insert(k, n, true)));
                heldSeq.put(id, journal.seq());
            }
            vault.drainChanged();
            vault.journal(journal);
            chests.clear();
            savedChests.forEach((p, chest) -> chests.put(p, new HashMap<>(chest)));
            dirty.clear();
        }

        void tick() throws IOException {
            time++;
            land();
            // The game saves chunks first in a tick.
            for (Place p : List.copyOf(dirty)) {
                if (random.nextInt(8) != 0) continue;
                dirty.remove(p);
                journal.saved(p, time);
                // A newer copy of a chunk takes the place of one that still waits to be written, and is written in its turn.
                long lands = time + (lag ? random.nextInt(CYCLE - 1) : 0);
                for (ChunkWrite w : chunkWrites) if (w.place.equals(p)) lands = w.lands;
                chunkWrites.removeIf(w -> w.place.equals(p));
                chunkWrites.add(new ChunkWrite(lands, p, new HashMap<>(chests.get(p)), time));
            }
            land();
            for (int moves = random.nextInt(5); moves > 0; moves--) {
                Place p = places.get(random.nextInt(PLACES));
                Drive d = vault.drive(ids[random.nextInt(ids.length)]);
                ResKey k = kinds[random.nextInt(kinds.length)];
                Map<ResKey, Long> chest = chests.get(p);
                journal.at(() -> p);
                if (random.nextBoolean()) {
                    long n = d.insert(k, Math.min(chest.get(k), 1 + random.nextInt(60)), true);
                    chest.merge(k, -n, Long::sum);
                } else {
                    chest.merge(k, d.extract(k, 1 + random.nextInt(60), true), Long::sum);
                }
                journal.at(null);
                if (!dirty.contains(p)) dirty.add(p);
            }
            journal.cut();
            vault.drainChanged().forEach((id, changes) -> {
                changes.forEach((k, n) -> { if (n == 0) held.get(id).remove(k); else held.get(id).put(k, n); });
                heldSeq.put(id, journal.seq());
            });
            if (time % CYCLE == 0) {
                journal.checkpoint(durable);
                // All files are written from the state of one moment, and each lands when it lands.
                if (fileWrites.isEmpty()) {
                    writing = journal.seq();
                    for (UUID id : ids) fileWrites.add(new FileWrite(time + random.nextInt(CYCLE * 2), id, new HashMap<>(held.get(id)), heldSeq.get(id)));
                }
            }
        }

        private void land() {
            chunkWrites.removeIf(w -> {
                if (w.lands > time) return false;
                savedChests.put(w.place, w.chest);
                savedAt.put(w.place, w.time);
                return true;
            });
            boolean were = !fileWrites.isEmpty();
            fileWrites.removeIf(w -> {
                if (w.lands > time) return false;
                files.put(w.id, w.counts);
                fileSeq.put(w.id, w.seq);
                return true;
            });
            if (were && fileWrites.isEmpty()) durable = writing;
        }

        /** Every write on its way is lost, and the server starts from what is on disk. */
        void kill() throws IOException {
            kills++;
            journal.close();
            chunkWrites.clear();
            fileWrites.clear();
            // The time of the world is saved seldom, so it may go back by more than the chunks did.
            if (rollback) time -= random.nextInt(200);
            start();
        }
    }

    private void killAgainAndAgain(boolean lag, boolean rollback) throws IOException {
        for (long seed = 1; seed <= 12; seed++) {
            Files.createDirectories(folder);
            try (Stream<Path> old = Files.list(folder)) {
                for (Path f : old.toList()) Files.delete(f);
            }
            Server s = new Server(seed, lag, rollback);
            for (int i = 0; i < 4_000; i++) {
                s.tick();
                if (s.random.nextInt(60) == 0) s.kill();
            }
            s.kill();
            assertTrue(s.kills > 30 && s.undone > 20 && s.redone > 20, s.kills + " kills, " + s.undone + " taken back, " + s.redone + " made again");
            assertTrue(segments().size() < 40, segments().size() + " segments were left lying");
        }
    }

    @Test void totalsHoldWhenWritesAreLost() throws IOException { killAgainAndAgain(true, false); }

    @Test void totalsHoldWhenTimeGoesBack() throws IOException { killAgainAndAgain(false, true); }
}

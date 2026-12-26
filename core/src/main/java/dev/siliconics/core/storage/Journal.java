package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import java.util.zip.CRC32;

/**
 * The moves between drives and the blocks of a world, written to a file in the tick they happen.
 *
 * <p>What a drive holds and what a chest holds are saved at different moments. After a server is killed the two may
 * differ by every move made in between. Each move is therefore noted here with the place whose saved copy holds its
 * other half, and each time such a place is saved that is noted too. On the next start {@link #replay} tells which
 * moves the saved places saw, and the drives are set to match: a move the place never saved is taken back, and one
 * it did save is made again if the drive's own file missed it.
 *
 * <p>The files are a row of segments, each a row of frames with a length and a checksum. A frame that was cut off or
 * damaged ends its segment, so a write the kill interrupted counts as never made. Used from the server thread only.
 */
public final class Journal implements Closeable {
    /** One chunk of one world. */
    public record Place(String world, int x, int z) {}

    /** What {@link #cut} wrote. */
    public record Cut(long seq, Set<Place> places) {}

    private static final int FORMAT = 1;
    private static final byte HEAD = 1, MOVES = 2, SAVED = 3, SETTLED = 4;
    private static final String SUFFIX = ".log";

    private record Move(long seq, Place place, UUID volume, ResKey key, long amount) {}
    private record Mark(long seq, Place place, long time) {}

    private final Path folder;
    private final long tag;
    /** Segments on disk by number, with the highest sequence number in each. */
    private final TreeMap<Long, Long> segments = new TreeMap<>();

    // What the files held when they were opened, less what an earlier start had already settled.
    private final List<Move> moves = new ArrayList<>();
    private final List<Mark> marks = new ArrayList<>();
    private long settled;
    private Map<UUID, Map<ResKey, Long>> owed = Map.of();

    private long seq;
    private FileChannel out;
    private long writing;
    private final Map<Place, Integer> places = new HashMap<>();
    private final Map<UUID, Integer> volumes = new HashMap<>();
    private final Map<ResKey, Integer> keys = new HashMap<>();

    private Supplier<Place> where;
    private Map<UUID, Map<ResKey, Long>> here;
    private final Map<Place, Map<UUID, Map<ResKey, Long>>> pending = new LinkedHashMap<>();
    /** Places with moves that no save of theirs has followed yet, and the first such move. */
    private final Map<Place, Long> waiting = new LinkedHashMap<>();
    private long settledBefore;

    private Journal(Path folder, long tag) {
        this.folder = folder;
        this.tag = tag;
    }

    /**
     * Reads the segments in a folder. Nothing is written or made until the first move.
     *
     * @param tag  a number kept with every segment written from now on, such as the version of the game
     * @param keys for the tag of a segment, what turns a key written then into the key of today
     */
    public static Journal open(Path folder, long tag, LongFunction<UnaryOperator<ResKey>> keys) throws IOException {
        Journal j = new Journal(folder, tag);
        if (!Files.isDirectory(folder)) return j;
        List<Long> numbers = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            files.forEach(f -> {
                String name = f.getFileName().toString();
                if (!name.endsWith(SUFFIX)) return;
                try {
                    numbers.add(Long.parseLong(name.substring(0, name.length() - SUFFIX.length())));
                } catch (NumberFormatException e) {
                    // Not one of ours.
                }
            });
        }
        Collections.sort(numbers);
        for (long n : numbers) j.segments.put(n, j.read(Files.readAllBytes(j.file(n)), keys));
        return j;
    }

    private Path file(long number) { return folder.resolve(number + SUFFIX); }

    // ------------------------------------------------------------------ reading
    /** Returns the highest sequence number in the segment. */
    private long read(byte[] bytes, LongFunction<UnaryOperator<ResKey>> fixes) {
        ByteBuffer in = ByteBuffer.wrap(bytes);
        List<Place> placeList = new ArrayList<>();
        List<UUID> volumeList = new ArrayList<>();
        List<ResKey> keyList = new ArrayList<>();
        UnaryOperator<ResKey> fix = null;
        long top = 0;
        while (in.remaining() >= 8) {
            int length = in.getInt();
            if (length <= 0 || length > in.remaining() - 4) break;
            ByteBuffer frame = in.slice(in.position(), length);
            in.position(in.position() + length);
            CRC32 sum = new CRC32();
            sum.update(frame.duplicate());
            if ((int) sum.getValue() != in.getInt()) break;
            try {
                byte type = frame.get();
                long number = number(frame);
                if (fix == null) {
                    // A segment of a format this version does not know is left alone.
                    if (type != HEAD || number(frame) != FORMAT) break;
                    fix = fixes.apply(frame.getLong());
                    continue;
                }
                for (long n = number(frame); n > 0; n--) placeList.add(new Place(text(frame), (int) signed(frame), (int) signed(frame)));
                for (long n = number(frame); n > 0; n--) volumeList.add(new UUID(frame.getLong(), frame.getLong()));
                for (long n = number(frame); n > 0; n--) {
                    ResKey.Kind kind = ResKey.Kind.values()[frame.get()];
                    keyList.add(fix.apply(new ResKey(kind, text(frame), text(frame))));
                }
                switch (type) {
                    case MOVES -> {
                        for (long p = number(frame); p > 0; p--) {
                            Place place = placeList.get((int) number(frame));
                            for (long v = number(frame); v > 0; v--) {
                                UUID volume = volumeList.get((int) number(frame));
                                for (long k = number(frame); k > 0; k--) {
                                    moves.add(new Move(number, place, volume, keyList.get((int) number(frame)), signed(frame)));
                                }
                            }
                        }
                    }
                    case SAVED -> marks.add(new Mark(number, placeList.get((int) number(frame)), signed(frame)));
                    case SETTLED -> {
                        Map<UUID, Map<ResKey, Long>> changes = new LinkedHashMap<>();
                        for (long v = number(frame); v > 0; v--) {
                            Map<ResKey, Long> of = changes.computeIfAbsent(volumeList.get((int) number(frame)), id -> new LinkedHashMap<>());
                            for (long k = number(frame); k > 0; k--) of.merge(keyList.get((int) number(frame)), signed(frame), Long::sum);
                        }
                        // Whoever wrote this had judged every move before it, so those are never judged again.
                        settled = number;
                        owed = changes;
                        moves.clear();
                        marks.clear();
                    }
                    default -> { }
                }
                top = Math.max(top, number);
            } catch (RuntimeException e) {
                break;
            }
        }
        seq = Math.max(seq, top);
        return top;
    }

    /** Whether the files hold moves that no start has judged yet. {@link #settle} must follow before any drive is saved. */
    public boolean unsettled() { return !moves.isEmpty(); }

    /**
     * What to add to each drive or array as its own file has it, so that it matches the places as they were saved.
     *
     * @param included for a drive or array, the last sequence number its file includes, 0 if it has no file
     * @param savedAt  for a place, the time of the copy that is on disk, or {@link Long#MAX_VALUE} to go by what the journal says of it
     */
    public Map<UUID, Map<ResKey, Long>> replay(ToLongFunction<UUID> included, ToLongFunction<Place> savedAt) {
        Map<UUID, Map<ResKey, Long>> out = new LinkedHashMap<>();
        Map<UUID, Long> has = new HashMap<>();
        ToLongFunction<UUID> file = id -> has.computeIfAbsent(id, included::applyAsLong);
        // What an earlier start worked out stands for every file that was not written after it.
        owed.forEach((volume, changes) -> {
            if (file.applyAsLong(volume) < settled) changes.forEach((key, n) -> add(out, volume, key, n));
        });
        // A place saw every move before the last of its saves that reached the disk.
        Map<Place, Long> onDisk = new HashMap<>();
        Map<Place, Long> seenBefore = new HashMap<>();
        for (Mark m : marks) {
            if (m.time <= onDisk.computeIfAbsent(m.place, savedAt::applyAsLong)) seenBefore.merge(m.place, m.seq, Math::max);
        }
        for (Move m : moves) {
            boolean seen = m.seq < seenBefore.getOrDefault(m.place, 0L);
            boolean inFile = m.seq <= file.applyAsLong(m.volume);
            if (seen && !inFile) add(out, m.volume, m.key, m.amount);
            else if (!seen && inFile) add(out, m.volume, m.key, -m.amount);
        }
        out.values().forEach(changes -> changes.values().removeIf(n -> n == 0));
        out.values().removeIf(Map::isEmpty);
        return out;
    }

    private static void add(Map<UUID, Map<ResKey, Long>> to, UUID volume, ResKey key, long n) {
        to.computeIfAbsent(volume, id -> new LinkedHashMap<>()).merge(key, n, Math::addExact);
    }

    /**
     * Writes down what {@link #replay} found, so that the moves it judged are never judged again: by the next start
     * the places may have been saved once more, with the moves undone, and would then seem to have seen them.
     * Returns the sequence number that the files of the changed drives must include from now on.
     */
    public long settle(Map<UUID, Map<ResKey, Long>> changes) throws IOException {
        rotate();
        Frame f = new Frame(SETTLED, ++seq);
        number(f.body, changes.size());
        for (var volume : changes.entrySet()) {
            number(f.body, f.volume(volume.getKey()));
            number(f.body, volume.getValue().size());
            for (var e : volume.getValue().entrySet()) {
                number(f.body, f.key(e.getKey()));
                signed(f.body, e.getValue());
            }
        }
        write(f);
        settled = seq;
        owed = changes;
        moves.clear();
        marks.clear();
        return seq;
    }

    // ------------------------------------------------------------------ writing
    /** The last sequence number given out. */
    public long seq() { return seq; }

    /** Makes sure that new sequence numbers are higher than this one, which a file outside the journal holds. */
    public void atLeast(long used) { seq = Math.max(seq, used); }

    /** Says where the other half of the moves that follow is kept, or null for moves that are not written down. Asked only if something moves. */
    public void at(Supplier<Place> place) {
        where = place;
        here = null;
    }

    /** Runs something whose changes are no moves to or from a place, such as the loss of a drive. */
    void quietly(Runnable inside) {
        Supplier<Place> before = where;
        at(null);
        try {
            inside.run();
        } finally {
            at(before);
        }
    }

    void note(UUID volume, ResKey key, long amount) {
        if (where == null) return;
        if (here == null) here = pending.computeIfAbsent(where.get(), p -> new LinkedHashMap<>());
        here.computeIfAbsent(volume, id -> new HashMap<>()).merge(key, amount, Long::sum);
    }

    /** Whether moves wait for {@link #cut}. */
    public boolean pending() { return !pending.isEmpty(); }

    /** Writes the moves noted since the last call as one frame, or returns null if there were none. */
    public Cut cut() throws IOException {
        if (pending.isEmpty()) return null;
        here = null;
        Frame f = new Frame(MOVES, seq + 1);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        Set<Place> written = new LinkedHashSet<>();
        for (var place : pending.entrySet()) {
            ByteArrayOutputStream inPlace = new ByteArrayOutputStream();
            int volumesHere = 0;
            for (var volume : place.getValue().entrySet()) {
                ByteArrayOutputStream inVolume = new ByteArrayOutputStream();
                int keysHere = 0;
                for (var e : volume.getValue().entrySet()) {
                    // What went in and came out again in the same tick is no move.
                    if (e.getValue() == 0) continue;
                    number(inVolume, f.key(e.getKey()));
                    signed(inVolume, e.getValue());
                    keysHere++;
                }
                if (keysHere == 0) continue;
                number(inPlace, f.volume(volume.getKey()));
                number(inPlace, keysHere);
                inVolume.writeTo(inPlace);
                volumesHere++;
            }
            if (volumesHere == 0) continue;
            number(body, f.place(place.getKey()));
            number(body, volumesHere);
            inPlace.writeTo(body);
            written.add(place.getKey());
        }
        pending.clear();
        if (written.isEmpty()) return null;
        number(f.body, written.size());
        body.writeTo(f.body);
        write(f);
        seq++;
        for (Place p : written) waiting.putIfAbsent(p, seq);
        return new Cut(seq, written);
    }

    /** Whether any place has moves that no save of it has followed. */
    public boolean waiting() { return !waiting.isEmpty(); }

    /** The places that have moves which no save of theirs has followed. */
    public Set<Place> waitingPlaces() { return Collections.unmodifiableSet(waiting.keySet()); }

    /**
     * Notes that a place is being saved with everything moved so far. Call it before the copy can reach the disk,
     * and {@link #cut} before it.
     *
     * @param time the time written into the copy, which {@link #replay} compares with what it finds on disk
     */
    public void saved(Place place, long time) throws IOException {
        if (!waiting.containsKey(place)) return;
        Frame f = new Frame(SAVED, seq + 1);
        number(f.body, f.place(place));
        signed(f.body, time);
        write(f);
        seq++;
        waiting.remove(place);
    }

    /** Stops waiting for a place that will never be saved, such as one in a world that is gone. */
    public void forget(Place place) { waiting.remove(place); }

    /** Whether there are segments that {@link #checkpoint} may yet remove. */
    public boolean busy() { return !segments.isEmpty(); }

    /**
     * Removes the segments that are no longer needed and starts a new one. A segment is needed until the files of the
     * drives include all of it and every place in it has been saved after its moves. Call it now and then, not every tick.
     *
     * @param durable the sequence number that the files of all drives are known to include on disk
     */
    public void checkpoint(long durable) throws IOException {
        rotate();
        // The saves noted before the last call have had the time between two calls to reach the disk.
        long done = Math.min(durable, settledBefore);
        while (!segments.isEmpty() && segments.firstEntry().getValue() <= done) Files.deleteIfExists(file(segments.pollFirstEntry().getKey()));
        settledBefore = waiting.isEmpty() ? seq : Collections.min(waiting.values()) - 1;
    }

    /** Removes every segment, for a journal that can no longer be kept: what it holds would be wrong at the next start. */
    public void discard() throws IOException {
        close();
        IOException failed = null;
        for (long n : List.copyOf(segments.keySet())) {
            try {
                Files.deleteIfExists(file(n));
                segments.remove(n);
            } catch (IOException e) {
                failed = e;
            }
        }
        if (failed != null) throw failed;
    }

    @Override public void close() throws IOException {
        if (out == null) return;
        try {
            out.close();
        } finally {
            out = null;
        }
    }

    private void rotate() throws IOException {
        close();
        places.clear();
        volumes.clear();
        keys.clear();
    }

    private void write(Frame f) throws IOException {
        if (out == null) {
            Files.createDirectories(folder);
            writing = segments.isEmpty() ? 1 : segments.lastKey() + 1;
            out = FileChannel.open(file(writing), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            segments.put(writing, 0L);
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            head.write(HEAD);
            number(head, 0);
            number(head, FORMAT);
            head.writeBytes(ByteBuffer.allocate(8).putLong(tag).array());
            put(head.toByteArray());
        }
        ByteArrayOutputStream all = new ByteArrayOutputStream(f.names.size() + f.body.size() + 16);
        all.write(f.type);
        number(all, f.seq);
        number(all, f.newPlaces);
        f.placeNames.writeTo(all);
        number(all, f.newVolumes);
        f.volumeNames.writeTo(all);
        number(all, f.newKeys);
        f.names.writeTo(all);
        f.body.writeTo(all);
        put(all.toByteArray());
        segments.put(writing, f.seq);
    }

    /** Not forced to the disk: what the system has taken survives the end of the server, which is the case this is for. */
    private void put(byte[] frame) throws IOException {
        CRC32 sum = new CRC32();
        sum.update(frame);
        ByteBuffer b = ByteBuffer.allocate(frame.length + 8);
        b.putInt(frame.length).put(frame).putInt((int) sum.getValue()).flip();
        while (b.hasRemaining()) out.write(b);
    }

    /** One frame being built. Names are written once in a segment and are numbers after that. */
    private final class Frame {
        final byte type;
        final long seq;
        final ByteArrayOutputStream placeNames = new ByteArrayOutputStream(), volumeNames = new ByteArrayOutputStream(), names = new ByteArrayOutputStream(), body = new ByteArrayOutputStream();
        int newPlaces, newVolumes, newKeys;

        Frame(byte type, long seq) {
            this.type = type;
            this.seq = seq;
        }

        int place(Place p) {
            Integer known = places.get(p);
            if (known != null) return known;
            text(placeNames, p.world);
            signed(placeNames, p.x);
            signed(placeNames, p.z);
            newPlaces++;
            places.put(p, places.size());
            return places.size() - 1;
        }

        int volume(UUID id) {
            Integer known = volumes.get(id);
            if (known != null) return known;
            volumeNames.writeBytes(ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array());
            newVolumes++;
            volumes.put(id, volumes.size());
            return volumes.size() - 1;
        }

        int key(ResKey k) {
            Integer known = keys.get(k);
            if (known != null) return known;
            names.write(k.kind().ordinal());
            text(names, k.id());
            text(names, k.data());
            newKeys++;
            keys.put(k, keys.size());
            return keys.size() - 1;
        }
    }

    // ------------------------------------------------------------------ numbers and text
    private static void number(ByteArrayOutputStream to, long n) {
        while ((n & ~0x7FL) != 0) {
            to.write((int) (n & 0x7F | 0x80));
            n >>>= 7;
        }
        to.write((int) n);
    }

    private static void signed(ByteArrayOutputStream to, long n) { number(to, n << 1 ^ n >> 63); }

    private static void text(ByteArrayOutputStream to, String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        number(to, bytes.length);
        to.writeBytes(bytes);
    }

    private static long number(ByteBuffer from) {
        long n = 0;
        for (int shift = 0; shift < 64; shift += 7) {
            byte b = from.get();
            n |= (long) (b & 0x7F) << shift;
            if (b >= 0) return n;
        }
        throw new IllegalStateException("A number in the journal is too long");
    }

    private static long signed(ByteBuffer from) {
        long n = number(from);
        return n >>> 1 ^ -(n & 1);
    }

    private static String text(ByteBuffer from) {
        long length = number(from);
        if (length > from.remaining()) throw new IllegalStateException("A text in the journal is cut off");
        byte[] bytes = new byte[(int) length];
        from.get(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}

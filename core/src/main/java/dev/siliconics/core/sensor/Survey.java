package dev.siliconics.core.sensor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** What a sensor has read, in squares of 4 × 4 blocks seen from above. */
public final class Survey {
    public static final int CELL = 4, MOST_BYTES = 512 * 1024;
    /** The kind that stands for open space underground. */
    public static final String OPEN = "open";
    private static final int CHUNK = 16, VERSION = 1, MOST_RANGE = 64, MOST_COUNT = 0xFFFF;
    /** The lowest height that can be noted. */
    private static final int LOWEST = -2_048, HEIGHTS = 4_096;

    /** How many there are in a square, and the highest of them. */
    public record Spot(int count, int x, int y, int z) {}
    /** A structure: its box from above and its middle. */
    public record Place(String kind, int minX, int minZ, int maxX, int maxZ, int x, int y, int z) {}
    public enum Read { WAITING, DONE, MISSING }

    private final int chunkX, chunkZ, range;
    private final Read[] read;
    /** For each kind and square: the count in the upper half, then where the highest one is. 0 for none. */
    private final Map<String, int[]> blocks = new TreeMap<>();
    private final Map<String, Long> totals = new TreeMap<>();
    private final Set<Place> places = new LinkedHashSet<>();

    /** @param range chunks it reaches in every direction from this one */
    public Survey(int chunkX, int chunkZ, int range) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.range = range;
        read = new Read[chunks() * chunks()];
        Arrays.fill(read, Read.WAITING);
    }

    public int range() { return range; }
    /** Chunks along one side. */
    public int chunks() { return 2 * range + 1; }
    /** Squares along one side. */
    public int side() { return chunks() * CHUNK / CELL; }
    /** The lowest block of the area. */
    private int lowX() { return (chunkX - range) * CHUNK; }
    private int lowZ() { return (chunkZ - range) * CHUNK; }

    /** The chunks of the area as x and z, the nearest first. */
    public List<int[]> order() {
        List<int[]> out = new ArrayList<>();
        for (int x = -range; x <= range; x++) for (int z = -range; z <= range; z++) out.add(new int[] {chunkX + x, chunkZ + z});
        out.sort(Comparator.comparingInt(c -> (c[0] - chunkX) * (c[0] - chunkX) + (c[1] - chunkZ) * (c[1] - chunkZ)));
        return out;
    }

    // ------------------------------------------------------------------ reading
    /** Notes one block. What lies outside the area is ignored. */
    public void add(String kind, int x, int y, int z) {
        int dx = x - lowX(), dz = z - lowZ(), blocksWide = side() * CELL;
        if (dx < 0 || dz < 0 || dx >= blocksWide || dz >= blocksWide || y < LOWEST || y >= LOWEST + HEIGHTS) return;
        int[] cells = blocks.computeIfAbsent(kind, k -> new int[side() * side()]);
        int at = dz / CELL * side() + dx / CELL, had = cells[at], count = Math.min(MOST_COUNT, (had >>> 16) + 1);
        int here = (y - LOWEST) << 4 | dx % CELL << 2 | dz % CELL;
        cells[at] = count << 16 | (had == 0 || y > height(had) ? here : had & 0xFFFF);
        totals.merge(kind, 1L, Long::sum);
    }
    private static int height(int cell) { return (cell >>> 4 & 0xFFF) + LOWEST; }

    /** Notes a structure. The same one twice counts once. */
    public void add(Place place) {
        int high = side() * CELL;
        if (place.maxX >= lowX() && place.maxZ >= lowZ() && place.minX < lowX() + high && place.minZ < lowZ() + high) places.add(place);
    }

    private int index(int x, int z) {
        int dx = x - chunkX + range, dz = z - chunkZ + range;
        return dx < 0 || dz < 0 || dx >= chunks() || dz >= chunks() ? -1 : dz * chunks() + dx;
    }
    public void read(int chunkX, int chunkZ, Read how) { if (index(chunkX, chunkZ) >= 0) read[index(chunkX, chunkZ)] = how; }
    /** What became of a chunk of the area. */
    public Read read(int chunkX, int chunkZ) { return read[index(chunkX, chunkZ)]; }
    /** The same by its place in the area, counted from the lowest corner. */
    public Read readAt(int column, int row) { return read[row * chunks() + column]; }
    public int count(Read how) {
        int n = 0;
        for (Read r : read) if (r == how) n++;
        return n;
    }

    // ------------------------------------------------------------------ what was found
    /** Open space first, then the rest by name. */
    public List<String> kinds() {
        Collection<String> all = new TreeSet<>(blocks.keySet());
        for (Place p : places) all.add(p.kind);
        List<String> out = new ArrayList<>();
        if (all.remove(OPEN)) out.add(OPEN);
        out.addAll(all);
        return out;
    }
    /** Blocks of this kind, or structures. */
    public long total(String kind) { return totals.getOrDefault(kind, 0L) + places.stream().filter(p -> p.kind.equals(kind)).count(); }

    /** What is in a square, or null for nothing of this kind. For a structure that covers the square it is one, with its middle. */
    public Spot at(String kind, int column, int row) {
        int[] cells = blocks.get(kind);
        int x = lowX() + column * CELL, z = lowZ() + row * CELL;
        if (cells != null) {
            int cell = cells[row * side() + column];
            return cell == 0 ? null : new Spot(cell >>> 16, x + (cell >>> 2 & 3), height(cell), z + (cell & 3));
        }
        for (Place p : places) if (p.kind.equals(kind) && p.minX < x + CELL && p.maxX >= x && p.minZ < z + CELL && p.maxZ >= z) return new Spot(1, p.x, p.y, p.z);
        return null;
    }

    // ------------------------------------------------------------------ keeping it
    /** All of it in few bytes, or null if that is more than {@link #MOST_BYTES}. */
    public byte[] save() {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(packed))) {
            out.writeByte(VERSION);
            out.writeInt(chunkX);
            out.writeInt(chunkZ);
            out.writeByte(range);
            for (Read r : read) out.writeByte(r.ordinal());
            out.writeInt(blocks.size());
            for (var e : blocks.entrySet()) {
                out.writeUTF(e.getKey());
                out.writeLong(totals.get(e.getKey()));
                int[] cells = e.getValue();
                out.writeInt((int) Arrays.stream(cells).filter(c -> c != 0).count());
                for (int i = 0; i < cells.length; i++) {
                    if (cells[i] == 0) continue;
                    out.writeShort(i);
                    out.writeInt(cells[i]);
                }
            }
            out.writeInt(places.size());
            for (Place p : places) {
                out.writeUTF(p.kind);
                for (int n : new int[] {p.minX, p.minZ, p.maxX, p.maxZ, p.x, p.y, p.z}) out.writeInt(n);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return packed.size() > MOST_BYTES ? null : packed.toByteArray();
    }

    /** What {@link #save} gave, or null if it cannot be read. */
    public static Survey load(byte[] bytes) {
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(bytes)))) {
            if (in.readByte() != VERSION) return null;
            int x = in.readInt(), z = in.readInt(), range = in.readByte();
            if (range < 0 || range > MOST_RANGE) return null;
            Survey out = new Survey(x, z, range);
            for (int i = 0; i < out.read.length; i++) out.read[i] = Read.values()[in.readByte()];
            for (int kinds = in.readInt(); kinds > 0; kinds--) {
                String kind = in.readUTF();
                out.totals.put(kind, in.readLong());
                int[] cells = new int[out.side() * out.side()];
                for (int n = in.readInt(); n > 0; n--) cells[in.readUnsignedShort()] = in.readInt();
                out.blocks.put(kind, cells);
            }
            for (int n = in.readInt(); n > 0; n--) out.places.add(new Place(in.readUTF(), in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt(), in.readInt()));
            return out;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}

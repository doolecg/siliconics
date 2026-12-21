package dev.siliconics.pocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** The worlds that are stored, and what became of those that were taken out again. */
final class PocketData extends Saves.Data {
    private record Gone(int id, GlobalPos to) {}
    private static final Codec<Gone> GONE = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Gone::id), GlobalPos.CODEC.fieldOf("to").forGetter(Gone::to)).apply(i, Gone::new));
    private static final Codec<PocketData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("next").forGetter((PocketData d) -> d.next),
            Pocket.CODEC.listOf().fieldOf("worlds").forGetter((PocketData d) -> List.copyOf(d.worlds.values())),
            GONE.listOf().fieldOf("gone").forGetter((PocketData d) -> d.gone.entrySet().stream().map(e -> new Gone(e.getKey(), e.getValue())).toList()),
            Pocket.CODEC.listOf().fieldOf("loaded").forGetter((PocketData d) -> List.copyOf(d.loaded.values()))).apply(i, PocketData::new));
    private static final Saves.File<PocketData> FILE = Saves.file("pockets", PocketData::new, CODEC);

    private int next = 1;
    private final Map<Integer, Pocket> worlds = new HashMap<>();
    /** Where a world was set down, for a player who was not there when it happened. */
    private final Map<Integer, GlobalPos> gone = new HashMap<>();
    /** Plots whose chunks are kept loaded. A world that has just been taken out is still among them for a while. */
    final Map<Integer, Pocket> loaded = new HashMap<>();

    private PocketData() {}
    private PocketData(int next, List<Pocket> worlds, List<Gone> gone, List<Pocket> loaded) {
        this.next = next;
        worlds.forEach(w -> this.worlds.put(w.id(), w));
        gone.forEach(g -> this.gone.put(g.id, g.to));
        loaded.forEach(w -> this.loaded.put(w.id(), w));
    }

    static PocketData of(MinecraftServer server) { return FILE.of(server); }

    Pocket add(int width, int height, int depth, int blocks) {
        Pocket p = new Pocket(next++, width, height, depth, blocks);
        worlds.put(p.id(), p);
        setDirty();
        return p;
    }
    @Nullable Pocket world(int id) { return worlds.get(id); }
    @Nullable GlobalPos gone(int id) { return gone.get(id); }
    void discard(int id) { if (worlds.remove(id) != null) setDirty(); }
    void remove(int id, GlobalPos to) {
        worlds.remove(id);
        gone.put(id, to);
        setDirty();
    }
}

package dev.siliconics.nas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

/**
 * The backups of a world, by what holds them: the host id of a NAS, or the id of a tape. They are kept out of the
 * items because a long list on an item would be sent to every client that sees it.
 */
final class Backups extends Saves.Data {
    private record Held(UUID holder, List<Backup> backups) {
        static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("holder").forGetter(Held::holder), Saves.list(Backup.CODEC).fieldOf("backups").forGetter(Held::backups)).apply(i, Held::new));
    }

    private static final Codec<Backups> CODEC = Saves.list(Held.CODEC).xmap(Backups::new,
            b -> b.held.entrySet().stream().map(e -> new Held(e.getKey(), e.getValue())).toList());
    private static final Saves.File<Backups> FILE = Saves.file("nas_backups", Backups::new, CODEC);

    private final Map<UUID, List<Backup>> held = new HashMap<>();

    private Backups() {}
    private Backups(List<Held> saved) { saved.forEach(h -> held.put(h.holder, new ArrayList<>(h.backups))); }

    static Backups of(MinecraftServer server) { return FILE.of(server); }

    List<Backup> on(UUID holder) { return List.copyOf(held.getOrDefault(holder, List.of())); }

    long sizeKb(UUID holder) {
        long n = 0;
        for (Backup b : held.getOrDefault(holder, List.of())) n += b.sizeKb();
        return n;
    }

    void add(UUID holder, Backup backup) {
        held.computeIfAbsent(holder, k -> new ArrayList<>()).add(backup);
        setDirty();
    }

    void remove(UUID holder, UUID backup) {
        List<Backup> list = held.get(holder);
        if (list != null && list.removeIf(b -> b.id().equals(backup))) setDirty();
    }

    void drop(UUID holder) { if (held.remove(holder) != null) setDirty(); }

    void move(UUID from, UUID to) {
        List<Backup> list = held.remove(from);
        if (list == null || list.isEmpty()) return;
        held.computeIfAbsent(to, key -> new ArrayList<>()).addAll(list);
        setDirty();
    }
}

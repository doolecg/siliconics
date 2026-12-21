package dev.siliconics.nas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Snapshot;
import dev.siliconics.network.GraphCodecs;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/**
 * One snapshot as a target keeps it. It is a list of amounts and holds no items.
 *
 * @param taken  game time in ticks
 * @param source name of the NAS it was taken from, as the player knows it
 */
public record Backup(UUID id, long taken, String source, Set<UUID> hosts, Map<ResKey, Long> counts) {
    static final Codec<Backup> CODEC = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Backup::id), Codec.LONG.fieldOf("taken").forGetter(Backup::taken), Codec.STRING.fieldOf("source").forGetter(Backup::source),
            GraphCodecs.set(UUIDUtil.CODEC).fieldOf("hosts").forGetter(Backup::hosts), GraphCodecs.AMOUNTS.fieldOf("counts").forGetter(Backup::counts)
    ).apply(i, Backup::new));

    public Snapshot snapshot() { return new Snapshot(counts, hosts); }
    /** Space it takes on its target, in KB. */
    public long sizeKb() { return snapshot().sizeKb(); }
}

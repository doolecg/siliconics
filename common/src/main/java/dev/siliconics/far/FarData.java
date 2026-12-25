package dev.siliconics.far;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jspecify.annotations.Nullable;

/** What relays and links have to remember about blocks that may not be loaded. */
public final class FarData extends Saves.Data {
    /** @param bridge the radio link, shared by both dishes. {@code hub} joins this dish to the others of its relay. */
    record Pair(long partner, int bridge, int hub) {}
    /**
     * @param bridge only used between two links
     * @param device the id of the link itself, by which it is known again after another mod has carried it elsewhere
     */
    record Bound(LinkTool.Target target, int bridge, long device) {}
    /** A relay computer that keeps chunks loaded. */
    record Claim(UUID owner, Set<Long> chunks) {}

    private record SavedPair(long dish, long partner, int bridge, int hub) {}
    private record SavedLink(GlobalPos at, LinkTool.Target target, int bridge, long device) {}
    private record SavedClaim(GlobalPos at, UUID owner, List<Long> chunks) {}

    private static final Codec<SavedPair> PAIR = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("dish").forGetter(SavedPair::dish), Codec.LONG.fieldOf("partner").forGetter(SavedPair::partner),
            Codec.INT.fieldOf("bridge").forGetter(SavedPair::bridge), Codec.INT.fieldOf("hub").forGetter(SavedPair::hub)).apply(i, SavedPair::new));
    private static final Codec<SavedLink> LINK = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.fieldOf("at").forGetter(SavedLink::at), LinkTool.Target.CODEC.fieldOf("target").forGetter(SavedLink::target),
            Codec.INT.fieldOf("bridge").forGetter(SavedLink::bridge), Codec.LONG.optionalFieldOf("device", 0L).forGetter(SavedLink::device)).apply(i, SavedLink::new));
    private static final Codec<SavedClaim> CLAIM = RecordCodecBuilder.create(i -> i.group(
            GlobalPos.CODEC.fieldOf("at").forGetter(SavedClaim::at), UUIDUtil.CODEC.fieldOf("owner").forGetter(SavedClaim::owner),
            Codec.LONG.listOf().fieldOf("chunks").forGetter(SavedClaim::chunks)).apply(i, SavedClaim::new));

    private static final Codec<FarData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Saves.list(PAIR).fieldOf("dishes").forGetter((FarData d) -> d.dishes.entrySet().stream().map(e -> new SavedPair(e.getKey(), e.getValue().partner, e.getValue().bridge, e.getValue().hub)).toList()),
            Saves.list(LINK).fieldOf("links").forGetter((FarData d) -> d.links.entrySet().stream().map(e -> new SavedLink(e.getKey(), e.getValue().target, e.getValue().bridge, e.getValue().device)).toList()),
            Saves.list(CLAIM).fieldOf("relays").forGetter((FarData d) -> d.relays.entrySet().stream().map(e -> new SavedClaim(e.getKey(), e.getValue().owner, List.copyOf(e.getValue().chunks))).toList())
    ).apply(i, FarData::new));
    private static final Saves.File<FarData> FILE = Saves.file("far", FarData::new, CODEC);

    final Map<Long, Pair> dishes = new HashMap<>();
    final Map<GlobalPos, Bound> links = new HashMap<>();
    final Map<GlobalPos, Claim> relays = new HashMap<>();

    /** Counts up whenever something here changes. */
    long version;

    private FarData() {}

    private FarData(List<SavedPair> pairs, List<SavedLink> bound, List<SavedClaim> claims) {
        pairs.forEach(p -> dishes.put(p.dish, new Pair(p.partner, p.bridge, p.hub)));
        bound.forEach(l -> links.put(l.at, new Bound(l.target, l.bridge, l.device)));
        claims.forEach(c -> relays.put(c.at, new Claim(c.owner, new java.util.HashSet<>(c.chunks))));
    }

    @Override public void setDirty(boolean dirty) {
        if (dirty) version++;
        super.setDirty(dirty);
    }

    static FarData of(MinecraftServer server) { return FILE.of(server); }
    public static FarData of(DimensionDataStorage files) { return FILE.of(files, null); }

    /** The dish this one is paired with, or 0. */
    public long partner(long dish) {
        Pair p = dishes.get(dish);
        return p == null ? 0 : p.partner;
    }
    /** What the link at this place is bound to, or null. */
    public LinkTool.@Nullable Target bound(GlobalPos link) {
        Bound b = links.get(link);
        return b == null ? null : b.target;
    }
    /** Whether the relay computer at this place keeps chunks loaded. */
    public boolean loads(GlobalPos computer) { return relays.containsKey(computer); }

    static boolean isLink(ResourceLocation block) { return block.equals(Far.LINK.id); }
}

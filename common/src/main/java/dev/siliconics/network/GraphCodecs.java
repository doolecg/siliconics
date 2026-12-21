package dev.siliconics.network;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Keys;
import dev.siliconics.Saves;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.Device;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.UUIDUtil;

/** Save forms of the plain records in core. */
public final class GraphCodecs {
    private GraphCodecs() {}

    /** Ids as text, because only text can be the key of a saved map. */
    public static final Codec<Long> ID = number(Long::parseLong);
    private static final Codec<Integer> NUMBER = number(Integer::parseInt);
    private static <N extends Number> Codec<N> number(Function<String, N> parse) {
        return Codec.STRING.comapFlatMap(s -> {
            try {
                return DataResult.success(parse.apply(s));
            } catch (NumberFormatException e) {
                return DataResult.error(() -> "Not a number: " + s);
            }
        }, Object::toString);
    }

    /**
     * A name that this version does not know is an error of the entry it stands in and never an exception, which would
     * cost the whole file or block. Lists made with {@link Saves#list} then leave that entry out.
     */
    public static <E extends Enum<E>> Codec<E> names(Class<E> type) {
        return Codec.STRING.comapFlatMap(s -> {
            for (E e : type.getEnumConstants()) if (e.name().equals(s)) return DataResult.success(e);
            return DataResult.error(() -> "Unknown " + type.getSimpleName() + " " + s);
        }, Enum::name);
    }
    /** For settings on items and blocks, where a name from another version is better read as the usual choice than lost with the rest. */
    public static <E extends Enum<E>> Codec<E> names(Class<E> type, E otherwise) {
        return Codec.STRING.xmap(s -> {
            for (E e : type.getEnumConstants()) if (e.name().equals(s)) return e;
            Siliconics.LOG.warn("Read the unknown {} {} as {}", type.getSimpleName(), s, otherwise);
            return otherwise;
        }, Enum::name);
    }
    public static <T> Codec<Set<T>> set(Codec<T> codec) { return Saves.list(codec).xmap(Set::copyOf, List::copyOf); }

    private static final Codec<ResKey> PLAIN_KEY = RecordCodecBuilder.create(i -> i.group(
            names(ResKey.Kind.class).optionalFieldOf("kind", ResKey.Kind.ITEM).forGetter(ResKey::kind), Codec.STRING.fieldOf("id").forGetter(ResKey::id),
            Codec.STRING.optionalFieldOf("data", "").forGetter(ResKey::data)).apply(i, ResKey::new));
    /** A key that an older game saved comes in as this game names it, so that a renamed item stays within reach. */
    public static final Codec<ResKey> KEY = new Codec<>() {
        @Override public <T> DataResult<T> encode(ResKey input, DynamicOps<T> ops, T prefix) { return PLAIN_KEY.encode(input, ops, prefix); }
        @Override public <T> DataResult<Pair<ResKey, T>> decode(DynamicOps<T> ops, T input) {
            return PLAIN_KEY.decode(ops, input).map(read -> read.mapFirst(key -> Keys.updated(key, Saves.game(), ops)));
        }
    };
    public static final Codec<ResAmount> AMOUNT = RecordCodecBuilder.create(i -> i.group(
            KEY.fieldOf("key").forGetter(ResAmount::key), Codec.LONG.fieldOf("n").forGetter(ResAmount::amount)).apply(i, ResAmount::new));
    public static final Codec<Map<ResKey, Long>> AMOUNTS = Saves.list(AMOUNT).xmap(
            l -> { Map<ResKey, Long> m = new java.util.LinkedHashMap<>(); l.forEach(a -> m.merge(a.key(), a.amount(), Long::sum)); return m; },
            m -> m.entrySet().stream().map(e -> new ResAmount(e.getKey(), e.getValue())).toList());

    static final Codec<PortRef> PORT = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("device").forGetter(PortRef::device), Codec.INT.fieldOf("port").forGetter(PortRef::port)).apply(i, PortRef::new));
    static final Codec<Run> RUN = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(Run::id), PORT.fieldOf("a").forGetter(Run::a), PORT.fieldOf("b").forGetter(Run::b),
            RunInfo.TYPE.fieldOf("type").forGetter(Run::type), Codec.INT.fieldOf("length").forGetter(Run::length),
            Codec.LONG.listOf().optionalFieldOf("taps", List.of()).forGetter(Run::taps)).apply(i, Run::new));
    static final Codec<Device> DEVICE = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("id").forGetter(Device::id), names(Role.class).fieldOf("role").forGetter(Device::role),
            Codec.INT.fieldOf("ports").forGetter(Device::ports)).apply(i, Device::new));
    static final Codec<NetGraph.Settings> SETTINGS = RecordCodecBuilder.create(i -> i.group(
            DEVICE.fieldOf("device").forGetter(NetGraph.Settings::device), Codec.BOOL.fieldOf("up").forGetter(NetGraph.Settings::up),
            Codec.INT.optionalFieldOf("vlan", 0).forGetter(NetGraph.Settings::vlan),
            Codec.unboundedMap(NUMBER, Codec.INT).optionalFieldOf("port_vlans", Map.of()).forGetter(NetGraph.Settings::portVlans),
            set(Codec.INT).optionalFieldOf("joins", Set.of()).forGetter(NetGraph.Settings::routerJoins)).apply(i, NetGraph.Settings::new));
    static final Codec<NetGraph.Bridge> BRIDGE = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(NetGraph.Bridge::id), Codec.LONG.fieldOf("a").forGetter(NetGraph.Bridge::a),
            Codec.LONG.fieldOf("b").forGetter(NetGraph.Bridge::b), Codec.DOUBLE.fieldOf("gb").forGetter(NetGraph.Bridge::gb)).apply(i, NetGraph.Bridge::new));
    static final Codec<NetGraph.Snapshot> SNAPSHOT = RecordCodecBuilder.create(i -> i.group(
            Saves.list(SETTINGS).fieldOf("devices").forGetter(NetGraph.Snapshot::devices), Saves.list(RUN).fieldOf("runs").forGetter(NetGraph.Snapshot::runs),
            Saves.list(BRIDGE).optionalFieldOf("bridges", List.of()).forGetter(NetGraph.Snapshot::bridges)).apply(i, GraphCodecs::whole));

    /** Without the cables and links of devices that were left out, which the graph would refuse. Such a device joins again from its block. */
    private static NetGraph.Snapshot whole(List<NetGraph.Settings> devices, List<Run> runs, List<NetGraph.Bridge> bridges) {
        Set<Long> known = new java.util.HashSet<>();
        devices.forEach(s -> known.add(s.device().id()));
        List<Run> joined = runs.stream().filter(r -> known.contains(r.a().device()) && known.contains(r.b().device()) && known.containsAll(r.taps())).toList();
        List<NetGraph.Bridge> linked = bridges.stream().filter(b -> known.contains(b.a()) && known.contains(b.b())).toList();
        int lost = runs.size() - joined.size() + bridges.size() - linked.size();
        if (lost > 0) Saves.skipped(lost + " cables or links of devices that were left out");
        return new NetGraph.Snapshot(devices, joined, linked);
    }

    public static final Codec<Set<Right>> RIGHTS = set(names(Right.class));
    public static final Codec<Access> ACCESS = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("owner").forGetter(Access::owner),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, RIGHTS).optionalFieldOf("players", Map.of()).forGetter(Access::players),
            Codec.unboundedMap(Codec.STRING, RIGHTS).optionalFieldOf("teams", Map.of()).forGetter(Access::teams),
            RIGHTS.optionalFieldOf("everyone", Set.of()).forGetter(Access::everyone)).apply(i, Access::new));
}

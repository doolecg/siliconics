package dev.siliconics.whole;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.core.security.Right;
import dev.siliconics.far.Bridges;
import dev.siliconics.far.Links;
import dev.siliconics.network.Networks;
import dev.siliconics.pocket.Pockets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Which Receiver belongs to which Broadcaster. The ends go by the ids of their devices, so this is known also while neither is
 * loaded. A Receiver has one Broadcaster, and a Broadcaster has as many Receivers as there are qubits for.
 */
public final class Tunnels extends Saves.Data {
    /** @param bridge the join between the two in the graph of the network */
    record Way(long from, long to, int bridge) {
        private static final Codec<Way> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("from").forGetter(Way::from), Codec.LONG.fieldOf("to").forGetter(Way::to), Codec.INT.fieldOf("bridge").forGetter(Way::bridge)).apply(i, Way::new));
    }
    /** Who holds the qubits of one way. */
    public record Loan(long receiver) {}

    private static final Saves.File<Tunnels> FILE = Saves.file("tunnels", Tunnels::new,
            Saves.list(Way.CODEC).fieldOf("ways").codec().xmap(Tunnels::new, t -> List.copyOf(t.ways.values())));

    /** By the id of the Receiver. */
    private final Map<Long, Way> ways = new LinkedHashMap<>();

    private Tunnels() {}
    private Tunnels(List<Way> read) { read.forEach(w -> ways.put(w.to, w)); }

    static Tunnels of(MinecraftServer server) { return FILE.of(server); }

    /** The ways that start at this Broadcaster, oldest first. */
    List<Way> from(long broadcaster) { return ways.values().stream().filter(w -> w.from == broadcaster).toList(); }
    @Nullable Way to(long receiver) { return ways.get(receiver); }

    /** The end of a tunnel that this block belongs to, or null. */
    public static @Nullable TunnelEnd at(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockPos core = state.getBlock() instanceof FrameBlock f ? f.core(state, pos) : pos;
        return core != null && level.isLoaded(core) && level.getBlockEntity(core) instanceof TunnelEnd e ? e : null;
    }
    public static boolean isEnd(ResourceLocation block) { return block.equals(Wholes.BROADCASTER.id) || block.equals(Wholes.RECEIVER.id); }

    /** Links two ends, of which only the first has to be loaded. Returns why not as a translation key, or null when done. */
    public static @Nullable String link(ServerPlayer player, TunnelEnd end, GlobalPos other) {
        ServerLevel here = (ServerLevel) end.getLevel();
        MinecraftServer server = here.getServer();
        Networks n = Networks.of(server);
        n.attach(end);
        Networks.Entry far = null;
        for (Networks.Entry e : n.entries()) if (e.pos().equals(other) && e.kind().equals((end.receiver() ? Wholes.BROADCASTER : Wholes.RECEIVER).get().getDescriptionId())) far = e;
        ServerLevel there = server.getLevel(other.dimension());
        if (far == null || there == null) return "siliconics.tunnel.gone";
        GlobalPos at = GlobalPos.of(here.dimension(), end.getBlockPos());
        // Nothing leaves a stored world by itself, so an end in there would lead nowhere.
        if (at.dimension().equals(Pockets.LEVEL) || other.dimension().equals(Pockets.LEVEL)) return "siliconics.tunnel.in_world";
        String reach = Links.outOfReach(at, other);
        if (reach != null) return reach;
        if (!player.mayInteract(here, at.pos()) || !player.mayInteract(there, other.pos())) return "siliconics.link.protected";
        if (!n.allows(player, end.device().id(), Right.REWIRE) || !n.allows(player, far.id(), Right.REWIRE)) return "siliconics.refused.rewire";
        if (!n.mayJoin(player, end.device().id(), far.id())) return "siliconics.refused.older";
        long from = end.receiver() ? far.id() : end.device().id(), to = end.receiver() ? end.device().id() : far.id();
        Tunnels data = of(server);
        Way old = data.ways.get(to);
        if (old == null || old.from != from) {
            if (old != null) data.cut(n, old);
            data.ways.put(to, new Way(from, to, n.newRunId()));
            data.setDirty();
        }
        // The other end may lie in chunks that nobody has loaded. From now on it keeps them loaded itself.
        if (Wholes.TUNNEL_LOADS.get()) {
            loadAround(here, at.pos(), true);
            loadAround(there, other.pos(), true);
            for (long id : new long[] {from, to}) if (n.device(id) != null && n.device(id).host instanceof TunnelEnd e) e.asked();
        }
        for (long id : new long[] {from, to}) changed(n, id);
        return null;
    }

    /** Ends one way. */
    static void part(MinecraftServer server, long receiver) {
        Networks n = Networks.of(server);
        Tunnels data = of(server);
        Way w = data.ways.get(receiver);
        if (w == null) return;
        data.cut(n, w);
        data.setDirty();
        for (long id : new long[] {w.from, w.to}) changed(n, id);
    }
    /** Ends every way of an end. */
    public static void part(MinecraftServer server, TunnelEnd end) {
        long id = end.device().id();
        for (Way w : new ArrayList<>(of(server).ways.values())) if (w.from == id || w.to == id) part(server, w.to);
    }
    private void cut(Networks n, Way w) {
        ways.remove(w.to);
        Bridges.cut(n, w.bridge);
        // An end that is not loaded cannot let go of its chunks by itself. If it still needs them, it asks again once it loads.
        for (long id : new long[] {w.from, w.to}) {
            Networks.Entry e = n.entry(id);
            ServerLevel level = e == null || n.device(id) != null ? null : n.server().getLevel(e.pos().dimension());
            if (level != null) loadAround(level, e.pos().pos(), false);
        }
    }
    private static void loadAround(ServerLevel level, BlockPos pos, boolean on) { dev.siliconics.block.MachineEntity.loadAround(level, pos, on); }
    private static void changed(Networks n, long id) { if (n.device(id) != null && n.device(id).host instanceof TunnelEnd e) e.waysChanged(); }
}

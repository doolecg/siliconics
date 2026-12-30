package dev.siliconics.whole;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.core.security.Right;
import dev.siliconics.far.Bridges;
import dev.siliconics.far.Links;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.States;
import dev.siliconics.network.Networks;
import dev.siliconics.pocket.Pockets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.block.state.IBlockState;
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
    public static @Nullable TunnelEnd at(WorldServer level, BlockPos pos) {
        IBlockState state = States.at(level, pos);
        BlockPos core = state.getBlock() instanceof FrameBlock f ? f.core(state, pos) : pos;
        return core != null && level.isBlockLoaded(core) && level.getTileEntity(core) instanceof TunnelEnd e ? e : null;
    }
    public static boolean isEnd(ResourceLocation block) { return block.equals(Wholes.BROADCASTER.id) || block.equals(Wholes.RECEIVER.id); }

    /** Links two ends, of which only the first has to be loaded. Returns why not as a translation key, or null when done. */
    public static @Nullable String link(EntityPlayerMP player, TunnelEnd end, GlobalPos other) {
        WorldServer here = (WorldServer) end.getWorld();
        MinecraftServer server = here.getMinecraftServer();
        Networks n = Networks.of(server);
        n.attach(end);
        Networks.Entry far = null;
        for (Networks.Entry e : n.entries()) if (e.pos().equals(other) && e.kind().equals((end.receiver() ? Wholes.BROADCASTER : Wholes.RECEIVER).get().getTranslationKey())) far = e;
        WorldServer there = Servers.getLevel(server, other.dimension());
        if (far == null || there == null) return "siliconics.tunnel.gone";
        GlobalPos at = GlobalPos.of(Levels.dimension(here), end.getPos());
        // Nothing leaves a stored world by itself, so an end in there would lead nowhere.
        if (at.dimension().equals(Pockets.LEVEL) || other.dimension().equals(Pockets.LEVEL)) return "siliconics.tunnel.in_world";
        String reach = Links.outOfReach(at, other);
        if (reach != null) return reach;
        if (!Players.mayInteract(player, here, at.pos()) || !Players.mayInteract(player, there, other.pos())) return "siliconics.link.protected";
        if (!n.allows(player, end.device().id(), Right.REWIRE) || !n.allows(player, far.id(), Right.REWIRE)) return "siliconics.refused.rewire";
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
            WorldServer level = e == null || n.device(id) != null ? null : Servers.getLevel(n.server(), e.pos().dimension());
            if (level != null) loadAround(level, e.pos().pos(), false);
        }
    }
    private static void loadAround(WorldServer level, BlockPos pos, boolean on) { dev.siliconics.block.MachineEntity.loadAround(level, pos, on); }
    private static void changed(Networks n, long id) { if (n.device(id) != null && n.device(id).host instanceof TunnelEnd e) e.waysChanged(); }
}

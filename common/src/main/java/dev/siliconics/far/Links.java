package dev.siliconics.far;

import dev.siliconics.Siliconics;
import dev.siliconics.comms.CommsData;
import dev.siliconics.comms.CommsMap;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TagKey;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.sound.Sounds;
import dev.siliconics.world.Milestones;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * What entangled links are bound to. A link stands in for a block, or two links bound to each other join their networks.
 * Nothing here loads a chunk: a far end that is not loaded just waits.
 */
public final class Links {
    private static final TagKey<Block> BANNED = TagKey.create(Registries.BLOCK, Siliconics.id("not_linkable"));

    /** What {@link #bind} says when the owner of the other link has to agree first. */
    static final String REQUESTED = "siliconics.comms.ask.sent";

    private Links() {}

    /** The block at a place as the link tool remembers it. */
    public static LinkTool.Target targetOf(WorldServer level, BlockPos pos) {
        return new LinkTool.Target(GlobalPos.of(Levels.dimension(level), pos), BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()));
    }

    /** What the link at this place is bound to, or null. */
    public static LinkTool.@Nullable Target bound(MinecraftServer server, GlobalPos link) {
        return FarData.of(server).bound(link);
    }

    /** Binds a loaded link. Returns why not as a translation key, or null when done. */
    public static @Nullable String bind(EntityPlayerMP player, LinkEntity link, LinkTool.Target target) {
        WorldServer here = (WorldServer) link.getWorld();
        MinecraftServer server = here.getMinecraftServer();
        Networks n = Networks.of(server);
        GlobalPos at = link.at(), to = target.pos();
        n.attach(link);
        if (!Players.mayInteract(player, here, at.pos())) return "siliconics.link.protected";
        if (!n.allows(player, link.device().id(), Right.REWIRE)) return "siliconics.refused.rewire";
        if (to.equals(at)) return "siliconics.link.self";
        WorldServer there = Servers.getLevel(server, to.dimension());
        if (there == null) return "siliconics.link.gone";
        String far = outOfReach(at, to);
        if (far != null) return far;
        boolean needsConsent = false;
        for (Networks.Entry e : List.copyOf(n.entries())) {
            if (!e.pos().equals(to) || n.allows(player, e.id(), Right.REWIRE)) continue;
            // Nothing changes at the other link until its owner agrees, so it may also stand on claimed land.
            if (!FarData.isLink(target.block())) return "siliconics.refused.rewire";
            needsConsent = true;
        }
        if (!needsConsent && !Players.mayInteract(player, there, to.pos())) return "siliconics.link.protected";
        // An unloaded target is trusted to be what the tool saw, and is looked at again once it loads.
        if (there.isBlockLoaded(to.pos()) && !holds(there, to.pos(), target.block())) return "siliconics.link.changed";
        if (needsConsent) {
            String refused = MessageLinks.ask(player, link, to);
            return refused == null ? REQUESTED : refused;
        }
        if (banned(target.block())) return "siliconics.link.banned";
        FarData data = FarData.of(server);
        if (FarData.isLink(target.block())) {
            FarData.Bound other = data.links.get(to);
            if (other != null && !other.target().pos().equals(at)) return "siliconics.link.chain";
            for (Networks.Entry e : List.copyOf(n.entries())) if (e.pos().equals(at) || e.pos().equals(to)) MessageLinks.end(server, e.id());
            unbind(server, at);
            unbind(server, to);
            int bridge = n.newRunId();
            long partner = there.isBlockLoaded(to.pos()) && there.getTileEntity(to.pos()) instanceof LinkEntity e ? e.device().id() : 0;
            data.links.put(at, new FarData.Bound(target, bridge, link.device().id()));
            data.links.put(to, new FarData.Bound(new LinkTool.Target(at, target.block()), bridge, partner));
        } else {
            // A cable plugged into the link itself would lead nowhere once it stands in for a block.
            if (!n.graph().runsOf(link.device().id()).isEmpty()) return "siliconics.link.cabled";
            MessageLinks.end(server, link.device().id());
            unbind(server, at);
            data.links.put(at, new FarData.Bound(target, 0, link.device().id()));
        }
        data.setDirty();
        changed(server, at);
        changed(server, to);
        Relays.tick(server);
        Milestones.reached(player, Milestones.ENTANGLED_LINK);
        return null;
    }

    /** A link has joined. If another mod carried it here, what it is bound to comes along. */
    static void arrived(LinkEntity link) {
        MinecraftServer server = ((WorldServer) link.getWorld()).getMinecraftServer();
        FarData data = FarData.of(server);
        long id = link.device().id();
        GlobalPos at = link.at();
        FarData.Bound here = data.links.get(at);
        if (here != null) {
            // Links bound before ids were kept, or while this one was unloaded.
            if (here.device() == 0) {
                data.links.put(at, new FarData.Bound(here.target(), here.bridge(), id));
                data.setDirty();
            }
            return;
        }
        GlobalPos was = data.links.entrySet().stream().filter(e -> e.getValue().device() == id).map(java.util.Map.Entry::getKey).findFirst().orElse(null);
        if (was == null) return;
        FarData.Bound b = data.links.remove(was);
        data.links.put(at, b);
        GlobalPos to = b.target().pos();
        FarData.Bound other = data.links.get(to);
        if (FarData.isLink(b.target().block()) && other != null && other.target().pos().equals(was)) {
            data.links.put(to, new FarData.Bound(new LinkTool.Target(at, other.target().block()), other.bridge(), other.device()));
        }
        data.setDirty();
        changed(server, at);
    }

    /** Whether the link that was here is on its way with another mod, such as on a ship. Broken links are freed at once. */
    private static boolean carried(Networks n, GlobalPos at, FarData.Bound b) {
        Networks.Entry e = b.device() == 0 ? null : n.entry(b.device());
        return e != null && e.pos().equals(at) && n.device(b.device()) == null;
    }

    /** Frees a link, and the link bound to it. */
    static void unbind(MinecraftServer server, GlobalPos at) {
        FarData data = FarData.of(server);
        FarData.Bound b = data.links.remove(at);
        if (b == null) return;
        data.setDirty();
        GlobalPos to = b.target().pos();
        if (FarData.isLink(b.target().block())) {
            FarData.Bound other = data.links.get(to);
            if (other != null && other.target().pos().equals(at)) data.links.remove(to);
            Bridges.cut(Networks.of(server), b.bridge());
            changed(server, to);
        }
        changed(server, at);
    }

    /** The block a link stands in for, if it can be used now. */
    static Faces.@Nullable Target reach(MinecraftServer server, GlobalPos at, @Nullable EnumFacing side) {
        FarData.Bound b = FarData.of(server).links.get(at);
        if (b == null || FarData.isLink(b.target().block())) return null;
        GlobalPos to = b.target().pos();
        if (outOfReach(at, to) != null || banned(b.target().block())) return null;
        WorldServer there = Servers.openLevel(server, to.dimension());
        if (there == null || !there.isBlockLoaded(to.pos()) || !holds(there, to.pos(), b.target().block())) return null;
        // Another stand-in there could lead back here.
        if (there.getTileEntity(to.pos()) instanceof Faces.Proxy) return null;
        return new Faces.Target(there, to.pos(), side);
    }

    static void tick(Networks n) {
        MinecraftServer server = n.server();
        FarData data = FarData.of(server);
        for (CommsData.MessageLink l : CommsData.of(server).links()) {
            if (l.radio()) continue;
            for (long id : new long[] {l.a(), l.b()}) {
                NetDevice d = n.device(id);
                if (d == null) continue;
                if (d.network() != null) CommsMap.qubits(n, id, d.network().qubits() > 0);
                look(server, n.entry(id).pos());
            }
        }
        for (GlobalPos at : List.copyOf(data.links.keySet())) {
            FarData.Bound b = data.links.get(at);
            if (b == null) continue;
            WorldServer here = Servers.openLevel(server, at.dimension());
            if (here != null && here.isBlockLoaded(at.pos()) && !(here.getTileEntity(at.pos()) instanceof LinkEntity)) {
                if (!carried(n, at, b)) unbind(server, at);
                else if (FarData.isLink(b.target().block())) Bridges.cut(n, b.bridge());
                continue;
            }
            GlobalPos to = b.target().pos();
            if (FarData.isLink(b.target().block())) {
                pair(n, at, to, b.bridge());
                seen(n, device(n, at), device(n, to));
            } else {
                WorldServer there = Servers.openLevel(server, to.dimension());
                if (there != null && there.isBlockLoaded(to.pos()) && !holds(there, to.pos(), b.target().block())) { unbind(server, at); continue; }
            }
            look(server, at);
        }
    }

    /** Joins the networks of two links while both are loaded and there are qubits to carry the traffic. */
    private static void pair(Networks n, GlobalPos at, GlobalPos to, int bridge) {
        NetDevice a = device(n, at), b = device(n, to);
        if (a == null || b == null || outOfReach(at, to) != null) { Bridges.cut(n, bridge); return; }
        Network one = a.network(), two = b.network();
        if (one == null || two == null) return;
        int qubits = one.qubits() + (two == one ? 0 : two.qubits());
        if (qubits > 0) Bridges.join(n, bridge, a, b, qubits * Far.GB_PER_QUBIT.get());
        else Bridges.cut(n, bridge);
    }

    /** Notes for messages whether this link's own side has qubits. */
    private static void seen(Networks n, @Nullable NetDevice link, @Nullable NetDevice other) {
        if (link == null || link.network() == null) return;
        boolean has = link.network().qubits() > 0;
        // While the two sides are one network, the qubits may be those of the other, which is known to have them from before.
        if (!has || other == null || other.network() != link.network() || !CommsData.of(n.server()).lit(other.id())) CommsMap.qubits(n, link.id(), has);
    }

    private static @Nullable NetDevice device(Networks n, GlobalPos at) {
        WorldServer level = Servers.openLevel(n.server(), at.dimension());
        if (level == null || !level.isBlockLoaded(at.pos()) || !(level.getTileEntity(at.pos()) instanceof LinkEntity e)) return null;
        return n.device(e.device().id()) == e.device() ? e.device() : null;
    }

    private static boolean holds(WorldServer level, BlockPos pos, ResourceLocation block) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).equals(block);
    }

    private static boolean banned(ResourceLocation block) {
        return BuiltInRegistries.BLOCK.getOptional(block).map(x -> States.is(x.getDefaultState(), BANNED)).orElse(true);
    }

    /** Why one place may not lead to the other as a translation key, or null if it may. */
    public static @Nullable String outOfReach(GlobalPos from, GlobalPos to) {
        if (!from.dimension().equals(to.dimension())) return Far.OTHER_DIMENSIONS.get() ? null : "siliconics.link.dimension";
        int max = Far.MAX_DISTANCE.get();
        return max > 0 && from.pos().distanceSq(to.pos()) > (double) max * max ? "siliconics.link.too_far" : null;
    }

    /** The lamp of a loaded link. Blocks that use the link look again when it changes. */
    private static void look(MinecraftServer server, GlobalPos at) {
        WorldServer level = Servers.openLevel(server, at.dimension());
        if (level == null || !level.isBlockLoaded(at.pos())) return;
        if (!(level.getTileEntity(at.pos()) instanceof LinkEntity link)) return;
        IBlockState s = link.getBlockState();
        FarData.Bound b = FarData.of(server).links.get(at);
        LinkBlock.State now = b == null ? messages(server, level, at)
                : FarData.isLink(b.target().block()) ? Bridges.open(Networks.of(server), b.bridge()) ? LinkBlock.State.JOINED : LinkBlock.State.JOIN_WAITING
                : reach(server, at, null) != null ? LinkBlock.State.STANDING : LinkBlock.State.STAND_WAITING;
        if (s.getValue(LinkBlock.STATE) == now) return;
        link.become(s.withProperty(LinkBlock.STATE, now), 3);
        if (now == LinkBlock.State.JOINED || now == LinkBlock.State.STANDING) Sounds.play(level, at.pos(), Sounds.QUANTUM_LINK);
        Platform.GET.facesChanged(level, at.pos());
    }

    /** The lamp of a link that is bound to nothing itself, but may have a partner for messages. */
    private static LinkBlock.State messages(MinecraftServer server, WorldServer level, GlobalPos at) {
        if (!(level.getTileEntity(at.pos()) instanceof LinkEntity e)) return LinkBlock.State.IDLE;
        long id = e.device().id(), partner = MessageLinks.partner(server, id);
        return partner == 0 ? LinkBlock.State.IDLE : CommsMap.joined(Networks.of(server), id, partner) ? LinkBlock.State.JOINED : LinkBlock.State.JOIN_WAITING;
    }

    /** After binding or unbinding, when what the link offers may differ although its lamp does not. */
    private static void changed(MinecraftServer server, GlobalPos at) {
        look(server, at);
        WorldServer level = Servers.openLevel(server, at.dimension());
        if (level != null && level.isBlockLoaded(at.pos())) Platform.GET.facesChanged(level, at.pos());
    }
}

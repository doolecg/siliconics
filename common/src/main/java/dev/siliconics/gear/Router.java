package dev.siliconics.gear;

import com.mojang.serialization.Codec;
import dev.siliconics.core.net.Role;
import dev.siliconics.network.Firewall;
import dev.siliconics.network.NetDevice;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A switch that also passes traffic between VLANs and holds firewall modules. */
public class Router extends Switch implements Firewall {
    public static final int MODULES = 4;
    private static final Codec<List<Integer>> JOINS = Codec.intRange(1, 16).listOf();

    /** Opens the rights screen of a network. Set by the package that has one, and the tab stays hidden until then. */
    public static @Nullable BiConsumer<ServerPlayer, NetDevice> ACCESS;

    public Router(BlockEntity host, int slot, Runnable look) { super(host, slot, Model.ROUTER, look); }

    @Override public Role role() { return Role.ROUTER; }

    /** The VLANs this router passes traffic between. Empty means all of them. */
    public Set<Integer> joins() { return networks().graph().routerJoins(id()); }
    /** Adds a VLAN from 1 to 16 to those joined, or takes it out. */
    public void join(int vlan) {
        Set<Integer> next = new TreeSet<>(joins());
        if (!next.remove(vlan)) next.add(vlan);
        networks().setRouterJoins(this, next);
    }

    @Override public void pack(ValueOutput out) {
        super.pack(out);
        if (!joins().isEmpty()) out.store("joins", JOINS, List.copyOf(joins()));
    }
    @Override public void unpack(ValueInput in) {
        super.unpack(in);
        in.read("joins", JOINS).ifPresent(vlans -> networks().setRouterJoins(this, new TreeSet<>(vlans)));
    }

    /** The first container slot that holds a firewall module. */
    public int moduleSlot() { return model().fibre; }

    @Override public int firewallTier() {
        int tier = 0;
        for (int i = moduleSlot(); i < getContainerSize(); i++) if (!getItem(i).isEmpty()) tier++;
        return tier;
    }

    /** The address the network map and router screen show for a device. It only depends on the id. */
    public static String address(long device) { return "10." + (device >> 16 & 255) + "." + (device >> 8 & 255) + "." + (device & 255); }
}

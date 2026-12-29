package dev.siliconics.gear;

import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Strand;
import dev.siliconics.core.net.Hop;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.net.NetMap;
import dev.siliconics.core.net.Path;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Reads the cable pointed at. While sneaking it opens the network map instead. */
public final class CableTester extends HandTool {
    /**
     * @param gb      speed of the cable in Gb, after the limits of its ports
     * @param load    share of it in use, 0 to 1
     * @param slowest the slowest hop on the way from the nearest computer, or null if nothing can use the cable now
     */
    public record Reading(double gb, double load, @Nullable Hop slowest) {}

    public CableTester(ItemProperties properties) { super(properties); }

    /** What the tester shows for one run, or empty if it carries no data. */
    public static Optional<Reading> read(Networks networks, int run) {
        NetGraph graph = networks.graph();
        Run r = graph.run(run);
        if (r == null || !r.type().carriesData()) return Optional.empty();
        // From the nearest computer to the far end of the cable, so that the way there includes it.
        Path way = null;
        for (long id : graph.networkOf(r.a().device())) {
            NetDevice d = networks.device(id);
            if (d == null || d.compute().operations() <= 0) continue;
            Path far = null;
            for (long end : new long[] {r.a().device(), r.b().device()}) {
                Path p = graph.path(id, end).orElse(null);
                if (p != null && (far == null || p.hops().size() > far.hops().size())) far = p;
            }
            if (far != null && !far.hops().isEmpty() && (way == null || far.hops().size() < way.hops().size())) way = far;
        }
        if (way == null) way = graph.path(r.a().device(), r.b().device()).orElse(new Path(List.of(), 0));
        NetMap.CableReading reading = NetMap.testCable(graph, networks.meter(), run, way, networks.now()).orElseThrow();
        return Optional.of(new Reading(reading.link().gb(), reading.link().load(), reading.slowestHop().orElse(null)));
    }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        EntityPlayer player = context.getPlayer();
        if (player == null) return EnumActionResult.PASS;
        var be = context.getLevel().getTileEntity(context.getClickedPos());
        boolean map = player.isSneaking();
        if (!(be instanceof CableEntity) && !(map && be instanceof DeviceHost)) return EnumActionResult.PASS;
        if (!(context.getLevel() instanceof WorldServer level) || !(player instanceof EntityPlayerMP p)) return EnumActionResult.SUCCESS;
        Networks networks = Networks.of(level.getMinecraftServer());
        if (be instanceof CableEntity c) {
            CableEntity.Target target = c.target(player);
            Strand strand = target != null && target.strand() != null ? target.strand()
                    : c.strands().stream().filter(s -> s.type().carriesData()).findFirst().orElse(c.strands().isEmpty() ? null : c.strands().getFirst());
            if (!map) report(p, networks, strand);
            else {
                RunInfo info = strand == null ? null : networks.run(strand.run());
                NetDevice d = target != null && target.part() != null ? target.part().device()
                        : info == null ? null : info.plugs().stream().map(plug -> networks.device(plug.device())).filter(Objects::nonNull).findFirst().orElse(null);
                if (d != null) MapMenu.open(p, d);
            }
        } else {
            NetDevice d = ((DeviceHost) be).deviceAt(context.getClickedFace(), context.getClickLocation().y - context.getClickedPos().getY());
            if (d != null) MapMenu.open(p, d);
        }
        return EnumActionResult.SUCCESS;
    }

    private static void report(EntityPlayerMP player, Networks networks, @Nullable Strand strand) {
        RunInfo info = strand == null ? null : networks.run(strand.run());
        if (info == null) { Players.displayClientMessage(player, Text.of("tester.empty"), true); return; }
        if (!networks.allows(player, info.plugs().getFirst().device(), Right.VIEW)) {
            Players.displayClientMessage(player, Component.translatable("siliconics.refused.view"), true);
            return;
        }
        Reading reading = read(networks, info.id()).orElse(null);
        if (reading == null) Players.displayClientMessage(player, Text.of("tester.power"), true);
        else if (reading.slowest() == null) Players.displayClientMessage(player, Text.of("tester.idle", Text.number(reading.gb())), true);
        else Players.displayClientMessage(player, Text.of("tester.reading", Text.number(reading.gb()), Text.percent(reading.load()),
                name(networks, reading.slowest().from()), name(networks, reading.slowest().to()), Text.number(reading.slowest().gb())), true);
    }

    private static Component name(Networks networks, long device) {
        Networks.Entry e = networks.entry(device);
        return e == null ? Text.of("map.unknown") : Gear.name(e.name(), e.kind());
    }
}

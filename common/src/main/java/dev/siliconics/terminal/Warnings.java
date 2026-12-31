package dev.siliconics.terminal;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.net.NetMap;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Warning;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import org.jspecify.annotations.Nullable;

/** Everything wrong on a network: what its devices report, and what only shows in the network as a whole. */
public final class Warnings {
    /**
     * @param where the device it is about, or the network
     * @param at    where that device stands, or null for the network
     */
    public record Row(boolean bad, Component text, Component where, @Nullable BlockPos at) {}

    private static final int MOST = 100;
    /** A link is busy from the load that the network map shows as 100%, in its steps of five. */
    private static final double NEARLY_FULL = 0.9, BUSY = 0.975;

    private Warnings() {}

    /** Faults first, then warnings. */
    static List<Row> of(Network n, NetDevice self) {
        List<Row> out = new ArrayList<>();
        Component net = Text.of("warning.network");
        if (!n.hasComputer()) out.add(new Row(true, Text.of("terminal.down.no_computer"), net, null));
        else if (n.ramShare() < 1) out.add(new Row(false, Text.of("jobs.state.slow_ram"), net, null));
        else if (n.cpuShare() < 1) out.add(new Row(false, Text.of("jobs.state.slow_cpu"), net, null));

        if (n.jobsStopped()) out.add(new Row(true, Text.of("warning.jobs_stopped"), net, null));

        TerminalStatus s = TerminalStatus.of(n);
        if (s.capacityKb() == 0) out.add(new Row(false, Text.of("warning.no_drives"), net, null));
        else if (s.usedKb() >= s.capacityKb() * NEARLY_FULL) out.add(new Row(s.usedKb() >= s.capacityKb() * 0.99, Text.of("warning.full", Text.percent((double) s.usedKb() / s.capacityKb())), net, null));

        Keys keys = Keys.in(self.level().registryAccess());
        for (Jobs.Row job : Jobs.rows(n)) {
            if (job.reason() != Job.Reason.STORAGE_FULL && job.reason() != Job.Reason.NO_FABRICATOR && job.reason() != Job.Reason.WAITING_FOR_MACHINE) continue;
            Component why = Text.of("jobs.state." + job.reason().name().toLowerCase(Locale.ROOT), job.machine(), "");
            out.add(new Row(job.reason() != Job.Reason.WAITING_FOR_MACHINE, Text.of("warning.job", keys.name(job.key()), why), net, null));
        }

        for (long id : n.members()) {
            NetDevice d = n.networks.device(id);
            if (d == null || d == self) continue;
            List<Warning> own = d.warnings();
            // Shown whatever the device lists itself, as a device may keep its own list of faults.
            if (d.crashed() != null) {
                Component crash = Component.translatable(d.crashed());
                if (own.stream().noneMatch(w -> w.text().equals(crash))) out.add(new Row(true, crash, PortPlate.nameOf(d), d.pos()));
            }
            if (n.shut(d)) out.add(new Row(false, Text.of("warning.shut"), PortPlate.nameOf(d), d.pos()));
            for (Warning w : own) out.add(new Row(w.bad(), w.text(), PortPlate.nameOf(d), d.pos()));
        }
        links(n, self, out);
        out.sort(Comparator.comparing(Row::bad).reversed());
        return out.size() > MOST ? List.copyOf(out.subList(0, MOST)) : List.copyOf(out);
    }

    private static void links(Network n, NetDevice self, List<Row> out) {
        for (NetMap.Link l : NetMap.busy(n.networks.graph(), n.networks.meter(), self.id(), n.networks.now(), BUSY)) {
            busy(n, l.a(), l.b(), out);
            for (long tap : l.taps()) busy(n, l.a(), tap, out);
        }
    }
    private static void busy(Network n, long a, long b, List<Row> out) {
        NetDevice from = n.networks.device(a), to = n.networks.device(b);
        if (from != null && to != null) out.add(new Row(false, Text.of("warning.busy", PortPlate.nameOf(to)), PortPlate.nameOf(from), from.pos()));
    }

    static void write(RegistryFriendlyByteBuf buf, List<Row> rows) {
        buf.writeVarInt(rows.size());
        for (Row r : rows) {
            buf.writeBoolean(r.bad());
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, r.text());
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, r.where());
            buf.writeBoolean(r.at() != null);
            if (r.at() != null) buf.writeBlockPos(r.at());
        }
    }
    static List<Row> read(RegistryFriendlyByteBuf buf) {
        List<Row> out = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) {
            out.add(new Row(buf.readBoolean(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf),
                    buf.readBoolean() ? buf.readBlockPos() : null));
        }
        return out;
    }
}

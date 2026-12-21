package dev.siliconics.terminal;

import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.sim.Advice;
import dev.siliconics.core.sim.Capacity;
import dev.siliconics.core.sim.Demand;
import dev.siliconics.core.sim.Diagnose;
import dev.siliconics.core.sim.Part;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.jspecify.annotations.Nullable;

/** The craft jobs of a network as players see them. */
public final class Jobs {
    /**
     * @param progress 0 to 1
     * @param machine  the machine group waited for, or empty
     * @param part     translation key naming the part that slows the job, or empty
     */
    public record Row(int id, ResKey key, long amount, double ramMb, double progress, Job.Reason reason, String machine, String part) {}

    private static final int MOST = 50;
    private static final Map<Job, Integer> IDS = new WeakHashMap<>();
    private static int next = 1;

    private Jobs() {}

    private static int id(Job job) { return IDS.computeIfAbsent(job, j -> next++); }

    static List<Row> rows(@Nullable Network n) {
        List<Row> out = new ArrayList<>();
        if (n == null) return out;
        Job.Shortage shortage = n.cpuShare() < 1 && n.cpuShare() <= n.ramShare() ? Job.Shortage.CPU : n.ramShare() < 1 ? Job.Shortage.RAM : Job.Shortage.NONE;
        String hardware = hardware(n);
        for (Job job : n.jobs().jobs()) {
            if (out.size() == MOST) break;
            Job.Status status = job.status(shortage);
            String part = switch (status.reason()) {
                case SLOW_CPU -> key(Part.CPU);
                case SLOW_RAM -> key(Part.RAM);
                default -> hardware;
            };
            out.add(new Row(id(job), job.want().key(), job.want().amount(), job.ramMb(n.networks.sim()), job.progress(), status.reason(), status.machine(), part));
        }
        return out;
    }

    /** What {@link #hardware} found in the tick it was asked, so that several screens share it. It goes when the network is built again. */
    private static final class Judged {
        long at = Long.MIN_VALUE;
        String part = "";
    }

    private static String hardware(Network n) {
        Judged judged = n.memo(Judged.class, x -> new Judged());
        if (n.now() != judged.at) {
            judged.at = n.now();
            judged.part = judge(n);
        }
        return judged.part;
    }

    /** Power and cooling are judged by each computer, not by the network as a whole. */
    private static String judge(Network n) {
        for (Computer c : n.all(Computer.class)) {
            Advice a = c.advice();
            if (a != null && (a.part() == Part.POWER || a.part() == Part.COOLING)) return key(a.part());
        }
        Demand need = n.demand();
        return Diagnose.worst(new Capacity(n.operations(), n.ramMb(), 0), new Demand(need.operations(), need.ramMb(), 0), 0, n.networks.sim())
                .filter(a -> n.hasComputer()).map(a -> key(a.part())).orElse("");
    }

    private static String key(Part part) { return "siliconics.problem.short_" + part.name().toLowerCase(Locale.ROOT); }

    static void cancel(Network n, int id) {
        for (Job job : List.copyOf(n.jobs().jobs())) if (id(job) == id) n.networks.craft().cancel(n, job);
    }

    static void write(RegistryFriendlyByteBuf buf, List<Row> rows) {
        buf.writeVarInt(rows.size());
        for (Row r : rows) {
            buf.writeVarInt(r.id());
            TerminalWire.writeKey(buf, r.key());
            buf.writeVarLong(r.amount());
            buf.writeDouble(Math.round(r.ramMb()));
            buf.writeFloat((float) (Math.floor(r.progress() * 100) / 100));
            buf.writeEnum(r.reason());
            buf.writeUtf(r.machine());
            buf.writeUtf(r.part());
        }
    }

    static List<Row> read(RegistryFriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new Row(buf.readVarInt(), TerminalWire.readKey(buf), buf.readVarLong(), buf.readDouble(), buf.readFloat(),
                    buf.readEnum(Job.Reason.class), buf.readUtf(), buf.readUtf()));
        }
        return out;
    }
}

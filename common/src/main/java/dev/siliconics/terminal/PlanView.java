package dev.siliconics.terminal;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.craft.Step;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * A craft plan as the plan screen shows it.
 *
 * @param seconds about how long the steps take at the present speed of the computers and fabricators
 */
public record PlanView(ResKey want, long amount, List<Row> rows, double ramMb, double freeRamMb, double operations, int batch,
        double seconds, boolean canStart, boolean gaveUp) {
    public record Row(ResKey key, long available, long toCraft, long missing) {}

    private static final int MOST = 200;

    static PlanView of(Plan plan, Network n) {
        Set<ResKey> keys = new LinkedHashSet<>(plan.missing().keySet());
        keys.addAll(plan.crafted().keySet());
        keys.addAll(plan.used().keySet());
        List<Row> rows = new ArrayList<>();
        for (ResKey key : keys) {
            if (rows.size() == MOST) break;
            rows.add(new Row(key, plan.used().getOrDefault(key, 0L), plan.crafted().getOrDefault(key, 0L), plan.missing().getOrDefault(key, 0L)));
        }
        double perTick = n.networks.operationsPerJob() * n.speed();
        double batches = Math.ceil((double) plan.stepCount() / n.batch());
        long crafts = plan.steps().stream().filter(s -> s.recipe().fabricated()).mapToLong(Step::times).sum();
        double seconds = perTick <= 0 ? 0 : Math.max(batches / perTick, Math.ceil((double) crafts / n.batch()) / perSecond(n));
        return new PlanView(plan.want().key(), plan.want().amount(), rows, plan.ramMb(), Math.max(0, Math.floor(n.ramMb() - n.demand().ramMb())),
                Math.floor(n.operations()), n.batch(), Math.ceil(seconds), plan.canStart(), plan.gaveUp());
    }

    /** Batches that all fabricators finish in a second. Without one, or if one crafts at once, only the computer counts. */
    private static double perSecond(Network n) {
        double out = 0;
        for (CraftRunner.Bench b : n.all(CraftRunner.Bench.class)) out += b.ticks() <= 0 ? Double.POSITIVE_INFINITY : 20.0 / b.ticks();
        return out == 0 ? Double.POSITIVE_INFINITY : out;
    }

    void write(RegistryFriendlyByteBuf buf) {
        TerminalWire.writeKey(buf, want);
        buf.writeVarLong(amount);
        buf.writeVarInt(rows.size());
        for (Row r : rows) {
            TerminalWire.writeKey(buf, r.key());
            buf.writeVarLong(r.available());
            buf.writeVarLong(r.toCraft());
            buf.writeVarLong(r.missing());
        }
        buf.writeDouble(ramMb);
        buf.writeDouble(freeRamMb);
        buf.writeDouble(operations);
        buf.writeVarInt(batch);
        buf.writeDouble(seconds);
        buf.writeBoolean(canStart);
        buf.writeBoolean(gaveUp);
    }

    static PlanView read(RegistryFriendlyByteBuf buf) {
        ResKey want = TerminalWire.readKey(buf);
        long amount = buf.readVarLong();
        int n = buf.readVarInt();
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < n; i++) rows.add(new Row(TerminalWire.readKey(buf), buf.readVarLong(), buf.readVarLong(), buf.readVarLong()));
        return new PlanView(want, amount, rows, buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readDouble(),
                buf.readBoolean(), buf.readBoolean());
    }
}

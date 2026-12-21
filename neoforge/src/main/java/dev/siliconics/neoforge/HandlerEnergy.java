package dev.siliconics.neoforge;

import dev.siliconics.platform.EnergyPort;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Another block's energy, seen as an {@link EnergyPort}. */
record HandlerEnergy(EnergyHandler handler) implements EnergyPort {
    private static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }

    @Override public long stored() { return handler.getAmountAsLong(); }
    @Override public long capacity() { return handler.getCapacityAsLong(); }

    @Override public long insert(long amount, boolean commit) {
        try (Transaction tx = Transaction.openRoot()) {
            int n = handler.insert(clamp(amount), tx);
            if (commit) tx.commit();
            return n;
        }
    }

    @Override public long extract(long amount, boolean commit) {
        try (Transaction tx = Transaction.openRoot()) {
            int n = handler.extract(clamp(amount), tx);
            if (commit) tx.commit();
            return n;
        }
    }
}

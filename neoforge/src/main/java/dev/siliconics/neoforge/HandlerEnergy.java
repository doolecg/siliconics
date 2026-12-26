package dev.siliconics.neoforge;

import dev.siliconics.platform.EnergyPort;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Another block's energy, seen as an {@link EnergyPort}. Answers are kept within what was asked, whatever the block says. */
record HandlerEnergy(IEnergyStorage handler) implements EnergyPort {
    private static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }

    @Override public long stored() { return Math.max(0, handler.getEnergyStored()); }
    @Override public long capacity() { return Math.max(0, handler.getMaxEnergyStored()); }

    @Override public long insert(long amount, boolean commit) {
        int asked = clamp(amount);
        return asked <= 0 || !handler.canReceive() ? 0 : Math.clamp(handler.receiveEnergy(asked, !commit), 0, asked);
    }

    @Override public long extract(long amount, boolean commit) {
        int asked = clamp(amount);
        return asked <= 0 || !handler.canExtract() ? 0 : Math.clamp(handler.extractEnergy(asked, !commit), 0, asked);
    }
}

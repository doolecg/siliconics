package dev.siliconics.neoforge;

import dev.siliconics.Reg;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.wifi.Wifi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.ItemAccessEnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/** Offers what this mod's blocks hold to every other mod. */
final class NeoForgeFaces {
    private NeoForgeFaces() {}

    static void register(RegisterCapabilitiesEvent e) {
        // Chargers of other mods fill the portable terminal. Nothing draws from it.
        e.registerItem(Capabilities.Energy.ITEM, (stack, access) -> new ItemAccessEnergyHandler(access, Wifi.ENERGY.get(), Wifi.capacity(), Wifi.capacity(), 0),
                Wifi.PORTABLE.get());
        for (var type : Reg.entities()) {
            e.registerBlockEntity(Capabilities.Item.BLOCK, type.get(), NeoForgeFaces::items);
            e.registerBlockEntity(Capabilities.Energy.BLOCK, type.get(), NeoForgeFaces::energy);
            e.registerBlockEntity(Capabilities.Fluid.BLOCK, type.get(), (be, side) -> {
                if (be instanceof Faces.Proxy p) return StandIn.fluids(Capabilities.Fluid.BLOCK, p, side);
                if (be instanceof Faces.Tank tank && be.getLevel() != null && !be.getLevel().isClientSide()) return new TankHandler(tank, be.getLevel().registryAccess());
                Faces.Intake in = intake(be, side);
                if (in != null) return IntakeHandler.fluids(in, be.getLevel().registryAccess());
                Faces.Access access = access(be, side, true);
                return access == null ? null : AccessHandler.fluids(fed(be, side) ? access.whole() : access, be.getLevel().registryAccess());
            });
        }
    }

    private static @Nullable ResourceHandler<ItemResource> items(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return StandIn.items(Capabilities.Item.BLOCK, p, side);
        Faces.Intake in = intake(be, side);
        if (in != null) return IntakeHandler.items(in, be.getLevel().registryAccess());
        Faces.Access access = access(be, side, false);
        if (access != null) return AccessHandler.items(fed(be, side) ? access.whole() : access, be.getLevel().registryAccess());
        Container c = be instanceof Faces.Items f ? f.itemsAt(side) : null;
        return c == null ? null : c instanceof WorldlyContainer w ? new WorldlyContainerWrapper(w, side) : VanillaContainerWrapper.of(c);
    }

    /** Whether a plate with a machine card looks at this side. It puts in all of a recipe at once or nothing, so a card with a speed would never let a large one through. */
    private static boolean fed(BlockEntity be, @Nullable Direction side) {
        if (side == null) return false;
        BlockPos at = be.getBlockPos().relative(side);
        return be.getLevel().isLoaded(at) && be.getLevel().getBlockEntity(at) instanceof CableEntity c && c.intakeAt(side.getOpposite()) != null;
    }

    private static Faces.@Nullable Intake intake(BlockEntity be, @Nullable Direction side) {
        return be instanceof Faces.Intakes i && be.getLevel() != null && !be.getLevel().isClientSide() ? i.intakeAt(side) : null;
    }

    private static Faces.@Nullable Access access(BlockEntity be, @Nullable Direction side, boolean fluid) {
        return be instanceof Faces.Accesses a && be.getLevel() != null && !be.getLevel().isClientSide() ? a.accessAt(side, fluid) : null;
    }

    private static @Nullable EnergyHandler energy(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return StandIn.energy(Capabilities.Energy.BLOCK, p, side);
        EnergyPort port = be instanceof Faces.Energy f ? f.energyAt(side) : null;
        return port == null ? null : new PortEnergy(port);
    }

    /** Changes to one store that wait until the outermost transaction commits. */
    private static final class Promise extends SnapshotJournal<Long> {
        /** The side that moved last, through which all of it then goes. */
        private EnergyPort port;
        private long pending;

        @Override protected Long createSnapshot() { return pending; }
        @Override protected void revertToSnapshot(Long snapshot) { pending = snapshot; }
        @Override protected void onRootCommit(Long original) {
            long change = pending;
            pending = 0;
            if (change > 0) port.insert(change, true);
            else if (change < 0) port.extract(-change, true);
        }
        void move(EnergyPort through, long change, TransactionContext tx) {
            updateSnapshots(tx);
            port = through;
            pending += change;
        }
    }

    /** Our energy store as a loader handler. */
    private static final class PortEnergy implements EnergyHandler {
        private final EnergyPort port;
        private final Promise own = new Promise();

        PortEnergy(EnergyPort port) { this.port = port; }

        private Promise promise() {
            EnergyPort.Held held = port.held();
            if (held == null) return own;
            if (!(held.journal instanceof Promise)) held.journal = new Promise();
            return (Promise) held.journal;
        }

        @Override public long getAmountAsLong() { return port.stored() + promise().pending; }
        @Override public long getCapacityAsLong() { return port.capacity(); }

        @Override public int insert(int amount, TransactionContext tx) {
            Promise p = promise();
            long n = Math.max(0, port.insert(p.pending + amount, false) - p.pending);
            if (p.pending + amount <= 0) n = amount;
            if (n <= 0) return 0;
            p.move(port, n, tx);
            return (int) n;
        }

        @Override public int extract(int amount, TransactionContext tx) {
            Promise p = promise();
            long n = Math.max(0, port.extract(amount - p.pending, false) + p.pending);
            if (amount <= p.pending) n = amount;
            if (n <= 0) return 0;
            p.move(port, -n, tx);
            return (int) n;
        }
    }
}

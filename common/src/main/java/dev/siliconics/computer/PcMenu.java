package dev.siliconics.computer;

import dev.siliconics.mc.GameCodecs;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sim.Advice;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Network;
import dev.siliconics.network.Remote;
import java.util.UUID;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import org.jspecify.annotations.Nullable;

/** What both windows of a computer share, the inside of its case and its desktop: the switches on the case and how it runs. */
public abstract class PcMenu extends SyncedMenu {
    /** {@link #TURN} goes to the other window. The numbers from {@link #OWN} belong to the window itself. */
    public static final int POWER = 0, RESET = 1, RENAME = 2, PRIORITY = 3, TURN = 4, TAKE = 5, OWN = 6;

    protected final @Nullable Computer computer;

    /** The address is that of the OS drive, or empty without one. */
    public String name = "", problem = "", advice = "", pulled = "", address = "";
    /** The OS drive that is fitted, or null. What is written on one names it, so that an open window cannot change another fitted since. */
    public @Nullable UUID disk;
    public boolean switched, running;
    /** Client side: whether the values have come. Until then there is nothing to show. */
    public boolean ready;
    public int priority, take;
    public double celsius, throttleFrom, watts, wants, supply, cooling, operations, operationsNeeded, ramMb, ramNeeded, usedKb, capacityKb, speed;

    protected PcMenu(MenuType<?> type, int id, Inventory inventory, @Nullable Computer computer) {
        super(type, id, inventory);
        this.computer = computer;
    }

    protected final boolean allows(Right right) { return player instanceof ServerPlayer p && computer.networks().allows(p, computer.id(), right); }
    /** Whether what the client wants to change is on the drive that is fitted now. */
    protected final boolean fitted(UUID id) {
        OsDisk d = computer.os();
        return d != null && d.id().equals(id);
    }

    /** What only this window shows. */
    protected void writeMore(RegistryFriendlyByteBuf buf) {}
    protected void readMore(RegistryFriendlyByteBuf buf) {}
    /** An action of this window. Check rights here. Returns false if it changed nothing. */
    protected boolean own(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) { return false; }

    @Override protected final void write(RegistryFriendlyByteBuf buf) {
        Network n = computer.network();
        Advice worst = computer.advice();
        OsDisk os = computer.os();
        buf.writeUtf(computer.name().getString());
        buf.writeUtf(computer.stats().on() ? "" : computer.stats().problem());
        buf.writeUtf(worst == null ? "" : worst.suggestion());
        buf.writeUtf(computer.pulled());
        buf.writeUtf(computer.address());
        buf.writeNullable(os == null ? null : os.id(), GameCodecs.UUID_STREAM::encode);
        buf.writeBoolean(computer.switched());
        buf.writeBoolean(computer.on());
        buf.writeInt(computer.priority());
        buf.writeInt(computer.take());
        for (double v : new double[] {Math.round(computer.celsius()), computer.networks().sim().throttleFromCelsius(), Math.round(computer.watts()), Math.round(computer.wants()), computer.stats().supplyWatts(),
                computer.coolingWatts(), n == null ? computer.stats().operationsPerTick() : Math.round(n.operations()), n == null ? 0 : Math.round(n.demand().operations()),
                n == null ? computer.stats().ramMb() : n.ramMb(), n == null ? 0 : n.demand().ramMb(), computer.usedKb(), computer.capacityKb(), n == null ? 0 : Math.round(n.speed() * 100) / 100.0}) buf.writeDouble(v);
        writeMore(buf);
    }
    @Override public final void read(RegistryFriendlyByteBuf buf) {
        name = buf.readUtf(); problem = buf.readUtf(); advice = buf.readUtf(); pulled = buf.readUtf(); address = buf.readUtf();
        disk = buf.readNullable(GameCodecs.UUID_STREAM::decode);
        switched = buf.readBoolean(); running = buf.readBoolean(); priority = buf.readInt(); take = buf.readInt();
        celsius = buf.readDouble(); throttleFrom = buf.readDouble(); watts = buf.readDouble(); wants = buf.readDouble(); supply = buf.readDouble(); cooling = buf.readDouble();
        operations = buf.readDouble(); operationsNeeded = buf.readDouble(); ramMb = buf.readDouble(); ramNeeded = buf.readDouble();
        usedKb = buf.readDouble(); capacityKb = buf.readDouble(); speed = buf.readDouble();
        readMore(buf);
        ready = true;
    }

    @Override protected final void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action == TURN) {
            if (allows(Right.VIEW)) Remote.turn(player, () -> computer.turn(player, this instanceof ComputerMenu));
            return;
        }
        if (action >= OWN ? !own(player, action, buf) : !allows(Right.MANAGE)) return;
        switch (action) {
            case POWER -> computer.switched(!computer.switched());
            case RESET -> computer.restart();
            case RENAME -> computer.rename(buf.readUtf(32));
            case PRIORITY -> computer.priority(buf.readInt());
            case TAKE -> computer.take(buf.readInt());
            default -> {}
        }
        syncSoon();
    }
}

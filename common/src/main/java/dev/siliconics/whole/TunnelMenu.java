package dev.siliconics.whole;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Players;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Remote;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Component;
import net.minecraft.util.ResourceLocation;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The screen of one end of a tunnel: its name, how it is, and the ends it leads to. */
public final class TunnelMenu extends SyncedMenu {
    public static final int RENAME = 0, EXIT = 1, PART = 2, NAME_LENGTH = 32;
    /** The most ends sent to the screen. */
    private static final int LISTED = 100;

    /** The other end of a way, as the client shows it. */
    public record Row(long id, String name, ResourceLocation dimension, BlockPos pos, TunnelEnd.Status status) {}

    private final @Nullable TunnelEnd end;
    public String name = "";
    public boolean receiver;
    public TunnelEnd.Status status = TunnelEnd.Status.UNLINKED;
    public int qubits, fe;
    /** The Receiver that players go to. */
    public long exit;
    public List<Row> rows = List.of();

    public TunnelMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (TunnelEnd) null);
        extra.readBlockPos();
    }
    TunnelMenu(int id, InventoryPlayer inventory, @Nullable TunnelEnd end) {
        super(Wholes.TUNNEL_MENU.get(), id, inventory);
        this.end = end;
    }

    @Override public boolean canInteractWith(EntityPlayer player) { return end == null || Remote.stillValid(player, end.device()); }
    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) { return ItemStack.EMPTY; }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Networks n = end.device().networks();
        Tunnels all = Tunnels.of(n.server());
        long id = end.device().id();
        buf.writeUtf(end.device().customName());
        buf.writeBoolean(end.receiver());
        buf.writeEnum(end.status());
        buf.writeVarInt(Wholes.TUNNEL_QUBITS.get());
        buf.writeVarInt(Wholes.TUNNEL_FE.get());
        buf.writeVarLong(end.receiver() ? 0 : end.exit());
        Tunnels.Way own = all.to(id);
        List<Row> now = new ArrayList<>();
        for (Tunnels.Way w : end.receiver() ? own == null ? List.<Tunnels.Way>of() : List.of(own) : all.from(id)) {
            long other = end.receiver() ? w.from() : w.to();
            Networks.Entry e = n.entry(other);
            if (e != null && now.size() < LISTED) now.add(new Row(other, e.name(), e.pos().dimension().location(), e.pos().pos(), end.receiver() ? end.status() : end.status(other)));
        }
        buf.writeVarInt(now.size());
        for (Row r : now) {
            buf.writeVarLong(r.id);
            buf.writeUtf(r.name);
            buf.writeResourceLocation(r.dimension);
            buf.writeBlockPos(r.pos);
            buf.writeEnum(r.status);
        }
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        name = buf.readUtf();
        receiver = buf.readBoolean();
        status = buf.readEnum(TunnelEnd.Status.class);
        qubits = buf.readVarInt();
        fe = buf.readVarInt();
        exit = buf.readVarLong();
        List<Row> now = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) now.add(new Row(buf.readVarLong(), buf.readUtf(), buf.readResourceLocation(), buf.readBlockPos(), buf.readEnum(TunnelEnd.Status.class)));
        rows = now;
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        Networks n = end.device().networks();
        Right needs = action == PART ? Right.REWIRE : Right.MANAGE;
        if (!end.allows(player, needs)) {
            Players.displayClientMessage(player, Component.translatable(action == PART ? "siliconics.refused.rewire" : "siliconics.refused.manage"), true);
            return;
        }
        switch (action) {
            case RENAME -> end.device().rename(buf.readUtf(NAME_LENGTH));
            case EXIT -> end.exit(buf.readVarLong());
            case PART -> {
                long other = buf.readVarLong(), receiver = end.receiver() ? end.device().id() : other;
                Tunnels.Way w = Tunnels.of(n.server()).to(receiver);
                if (w != null && (end.receiver() || w.from() == end.device().id())) Tunnels.part(n.server(), receiver);
            }
            default -> { return; }
        }
        syncSoon();
    }
}

package dev.siliconics.energy;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.menu.SyncedMenu;
import java.util.Locale;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import org.jspecify.annotations.Nullable;

/** A whole power bank, whichever of its blocks was clicked. */
public final class BankMenu extends SyncedMenu {
    public static final int LIMIT_IN = 0, LIMIT_OUT = 1, WHEN_IN = 2, WHEN_OUT = 3;
    private final @Nullable BankEntity bank;

    public long stored, capacity, in, out, limitIn, limitOut, most;
    public int blocks;
    /** The ends of the translation keys for when it takes and when it gives. */
    public String takes = "always", gives = "always";

    public BankMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (BankEntity) null);
        extra.readBlockPos();
    }
    BankMenu(int id, InventoryPlayer inventory, @Nullable BankEntity bank) {
        super(Energy.BANK_MENU.get(), id, inventory);
        this.bank = bank;
    }

    @Override public boolean canInteractWith(EntityPlayer player) { return bank == null || Containers.stillValidBlockEntity(bank, player); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        BankPool pool = bank.pool();
        long[] flow = pool.flow.rates(bank.time());
        for (long n : new long[] {pool.stored(), pool.capacity(), Math.max(0, flow[0]), Math.max(0, flow[1]), pool.limitIn(), pool.limitOut(), pool.most()}) buf.writeVarLong(n);
        buf.writeVarInt(pool.blocks.size());
        buf.writeUtf(key(pool.settings().takes()));
        buf.writeUtf(key(pool.settings().gives()));
    }
    private static String key(BankSettings.When when) { return when.name().toLowerCase(Locale.ROOT); }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        stored = buf.readVarLong(); capacity = buf.readVarLong(); in = buf.readVarLong(); out = buf.readVarLong();
        limitIn = buf.readVarLong(); limitOut = buf.readVarLong(); most = buf.readVarLong();
        blocks = buf.readVarInt();
        takes = buf.readUtf();
        gives = buf.readUtf();
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        if (bank == null || !bank.allows(player, Right.MANAGE)) return;
        BankPool pool = bank.pool();
        BankSettings s = pool.settings();
        switch (action) {
            case LIMIT_IN -> pool.settings(new BankSettings(limit(buf.readVarLong(), pool), s.out(), s.takes(), s.gives()));
            case LIMIT_OUT -> pool.settings(new BankSettings(s.in(), limit(buf.readVarLong(), pool), s.takes(), s.gives()));
            case WHEN_IN -> pool.settings(new BankSettings(s.in(), s.out(), s.takes().next(), s.gives()));
            case WHEN_OUT -> pool.settings(new BankSettings(s.in(), s.out(), s.takes(), s.gives().next()));
            default -> { return; }
        }
        syncSoon();
    }
    /** Whoever asks for all of it wants all of it later too, when the bank has grown. */
    private static long limit(long asked, BankPool pool) { return asked < 0 || asked >= pool.most() ? BankSettings.MOST : asked; }
}

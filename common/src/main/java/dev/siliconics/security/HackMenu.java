package dev.siliconics.security;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Hack;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The screen of one break-in: how far it has got, and what the player does with it. */
public final class HackMenu extends SyncedMenu {
    public static final int GOAL = 0, TAKE = 1, PAGE = 2;
    public static final int PAGE_SIZE = 36;

    /** @param hash sent back with a click, so that a list that has changed meanwhile takes nothing else */
    public record Entry(ItemStack icon, Component name, long amount, int hash) {}

    /** What the screen shows, on the client. */
    public Hack.Phase phase = Hack.Phase.CONNECTING;
    public Hack.Goal goal = Hack.Goal.VIEW;
    /** Seconds left until connected, until the next take and until a slowdown is possible. */
    public long connectSeconds, takeSeconds, slowSeconds;
    public int page, pages = 1;
    public List<Entry> entries = List.of();

    private final @Nullable Object session;

    public HackMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, (Object) null); }
    private HackMenu(int id, InventoryPlayer inventory, @Nullable Object session) {
        super(Security.HACK_MENU.get(), id, inventory);
        this.session = session;
    }

    static void open(EntityPlayerMP player) {
        Object session = Hacks.session(player);
        Platform.GET.openMenu(player, new SimpleMenuProvider((window, inventory, who) -> new HackMenu(window, inventory, session), Text.of("hack.title")), buf -> {});
    }

    @Override public boolean canInteractWith(EntityPlayer who) { return !(who instanceof EntityPlayerMP p) || Hacks.session(p) == session; }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        EntityPlayerMP p = (EntityPlayerMP) player;
        Hack hack = Hacks.state(p);
        // Once the session is gone the screen closes on the next tick.
        boolean there = hack != null;
        buf.writeEnum(there ? hack.phase() : Hack.Phase.ENDED);
        buf.writeEnum(there ? hack.goal() : Hack.Goal.VIEW);
        buf.writeVarLong(there ? seconds(hack.activeAt() - Servers.overworld(p.world.getMinecraftServer()).getTotalWorldTime()) : 0);
        buf.writeVarLong(seconds(Hacks.takeWait(p)));
        buf.writeVarLong(seconds(Hacks.slowWait(p)));
        List<Map.Entry<ResKey, Long>> stored = Hacks.stored(p);
        int count = Math.max(1, (stored.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.min(page, count - 1);
        buf.writeVarInt(page);
        buf.writeVarInt(count);
        List<Map.Entry<ResKey, Long>> shown = stored.subList(Math.min(stored.size(), page * PAGE_SIZE), Math.min(stored.size(), (page + 1) * PAGE_SIZE));
        Keys keys = Keys.in(Entities.registryAccess(p));
        buf.writeVarInt(shown.size());
        for (var e : shown) {
            GameCodecs.STACK_STREAM.encode(buf, keys.stack(e.getKey(), 1));
            ComponentSerialization.STREAM_CODEC.encode(buf, keys.name(e.getKey()));
            buf.writeVarLong(e.getValue());
            buf.writeInt(e.getKey().hashCode());
        }
    }

    private static long seconds(long ticks) { return (Math.max(0, ticks) + 19) / 20; }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        phase = buf.readEnum(Hack.Phase.class);
        goal = buf.readEnum(Hack.Goal.class);
        connectSeconds = buf.readVarLong();
        takeSeconds = buf.readVarLong();
        slowSeconds = buf.readVarLong();
        page = buf.readVarInt();
        pages = buf.readVarInt();
        List<Entry> in = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) in.add(new Entry(GameCodecs.STACK_STREAM.decode(buf), ComponentSerialization.STREAM_CODEC.decode(buf), buf.readVarLong(), buf.readInt()));
        entries = in;
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        if (action == GOAL) {
            int chosen = buf.readByte();
            if (chosen < 0 || chosen >= Hack.Goal.values().length) return;
            Hacks.choose(player, Hack.Goal.values()[chosen]);
        } else if (action == TAKE) {
            int index = buf.readVarInt(), hash = buf.readInt();
            List<Map.Entry<ResKey, Long>> stored = Hacks.stored(player);
            long at = (long) page * PAGE_SIZE + index;
            if (index < 0 || index >= PAGE_SIZE || at >= stored.size()) return;
            ResKey key = stored.get((int) at).getKey();
            if (key.hashCode() == hash) Hacks.take(player, key);
        } else if (action == PAGE) {
            page = Math.max(0, buf.readVarInt());
        } else return;
        syncSoon();
    }
}

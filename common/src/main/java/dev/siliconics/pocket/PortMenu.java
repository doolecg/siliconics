package dev.siliconics.pocket;

import dev.siliconics.Keys;
import dev.siliconics.automation.Automation;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The name of a world port, what it does and with which things, and what it holds now. */
public final class PortMenu extends SyncedMenu {
    public static final int NAME = 0, MODE = 1, SAMPLE = 2, FACE = 3, NAME_LENGTH = 24;
    public static final int CARD_X = 152, CARD_Y = Layout.TOP + 1, MODE_Y = Layout.TOP + Layout.SLOT + Layout.GAP, NOTE_Y = MODE_Y + Layout.BUTTON + Layout.GAP, SIDE_Y = NOTE_Y + Layout.note(2) + Layout.GAP,
            SAMPLE_Y = SIDE_Y + Layout.BUTTON + Layout.SPLIT, HELD_Y = SAMPLE_Y + Layout.SLOT + Layout.GAP + Layout.LINE, PLAYER_Y = Layout.playerY(HELD_Y + Layout.SLOT);

    /** A thing the port holds. {@code fluid} means that the amount is in thousandths of a bucket. */
    public record Held(ItemStack shown, long amount, boolean fluid) {}

    private final @Nullable WorldSocket port;
    public String name = "";
    public PortMode mode = PortMode.CABLES;
    /** The side of the block it works on, or null for the one it lies on. */
    public @Nullable Direction face;
    public boolean connected, running;
    public int recipes;
    public List<ItemStack> samples = List.of();
    public List<Held> held = List.of();

    public PortMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (WorldSocket) null);
        extra.readBlockPos();
    }
    PortMenu(int id, Inventory inventory, @Nullable WorldSocket port) {
        super(Pockets.PORT_MENU.get(), id, inventory);
        this.port = port;
        addSlot(new Only(port == null ? new SimpleContainer(1) : port.cards(), 0, CARD_X, CARD_Y, Slot.Section.CONTAINER) {
            @Override public boolean mayPlace(ItemStack stack) { return stack.is(Automation.POWER_CARD.get()) && mayChange(); }
            @Override public boolean mayPickup(Player who) { return mayChange(); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public int getMaxStackSize(ItemStack stack) { return 1; }
        });
        playerSlots(inventory, 8, PLAYER_Y);
    }

    private boolean mayChange() { return port == null || player instanceof ServerPlayer p && port.allows(p, Right.MANAGE); }
    public boolean card() { return slots.getFirst().hasItem(); }

    @Override public boolean stillValid(Player player) { return port == null || port.stillValid(player); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Keys keys = Keys.in(player.registryAccess());
        buf.writeUtf(port.device().customName());
        buf.writeEnum(port.mode());
        buf.writeNullable(port.face(), Direction.STREAM_CODEC);
        buf.writeBoolean(port.connected());
        buf.writeBoolean(port.computer() != null);
        buf.writeVarInt(port.recipes());
        buf.writeVarInt(port.samples().size());
        for (ResKey key : port.samples()) ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, keys.shown(key));
        buf.writeVarInt(port.held().size());
        for (Map.Entry<ResKey, Long> e : port.held().entrySet()) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, keys.shown(e.getKey()));
            buf.writeVarLong(e.getValue());
            buf.writeBoolean(e.getKey().kind() == ResKey.Kind.FLUID);
        }
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        name = buf.readUtf();
        mode = buf.readEnum(PortMode.class);
        face = buf.readNullable(Direction.STREAM_CODEC);
        connected = buf.readBoolean();
        running = buf.readBoolean();
        recipes = buf.readVarInt();
        List<ItemStack> shown = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) shown.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        samples = shown;
        List<Held> now = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) now.add(new Held(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarLong(), buf.readBoolean()));
        held = now;
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (port == null || !port.allows(player, Right.MANAGE)) return;
        switch (action) {
            case NAME -> port.rename(buf.readUtf(NAME_LENGTH));
            case MODE -> port.mode(buf.readEnum(PortMode.class));
            case SAMPLE -> sample(buf.readVarInt());
            case FACE -> port.face(buf.readNullable(Direction.STREAM_CODEC));
            default -> { return; }
        }
        syncSoon();
    }
    /** A click with something held makes it a sample, and one with an empty hand takes the sample away. A bucket stands for what is in it. */
    private void sample(int index) {
        if (index < 0 || index >= WorldSocket.SAMPLES) return;
        List<ResKey> now = new ArrayList<>(port.samples());
        if (getCarried().isEmpty()) {
            if (index >= now.size()) return;
            now.remove(index);
        } else {
            ResKey key = Platform.GET.fluidIn(player.registryAccess(), getCarried());
            if (key == null) key = Keys.in(player.registryAccess()).of(getCarried());
            if (key == null || now.contains(key)) return;
            if (index < now.size()) now.set(index, key);
            else now.add(key);
        }
        port.samples(now);
    }
}

package dev.siliconics.wifi;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.StorageIndex;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import org.jspecify.annotations.Nullable;

/**
 * A small screen on a cable block that shows one item or fluid and how much of it the network holds. An empty hand takes a
 * stack, sneaking takes one, the item shown is stored, a double click stores all of it, and anything else is shown instead.
 */
public final class DisplayPart extends CablePart {
    /** Ticks between two changes of the number on the screen, so that it changes at most twice a second. */
    private static final int SHOW_EVERY = 10, DOUBLE_CLICK = 10;

    private final class Screen extends NetDevice {
        private @Nullable Network watched;
        private final Consumer<StorageIndex.Changes> watcher = changes -> {
            ResKey key = shown();
            if (key != null && changes.counts().containsKey(key)) wake(1);
        };

        Screen() { super(cable, side.ordinal()); }

        @Override public String kind() { return "siliconics.device.item_display"; }
        @Override public boolean on() { return lit || wants() <= 0; }
        @Override public double wants() { return Wifi.DISPLAY_WATTS.get(); }
        @Override public void powered(double watts) {
            boolean now = holds(watts, lit);
            if (now == lit) return;
            lit = now;
            changed();
            sync();
        }
        @Override public void joined(Network network) {
            if (watched != network) {
                watched = network;
                network.watch(watcher);
            }
            wake(1);
        }
        @Override public int work(Network network, long now) {
            long early = counted + SHOW_EVERY - now;
            if (early > 0 && early <= SHOW_EVERY) return (int) early;
            ResKey key = shown();
            long held = key == null ? 0 : network.count(key);
            if (held != count) {
                count = held;
                counted = now;
                sync();
            }
            return SLEEP;
        }
    }

    private final Screen device = new Screen();
    /** The item shown, one of it, or empty while a fluid or nothing is shown. */
    private ItemStack item = ItemStack.EMPTY;
    private @Nullable Fluid fluid;
    private DataComponentPatch patch = DataComponentPatch.EMPTY;
    private long count, counted;
    private boolean lit;
    private @Nullable UUID insertedBy;
    private long insertedAt;

    DisplayPart(CableEntity cable, Side side, PartKind kind) { super(cable, side, kind); }

    /** The item shown, or an empty stack. */
    public ItemStack item() { return item; }
    /** The fluid shown, or null. */
    public @Nullable Fluid fluid() { return fluid; }
    /** The number on the screen: items, or thousandths of a bucket. */
    public long count() { return count; }
    /** Whether the screen has power. */
    public boolean lit() { return lit; }

    private @Nullable ResKey shown() {
        if (cable.getWorld() == null) return null;
        Keys keys = Keys.in(Levels.registryAccess(cable.getWorld()));
        return fluid != null ? keys.of(fluid, patch) : keys.of(item);
    }

    @Override public NetDevice device() { return device; }

    @Override public List<ModelBox> boxes() {
        ModelBox.Face screen = new ModelBox.Face("block/part/display_front", null, 0, lit);
        return List.of(ModelBox.of(2, 2, 0, 14, 14, 2, "block/part/plate2").with(Side.NORTH, screen));
    }

    // ------------------------------------------------------------------ clicks
    @Override public boolean wants(EntityPlayer player, ItemStack held) {
        return !(held.getItem() instanceof HandTool) && (!held.isEmpty() || player.getHeldItemMainhand().isEmpty());
    }

    @Override public boolean use(EntityPlayerMP player, ItemStack held, BlockHitResult hit) {
        // A tool that let the click pass must reach its own use, and not count as an empty hand.
        if (held.getItem() instanceof HandTool || held.isEmpty() && !player.getHeldItemMainhand().isEmpty()) return false;
        Network network = device.network();
        if (network == null) {
            Players.displayClientMessage(player, Text.of("display.off"), true);
            return true;
        }
        ResKey key = shown();
        if (key == null) {
            if (held.isEmpty()) Players.displayClientMessage(player, Text.of("display.blank"), true);
            else set(player, network, held);
        } else if (fluid != null) {
            useFluid(player, network, key, held);
        } else {
            long now = player.world.getTotalWorldTime();
            boolean same = !held.isEmpty() && key.equals(Keys.in(Entities.registryAccess(player)).of(held));
            // The first of the two clicks has often emptied the hand. Anything else in it is not a second click.
            boolean twice = (held.isEmpty() || same) && player.getUniqueID().equals(insertedBy) && now - insertedAt <= DOUBLE_CLICK;
            if (twice) insertAll(player, network, key);
            else if (held.isEmpty()) take(player, network, key, player.isSneaking());
            else if (same) insert(player, network, key, held, now);
            else set(player, network, held);
        }
        return true;
    }

    private boolean permits(EntityPlayerMP player, Right right) {
        if (device.networks().allows(player, device.id(), right)) return true;
        Players.displayClientMessage(player, Component.translatable("siliconics.refused." + right.name().toLowerCase(Locale.ROOT)), true);
        return false;
    }

    private void set(EntityPlayerMP player, Network network, ItemStack held) {
        if (!permits(player, Right.REWIRE)) return;
        var liquid = Platform.GET.drain(Stacks.copyWithCount(held, 1));
        Keys keys = Keys.in(Entities.registryAccess(player));
        ResKey key = liquid != null ? keys.of(liquid.fluid(), liquid.patch()) : keys.of(held);
        // Data that cannot be written cannot be counted either.
        if (key == null) return;
        item = liquid != null ? ItemStack.EMPTY : Stacks.copyWithCount(held, 1);
        fluid = liquid != null ? liquid.fluid() : null;
        patch = liquid != null ? liquid.patch() : DataComponentPatch.EMPTY;
        insertedBy = null;
        count = network.count(key);
        counted = device.networks().now();
        sync();
    }

    private void take(EntityPlayerMP player, Network network, ResKey key, boolean one) {
        if (!permits(player, Right.TAKE)) return;
        int want = (int) Math.min(network.count(key), one ? 1 : item.getMaxStackSize());
        int got = want <= 0 ? 0 : (int) network.extract(null, 0, key, want, true);
        if (got > 0) player.setHeldItem(EnumHand.MAIN_HAND, Stacks.copyWithCount(item, got));
    }

    private void insert(EntityPlayerMP player, Network network, ResKey key, ItemStack held, long now) {
        if (!permits(player, Right.INSERT)) return;
        held.shrink((int) network.insert(null, 0, key, held.getCount(), true));
        insertedBy = player.getUniqueID();
        insertedAt = now;
    }

    private void insertAll(EntityPlayerMP player, Network network, ResKey key) {
        insertedBy = null;
        if (!permits(player, Right.INSERT)) return;
        Keys keys = Keys.in(Entities.registryAccess(player));
        InventoryPlayer inventory = player.inventory;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (key.equals(keys.of(stack))) stack.shrink((int) network.insert(null, 0, key, stack.getCount(), true));
        }
    }

    /** Empties one held container of the fluid shown into the network, or fills one from it. Others change what is shown. */
    private void useFluid(EntityPlayerMP player, Network network, ResKey key, ItemStack held) {
        if (held.isEmpty()) {
            Players.displayClientMessage(player, Text.of("display.fluid"), true);
            return;
        }
        ItemStack one = Stacks.copyWithCount(held, 1);
        var inside = Platform.GET.drain(one);
        if (inside != null) {
            if (!key.equals(Keys.in(Entities.registryAccess(player)).of(inside.fluid(), inside.patch()))) set(player, network, held);
            // Only all of what one container holds is taken, so none of it is lost.
            else if (permits(player, Right.INSERT) && network.insertWhole(key, inside.amount())) swap(player, held, inside.left());
            return;
        }
        var filled = Platform.GET.fill(one, fluid, patch, Integer.MAX_VALUE);
        if (filled == null) {
            set(player, network, held);
            return;
        }
        if (!permits(player, Right.TAKE) || network.extract(null, 0, key, filled.amount(), false) < filled.amount()) return;
        network.extract(null, 0, key, filled.amount(), true);
        swap(player, held, filled.result());
    }

    /** One of the held containers becomes {@code into}. */
    private static void swap(EntityPlayerMP player, ItemStack held, ItemStack into) {
        EnumHand hand = held == player.getHeldItemOffhand() ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
        held.shrink(1);
        if (held.isEmpty()) player.setHeldItem(hand, into);
        else Players.giveBack(player.inventory, into);
    }

    // ------------------------------------------------------------------ look
    @Override public void saveLook(ValueOutput out) {
        if (!item.isEmpty()) out.store("item", GameCodecs.STACK, item);
        if (fluid != null) {
            out.store("fluid", BuiltInRegistries.FLUID.byNameCodec(), fluid);
            out.store("patch", DataComponentPatch.CODEC, patch);
        }
        out.putLong("count", count);
        if (lit) out.putBoolean("lit", true);
    }

    @Override public void loadLook(ValueInput in) {
        item = in.read("item", GameCodecs.STACK).orElse(ItemStack.EMPTY);
        fluid = in.read("fluid", BuiltInRegistries.FLUID.byNameCodec()).orElse(null);
        patch = in.read("patch", DataComponentPatch.CODEC).orElse(DataComponentPatch.EMPTY);
        count = in.getLongOr("count", 0);
        lit = in.getBooleanOr("lit", false);
    }
}

package dev.siliconics.wifi;

import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.Side;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.security.Hacks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;

/** A Wi-Fi access point on one side of a cable block. Portable terminals reach its network while they are in range. */
public final class AccessPoint extends CablePart {
    /** The access point as a device of its network. */
    public final class Radio extends NetDevice implements Hacks.Antenna {
        Radio() { super(cable, side.ordinal()); }

        @Override public String kind() { return "siliconics.device.wifi_ap"; }
        @Override public boolean on() { return lit || wants() <= 0; }
        @Override public double wants() { return Wifi.WATTS.get(); }
        @Override public void powered(double watts) {
            boolean now = holds(watts, lit);
            if (now == lit) return;
            lit = now;
            changed();
            sync();
        }
        @Override public void attached() { Coverage.add(this); }

        /** Whether a player is inside the sphere this access point reaches. Walls do not matter. */
        public boolean covers(EntityPlayer player) {
            return player.world == host.getWorld() && Entities.position(player).distanceTo(Positions.atCenterOf(pos())) <= range();
        }
        @Override public boolean reaches(EntityPlayerMP player) { return covers(player); }
    }

    private final Radio device = new Radio();
    private int modules;
    private boolean lit;

    AccessPoint(CableEntity cable, Side side, PartKind kind) { super(cable, side, kind); }

    /** Range modules fitted. */
    public int modules() { return modules; }
    /** Blocks reached in every direction. */
    public int range() { return Wifi.RANGE.get() + modules * Wifi.MODULE_RANGE.get(); }
    @Override public Radio device() { return device; }

    @Override public List<ModelBox> boxes() {
        ModelBox.Face face = new ModelBox.Face("block/wifi_ap", new ModelBox.Uv(0, 0, 16, 16), 0, lit);
        return List.of(ModelBox.of(3, 3, 0, 13, 13, 2, "block/wifi_ap").with(Side.NORTH, face).with(Side.SOUTH, face));
    }

    @Override public boolean wants(EntityPlayer player, ItemStack held) {
        return Stacks.is(held, Wifi.RANGE_MODULE.get()) || held.isEmpty() && player.getHeldItemMainhand().isEmpty();
    }

    @Override public boolean use(EntityPlayerMP player, ItemStack held, BlockHitResult hit) {
        // A tool that let the click pass must reach its own use, and not count as an empty hand.
        if (held.getItem() instanceof HandTool || held.isEmpty() && !player.getHeldItemMainhand().isEmpty()) return false;
        if (Stacks.is(held, Wifi.RANGE_MODULE.get())) {
            if (!permits(player, Right.REWIRE)) return true;
            if (modules >= Wifi.MAX_MODULES.get()) {
                Players.displayClientMessage(player, Text.of("wifi.full"), true);
                return true;
            }
            modules++;
            if (!player.isCreative()) held.shrink(1);
            fitted(player);
            return true;
        }
        if (!held.isEmpty()) return false;
        if (player.isSneaking() && modules > 0) {
            if (!permits(player, Right.REWIRE)) return true;
            modules--;
            Players.giveBack(player.inventory, Stacks.of(Wifi.RANGE_MODULE.get()));
            fitted(player);
            return true;
        }
        if (permits(player, Right.VIEW)) tell(player);
        return true;
    }

    private boolean permits(EntityPlayerMP player, Right right) {
        if (device.networks().allows(player, device.id(), right)) return true;
        Players.displayClientMessage(player, Component.translatable("siliconics.refused." + right.name().toLowerCase(Locale.ROOT)), true);
        return false;
    }

    private void fitted(EntityPlayerMP player) {
        cable.markDirty();
        tell(player);
    }
    private void tell(EntityPlayerMP player) { Players.displayClientMessage(player, Text.of("wifi.range", range(), modules, Wifi.MAX_MODULES.get()), true); }

    @Override public List<ItemStack> contents() {
        if (modules == 0) return List.of();
        ItemStack out = Stacks.of(Wifi.RANGE_MODULE.get(), modules);
        modules = 0;
        return List.of(out);
    }
    @Override public List<ItemStack> drops(boolean careful) {
        List<ItemStack> out = new ArrayList<>(contents());
        out.addAll(super.drops(careful));
        return out;
    }

    @Override public void saveLook(ValueOutput out) { if (lit) out.putBoolean("lit", true); }
    @Override public void loadLook(ValueInput in) { lit = in.getBooleanOr("lit", false); }
    @Override public void save(ValueOutput out) { out.putInt("modules", modules); }
    @Override public void load(ValueInput in) { modules = Math.max(0, in.getIntOr("modules", 0)); }
}

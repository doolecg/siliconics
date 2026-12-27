package dev.siliconics.wifi;

import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.Side;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.NetDevice;
import dev.siliconics.security.Hacks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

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
        public boolean covers(Player player) {
            return player.level() == host.getLevel() && player.position().distanceTo(Vec3.atCenterOf(pos())) <= range();
        }
        @Override public boolean reaches(ServerPlayer player) { return covers(player); }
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

    @Override public boolean wants(Player player, ItemStack held) {
        return held.is(Wifi.RANGE_MODULE.get()) || held.isEmpty() && player.getMainHandItem().isEmpty();
    }

    @Override public boolean use(ServerPlayer player, ItemStack held, BlockHitResult hit) {
        // A tool that let the click pass must reach its own use, and not count as an empty hand.
        if (held.getItem() instanceof HandTool || held.isEmpty() && !player.getMainHandItem().isEmpty()) return false;
        if (held.is(Wifi.RANGE_MODULE.get())) {
            if (!permits(player, Right.REWIRE)) return true;
            if (modules >= Wifi.MAX_MODULES.get()) {
                player.sendOverlayMessage(Text.of("wifi.full"));
                return true;
            }
            modules++;
            if (!player.isCreative()) held.shrink(1);
            fitted(player);
            return true;
        }
        if (!held.isEmpty()) return false;
        if (player.isSecondaryUseActive() && modules > 0) {
            if (!permits(player, Right.REWIRE)) return true;
            modules--;
            player.getInventory().placeItemBackInInventory(new ItemStack(Wifi.RANGE_MODULE.get()), Prediction.SERVER_ONLY);
            fitted(player);
            return true;
        }
        if (permits(player, Right.VIEW)) tell(player);
        return true;
    }

    private boolean permits(ServerPlayer player, Right right) {
        if (device.networks().allows(player, device.id(), right)) return true;
        player.sendOverlayMessage(Component.translatable("siliconics.refused." + right.name().toLowerCase(Locale.ROOT)));
        return false;
    }

    private void fitted(ServerPlayer player) {
        cable.setChanged();
        tell(player);
    }
    private void tell(ServerPlayer player) { player.sendOverlayMessage(Text.of("wifi.range", range(), modules, Wifi.MAX_MODULES.get())); }

    @Override public List<ItemStack> contents() {
        if (modules == 0) return List.of();
        ItemStack out = new ItemStack(Wifi.RANGE_MODULE.get(), modules);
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

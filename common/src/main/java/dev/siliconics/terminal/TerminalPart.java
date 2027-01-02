package dev.siliconics.terminal;

import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.Side;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;

/** A flat terminal screen on one side of a cable block. */
public final class TerminalPart extends CablePart {
    private final TerminalDevice device;
    private boolean lit;

    TerminalPart(CableEntity cable, Side side, PartKind kind, TerminalKind screen) {
        super(cable, side, kind);
        device = new TerminalDevice(cable, side.ordinal(), screen, this::lit, () -> cable.part(side) == this);
    }

    private void lit(boolean on) {
        if (lit == on) return;
        lit = on;
        sync();
    }

    @Override public TerminalDevice device() { return device; }

    @Override public List<ModelBox> boxes() {
        String panel = "block/part/" + switch (device.screen()) { case PLAIN -> "terminal"; case CRAFTING -> "crafting"; case PATTERN -> "pattern"; } + "_panel";
        ModelBox plate = ModelBox.of(1, 1, 0, 15, 15, 2, "block/part/plate1").with(Side.NORTH, new ModelBox.Face(panel, null, 0, lit));
        return List.of(plate);
    }

    @Override public boolean use(ServerPlayer player, ItemStack held, BlockHitResult hit) { return device.open(player); }
    @Override public boolean wants(Player player, ItemStack held) { return true; }
    @Override public List<ItemStack> contents() { return device.takeAll(); }
    @Override public List<ItemStack> drops(boolean careful) {
        List<ItemStack> out = new ArrayList<>(contents());
        out.addAll(super.drops(careful));
        return out;
    }

    @Override public void saveLook(ValueOutput out) { if (lit) out.putBoolean("lit", true); }
    @Override public void loadLook(ValueInput in) { lit = in.getBooleanOr("lit", false); }
}

package dev.siliconics.security;

import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.core.Side;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.UUIDUtil;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** A box clipped beside a cable. It reads the run without plugging into it, so the network itself is not changed. */
final class IntrusionKit extends CablePart {
    private static final ModelBox.Face FRONT = new ModelBox.Face("block/intrusion_kit_front", new ModelBox.Uv(0, 0, 16, 16), 0, false);
    private static final List<ModelBox> LOOK = List.of(ModelBox.of(4, 4, 0, 12, 12, 3, "block/intrusion_kit_front").with(Side.NORTH, FRONT).with(Side.SOUTH, FRONT));

    private final NetDevice device;
    @Nullable UUID hacker;
    int run;

    IntrusionKit(CableEntity cable, Side side) {
        super(cable, side, Security.INTRUSION_KIT);
        device = new NetDevice(cable, side.ordinal()) {
            @Override public String kind() { return "item.siliconics.intrusion_kit"; }
            @Override public int ports() { return 0; }
        };
    }

    @Override public NetDevice device() { return device; }
    @Override public List<ModelBox> boxes() { return LOOK; }

    /** The one who placed it may take it back, and so may those whose cables it sits on. */
    @Override public boolean removableBy(EntityPlayerMP player) { return player.getUniqueID().equals(hacker) || Protection.mayRewireCables(player, cable); }

    @Override public boolean use(EntityPlayerMP player, ItemStack held, BlockHitResult hit) {
        if (!player.getUniqueID().equals(hacker)) return false;
        String problem = Hacks.resume(player, this);
        if (problem != null) Players.displayClientMessage(player, Component.translatable(problem), true);
        return true;
    }
    @Override public boolean wants(EntityPlayer player, ItemStack held) { return held.isEmpty(); }

    @Override public void save(ValueOutput out) {
        out.storeNullable("hacker", UUIDUtil.CODEC, hacker);
        out.putInt("run", run);
    }
    @Override public void load(ValueInput in) {
        hacker = in.read("hacker", UUIDUtil.CODEC).orElse(null);
        run = in.getIntOr("run", 0);
    }
}

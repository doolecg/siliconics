package dev.siliconics.security;

import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Strand;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** Used on any device or cable, it opens the rights screen of that network. */
final class AccessKey extends HandTool {
    AccessKey(Properties properties) { super(properties); }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        BlockEntity be = context.getLevel().getBlockEntity(context.getClickedPos());
        if (context.getPlayer() == null || !(be instanceof DeviceHost host)) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        NetDevice device;
        if (be instanceof CableEntity cable) device = onCable(player, cable);
        else {
            device = host.deviceAt(context.getClickedFace(), context.getClickLocation().y - context.getClickedPos().getY());
            // A side that takes no cable still belongs to the block's network.
            if (device == null) {
                List<NetDevice> all = new ArrayList<>();
                host.devices(all::add);
                if (!all.isEmpty()) device = all.getFirst();
            }
        }
        if (device == null || device.id() == 0) player.displayClientMessage(Component.translatable("siliconics.access.nothing"), true);
        else AccessMenu.open(player, device);
        return InteractionResult.SUCCESS;
    }

    /** The network of the part or cable pointed at. An intrusion kit is passed over, as it belongs to no network. */
    private static @Nullable NetDevice onCable(ServerPlayer player, CableEntity cable) {
        CableEntity.Target t = cable.target(player);
        if (t != null && t.part() != null && !(t.part() instanceof IntrusionKit)) return t.part().device();
        List<Strand> strands = new ArrayList<>(cable.strands());
        if (t != null && t.strand() != null) strands.addFirst(t.strand());
        Networks n = Networks.of(player.level().getServer());
        for (Strand s : strands) {
            RunInfo run = n.run(s.run());
            if (run == null) continue;
            for (RunInfo.Plug plug : run.plugs()) {
                NetDevice device = n.device(plug.device());
                if (device != null) return device;
            }
        }
        return null;
    }
}

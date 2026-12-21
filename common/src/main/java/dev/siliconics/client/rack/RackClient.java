package dev.siliconics.client.rack;

import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.rack.Rack;
import dev.siliconics.rack.RackBlock;
import dev.siliconics.rack.UnitType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** The screens of the rack, the way back from a unit to it, and the line that says which unit a click would reach. */
public final class RackClient {
    private RackClient() {}

    public static void init() {
        ClientReg.screen(Rack.MENU, RackScreen::new);
        ClientReg.screen(Rack.PATCH_MENU, PatchScreen::new);
        Packets.onClient("rack_unit", buf -> {
            int id = buf.readVarInt();
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof SyncedMenu menu && menu.containerId == id) menu.back = true;
        });
        SyncedScreen.back = menu -> Packets.sendToServer(menu.player.registryAccess(), "back", buf -> buf.writeVarInt(menu.containerId));
        ClientReg.TICK.add(RackClient::tick);
    }

    /** While a cable is in hand its own preview says where it would plug in. */
    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null || mc.gui.hud.isHidden()) return;
        ItemStack held = mc.player.getMainHandItem();
        if (!held.isEmpty() && UnitType.of(held) == null) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        if (!(mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof RackBlock)) return;
        if (!(mc.level.getBlockEntity(hit.getBlockPos()) instanceof DeviceHost host)) return;
        Component name = host.portName(hit.getDirection(), hit.getLocation().y - hit.getBlockPos().getY());
        if (name != null) mc.gui.hud.setOverlayMessage(name, false);
    }
}

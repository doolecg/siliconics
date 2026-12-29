package dev.siliconics.client.rack;

import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.ClientPlayers;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.rack.Rack;
import dev.siliconics.rack.RackBlock;
import dev.siliconics.rack.UnitType;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

/** The screens of the rack, the way back from a unit to it, and the line that says which unit a click would reach. */
public final class RackClient {
    private RackClient() {}

    public static void init() {
        ClientReg.screen(Rack.MENU, RackScreen::new);
        ClientReg.screen(Rack.PATCH_MENU, PatchScreen::new);
        Packets.onClient("rack_unit", buf -> {
            int id = buf.readVarInt();
            var player = Minecraft.getMinecraft().player;
            if (player != null && player.openContainer instanceof SyncedMenu menu && menu.windowId == id) menu.back = true;
        });
        SyncedScreen.back = menu -> Packets.sendToServer(Entities.registryAccess(menu.player), "back", buf -> buf.writeVarInt(menu.windowId));
        ClientReg.TICK.add(RackClient::tick);
    }

    /** While a cable is in hand its own preview says where it would plug in. */
    private static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.currentScreen != null || mc.gameSettings.hideGUI) return;
        ItemStack held = mc.player.getHeldItemMainhand();
        if (!held.isEmpty() && UnitType.of(held) == null) return;
        if (!(BlockHitResult.of(mc.objectMouseOver) instanceof BlockHitResult hit)) return;
        if (!(mc.world.getBlockState(hit.getBlockPos()).getBlock() instanceof RackBlock)) return;
        if (!(mc.world.getTileEntity(hit.getBlockPos()) instanceof DeviceHost host)) return;
        Component name = host.portName(hit.getDirection(), hit.getLocation().y - hit.getBlockPos().getY());
        if (name != null) ClientPlayers.displayClientMessage(mc.player, name, true);
    }
}

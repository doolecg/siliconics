package dev.siliconics.client.gear;

import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.gear.Gear;
import dev.siliconics.gear.MapMenu;
import net.minecraft.client.Minecraft;

/** Screens and messages of the gear, on the client only. */
public final class GearClient {
    private GearClient() {}

    public static void init() {
        ClientReg.screen(Gear.SWITCH_MENU, SwitchScreen::new);
        ClientReg.screen(Gear.MAP_MENU, MapScreen::new);
        Packets.onClient(MapMenu.CHANNEL, buf -> {
            int id = buf.readVarInt();
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof MapMenu menu && menu.containerId == id) menu.apply(buf);
        });
    }
}

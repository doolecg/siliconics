package dev.siliconics.client.sensor;

import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.sensor.Sensing;
import dev.siliconics.sensor.SensorMenu;
import net.minecraft.client.Minecraft;

public final class SensorClient {
    private SensorClient() {}

    public static void init() {
        ClientReg.screen(Sensing.MENU, SensorScreen::new);
        Packets.onClient(SensorMenu.CHANNEL, buf -> {
            int id = buf.readVarInt();
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof SensorMenu menu && menu.containerId == id) menu.readMap(buf);
        });
    }
}

package dev.siliconics.client.wifi;

import dev.siliconics.Packets;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.mc.BlockEntityRendererProvider;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.InputConstants;
import dev.siliconics.mc.KeyMapping;
import net.minecraft.client.Minecraft;

/** The key that opens a portable terminal and the renderer of the item display. */
public final class WifiClient {
    private static final KeyMapping OPEN = new KeyMapping("key.siliconics.portable_terminal", InputConstants.NONE, GuideClient.CATEGORY);

    private WifiClient() {}

    public static void init() {
        ClientReg.KEYS.add(OPEN);
        ClientReg.TICK.add(WifiClient::tick);
        BlockEntityRendererProvider<CableEntity> display = DisplayRenderer::new;
        ClientReg.renderer(Cables.ENTITY, display);
    }

    private static void tick() {
        while (OPEN.consumeClick()) {
            var player = Minecraft.getMinecraft().player;
            if (player != null) Packets.sendToServer(Entities.registryAccess(player), "portable_open", buf -> {});
        }
    }
}

package dev.siliconics.client.wifi;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ClientReg;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

/** The key that opens a portable terminal and the renderer of the item display. */
public final class WifiClient {
    private static final KeyMapping OPEN = new KeyMapping("key.siliconics.portable_terminal", InputConstants.Type.KEYBOARD,
            InputConstants.UNKNOWN.getValue(), new KeyMapping.Category(Siliconics.id("main")));

    private WifiClient() {}

    public static void init() {
        ClientReg.KEYS.add(OPEN);
        ClientReg.TICK.add(WifiClient::tick);
        BlockEntityRendererProvider<CableEntity, DisplayRenderer.State> display = DisplayRenderer::new;
        ClientReg.renderer(Cables.ENTITY, display);
    }

    private static void tick() {
        while (OPEN.consumeClick()) {
            var player = Minecraft.getInstance().player;
            if (player != null) Packets.sendToServer(player.registryAccess(), "portable_open", buf -> {});
        }
    }
}

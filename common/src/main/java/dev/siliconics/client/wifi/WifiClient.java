package dev.siliconics.client.wifi;

import dev.siliconics.Packets;
import dev.siliconics.Shortcut;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.KeyBinds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

/** The key that opens a portable terminal and the renderer of the item display. */
public final class WifiClient {
    private static final KeyMapping OPEN = KeyBinds.of(Shortcut.PORTABLE_TERMINAL);

    private WifiClient() {}

    public static void init() {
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

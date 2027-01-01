package dev.siliconics.forge.client;

import dev.siliconics.Packets;
import net.minecraft.client.Minecraft;

/** What a packet from the server does on a client. A class of its own, so that a server never loads it. */
public final class ClientMessages {
    private ClientMessages() {}

    public static void receive(Packets.ToClient message) {
        var player = Minecraft.getInstance().player;
        if (player != null) Packets.receive(message, player.level().registryAccess());
    }
}

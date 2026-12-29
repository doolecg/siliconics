package dev.siliconics.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

public final class ClientPlayers {
    private ClientPlayers() {}
    public static void displayClientMessage(EntityPlayerSP player, Component text, boolean bar) {
        if (bar) Minecraft.getMinecraft().ingameGUI.setOverlayMessage(text.coded(), false); else sendSystemMessage(player, text);
    }
    public static void sendSystemMessage(EntityPlayerSP player, Component text) { player.sendMessage(text.vanilla()); }
}

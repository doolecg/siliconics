package dev.siliconics.client.terminal;

import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalWire;
import dev.siliconics.terminal.Terminals;
import net.minecraft.client.Minecraft;

/** Client-side setup of the terminals. */
public final class TerminalClient {
    private TerminalClient() {}

    public static void init() {
        TerminalMenu.visibleRows = TerminalScreen::rows;
        ClientReg.screen(Terminals.MENU, TerminalScreen::new);
        ClientReg.screen(Terminals.JOBS_MENU, JobsScreen::new);
        ClientReg.screen(Terminals.WARNINGS_MENU, WarningsScreen::new);
        ClientReg.screen(Terminals.CARD_MENU, ViewCardScreen::new);
        Packets.onClient("terminal", buf -> {
            int id = buf.readVarInt();
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof TerminalMenu menu && menu.containerId == id) TerminalWire.read(buf, menu.mirror);
        });
        Packets.onClient("crafted", buf -> CraftToast.show(TerminalWire.readKey(buf), buf.readVarLong()));
    }
}

package dev.siliconics.client.pocket;

import dev.siliconics.client.ClientReg;
import dev.siliconics.pocket.Pockets;

public final class PocketClient {
    private PocketClient() {}

    public static void init() {
        ClientReg.screen(Pockets.LOADER_MENU, LoaderScreen::new);
        ClientReg.screen(Pockets.PORT_MENU, PortScreen::new);
    }
}

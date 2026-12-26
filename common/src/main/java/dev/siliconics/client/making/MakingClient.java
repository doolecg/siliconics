package dev.siliconics.client.making;

import dev.siliconics.client.ClientReg;
import dev.siliconics.making.Making;

public final class MakingClient {
    private MakingClient() {}

    public static void init() {
        ClientReg.screen(Making.LITHOGRAPHY_MENU, LithographyScreen::new);
        ClientReg.screen(Making.GENERATOR_MENU, GeneratorScreen::new);
    }
}

package dev.siliconics.client.energy;

import dev.siliconics.client.ClientReg;
import dev.siliconics.energy.Energy;

public final class EnergyClient {
    private EnergyClient() {}

    public static void init() { ClientReg.screen(Energy.MENU, StoreScreen::new); }
}

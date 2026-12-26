package dev.siliconics.client.quantum;

import dev.siliconics.client.ClientReg;
import dev.siliconics.quantum.Quantum;

public final class QuantumClient {
    private QuantumClient() {}

    public static void init() {
        ClientReg.screen(Quantum.CONTROLLER_MENU, ControllerScreen::new);
        ClientReg.screen(Quantum.CRYOSTAT_MENU, CryostatScreen::new);
        ClientReg.screen(Quantum.COMPUTER_MENU, QuantumScreen::new);
        ClientReg.screen(Quantum.CONDENSER_MENU, MatterScreen::new);
        ClientReg.screen(Quantum.SCANNER_MENU, MatterScreen::new);
        ClientReg.screen(Quantum.REPLICATOR_MENU, MatterScreen::new);
    }
}

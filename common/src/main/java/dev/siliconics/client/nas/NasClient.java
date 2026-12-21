package dev.siliconics.client.nas;

import dev.siliconics.client.ClientReg;
import dev.siliconics.nas.NasFeature;

/** The screens of the NAS, the tape library and the recovery bench. */
public final class NasClient {
    private NasClient() {}

    public static void init() {
        ClientReg.screen(NasFeature.MENU_4, NasScreen::new);
        ClientReg.screen(NasFeature.MENU_8, NasScreen::new);
        ClientReg.screen(NasFeature.MENU_12, NasScreen::new);
        ClientReg.screen(NasFeature.TAPE_MENU, TapeScreen::new);
        ClientReg.screen(NasFeature.BENCH_MENU, BenchScreen::new);
    }
}

package dev.siliconics.client.energy;

import dev.siliconics.client.ClientReg;
import dev.siliconics.energy.BankEntity;
import dev.siliconics.energy.Energy;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public final class EnergyClient {
    private EnergyClient() {}

    public static void init() {
        ClientReg.screen(Energy.MENU, StoreScreen::new);
        ClientReg.screen(Energy.BANK_MENU, BankScreen::new);
        // One for each, because the game's registry refuses the same object twice.
        BlockEntityRendererProvider<BankEntity, BankRenderer.State> bank = BankRenderer::new, advanced = BankRenderer::new;
        ClientReg.renderer(Energy.BANK_TYPE, bank);
        ClientReg.renderer(Energy.ADVANCED_BANK_TYPE, advanced);
    }
}

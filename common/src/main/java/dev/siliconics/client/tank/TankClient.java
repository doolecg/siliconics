package dev.siliconics.client.tank;

import dev.siliconics.client.ClientReg;
import dev.siliconics.mc.BlockEntityRendererProvider;
import dev.siliconics.tank.TankEntity;
import dev.siliconics.tank.Tanks;

public final class TankClient {
    private TankClient() {}

    public static void init() {
        ClientReg.screen(Tanks.MENU, TankScreen::new);
        BlockEntityRendererProvider<TankEntity> renderer = TankRenderer::new;
        ClientReg.renderer(Tanks.TYPE, renderer);
    }
}

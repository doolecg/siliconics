package dev.siliconics.client.tank;

import dev.siliconics.client.ClientReg;
import dev.siliconics.tank.TankEntity;
import dev.siliconics.tank.Tanks;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public final class TankClient {
    private TankClient() {}

    public static void init() {
        ClientReg.screen(Tanks.MENU, TankScreen::new);
        BlockEntityRendererProvider<TankEntity, TankRenderer.State> renderer = TankRenderer::new;
        ClientReg.renderer(Tanks.TYPE, renderer);
    }
}

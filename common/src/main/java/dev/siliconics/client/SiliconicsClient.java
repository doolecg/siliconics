package dev.siliconics.client;

import dev.siliconics.Packets;
import dev.siliconics.client.making.MakingClient;
import dev.siliconics.client.nas.NasClient;
import dev.siliconics.client.security.SecurityScreens;
import dev.siliconics.client.gear.GearClient;
import dev.siliconics.client.quantum.QuantumClient;
import dev.siliconics.client.terminal.TerminalClient;
import dev.siliconics.client.wifi.WifiClient;
import dev.siliconics.automation.Automation;
import dev.siliconics.client.automation.CardHolderScreen;
import dev.siliconics.client.automation.FabricatorScreen;
import dev.siliconics.client.automation.MemoryReaderScreen;
import dev.siliconics.client.automation.PlateScreen;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.client.practice.PracticeClient;
import dev.siliconics.computer.Hardware;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.client.Minecraft;

public final class SiliconicsClient {
    private SiliconicsClient() {}

    /** Called once by the loader, on the client only. */
    public static void init() {
        ClientReg.screen(Hardware.COMPUTER_MENU, ComputerScreen::new);
        ClientReg.screen(Hardware.DESKTOP_MENU, DesktopScreen::new);
        KeyBinds.init();
        ClientReg.TICK.add(CableOverlay::tick);
        // The stick lights its screen once there is a recipe on it.
        ClientReg.MARKS.add(dev.siliconics.automation.RecipeStick.RECIPE);
        ClientReg.MARKS.add(Hardware.OS_LABEL);
        ClientReg.TICK.add(UpdateNotice::tick);
        dev.siliconics.Packets.onClient("lay_problem", buf -> CableOverlay.warn(buf.readUtf()));
        dev.siliconics.client.sound.SoundClient.init();
        MakingClient.init();
        dev.siliconics.client.far.DishScreen.register();
        NasClient.init();
        SecurityScreens.register();
        GearClient.init();
        QuantumClient.init();
        dev.siliconics.client.energy.EnergyClient.init();
        dev.siliconics.client.tank.TankClient.init();
        dev.siliconics.client.block.HollowMachineRenderer.init();
        dev.siliconics.client.whole.WholeRenderer.init();
        dev.siliconics.client.pocket.PocketClient.init();
        dev.siliconics.client.sensor.SensorClient.init();
        TerminalClient.init();
        dev.siliconics.client.rack.RackClient.init();
        WifiClient.init();
        ClientReg.screen(Automation.PLATE_MENU, PlateScreen::new);
        dev.siliconics.client.automation.FilterScreens.init();
        ClientReg.screen(Automation.FABRICATOR_MENU, FabricatorScreen::new);
        ClientReg.screen(Automation.MEMORY_READER_MENU, MemoryReaderScreen::new);
        ClientReg.screen(Automation.HOLDER_MENU, CardHolderScreen::new);
        GuideClient.init();
        PracticeClient.init();
        Packets.onClient("menu", buf -> {
            int id = buf.readVarInt();
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof SyncedMenu menu && menu.containerId == id) menu.read(buf);
        });
    }
}

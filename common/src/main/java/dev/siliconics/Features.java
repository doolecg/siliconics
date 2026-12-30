package dev.siliconics;

import dev.siliconics.automation.Automation;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.cable.Cables;
import dev.siliconics.computer.Hardware;
import dev.siliconics.making.Making;
import dev.siliconics.gear.Gear;
import dev.siliconics.gear.Router;
import dev.siliconics.guide.Guide;
import dev.siliconics.guide.GuideCards;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.nas.Notices;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Profile;
import dev.siliconics.platform.Platform;
import dev.siliconics.practice.Practice;
import dev.siliconics.rack.Rack;
import dev.siliconics.security.AccessMenu;
import dev.siliconics.security.Security;
import dev.siliconics.world.Milestones;
import dev.siliconics.world.Ruins;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.terminal.Terminals;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The list of features. Each one registers its own blocks, items, menus, packets and settings. */
final class Features {
    private Features() {}

    static void register() {
        Reg.add(Registries.CREATIVE_MODE_TAB, "main", () -> Platform.GET.tab(Component.translatable("itemGroup.siliconics"), Features::icon, Reg::fillTab));
        SyncedMenu.register();
        dev.siliconics.sound.Sounds.register();
        Updates.register();
        Networks.register();
        UnknownItem.register();
        ChemicalItem.register();
        Profile.register();
        Cables.register();
        Hardware.register();
        RecipeStick.register();
        Making.register();
        dev.siliconics.far.Far.register();
        dev.siliconics.comms.Comms.register();
        dev.siliconics.energy.Energy.register();
        dev.siliconics.tank.Tanks.register();
        NasFeature.register();
        Security.register();
        Gear.register();
        Ruins.register();
        Milestones.register();
        Quantum.register();
        dev.siliconics.whole.Wholes.register();
        dev.siliconics.pocket.Pockets.register();
        dev.siliconics.sensor.Sensing.register();
        Router.ACCESS = AccessMenu::open;
        Terminals.register();
        Automation.register();
        Guide.register();
        GuideCards.register();
        Practice.register();
        Notices.register();
        Rack.register();
        dev.siliconics.wifi.Wifi.register();
    }

    private static ItemStack icon() {
        ItemStack[] first = {ItemStack.EMPTY};
        Reg.fillTab(stack -> { if (first[0].isEmpty()) first[0] = stack; });
        return first[0];
    }
}

package dev.siliconics.test;

import baubles.api.BaubleType;
import baubles.api.BaublesApi;
import dev.siliconics.Packets;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Platform;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.wifi.PortableTerminalItem;
import dev.siliconics.wifi.Wifi;
import net.minecraft.item.ItemStack;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fml.common.Loader;

/** The portable terminal as a charger of any mod sees it. */
final class LoaderWifiTests {
    private LoaderWifiTests() {}

    static void register() {
        SharedGameTests.add("portableChargesInAnyCharger", 20, LoaderWifiTests::portableChargesInAnyCharger);
        if (Loader.isModLoaded("baubles")) SharedGameTests.add("wornPortableWorks", 100, LoaderWifiTests::wornPortableWorks);
    }

    /** In the belt slot of Baubles the terminal is charged and opened by its key as if it were in the inventory. */
    private static void wornPortableWorks(GameTestHelper h) {
        WifiTests.Site s = new WifiTests.Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            var p = s.b.player;
            ItemStack portable = s.linked(p);
            p.inventory.clear();
            BaublesApi.getBaublesHandler(p).setStackInSlot(BaubleType.BELT.getValidSlots()[0], portable);
            s.b.same(Platform.GET.worn(p).size(), 1, "things worn");
            PortableTerminalItem.setEnergy(Platform.GET.worn(p).getFirst(), 1_000);
            s.stand(p, 3);
            h.runAfterDelay(30, () -> {
                s.b.check(PortableTerminalItem.energy(Platform.GET.worn(p).getFirst()) > 1_000, "the worn terminal was not charged");
                Packets.receive(new Packets.ToServer("portable_open", Packets.pack(Levels.registryAccess(h.getLevel()), buf -> {})), p);
                s.b.check(p.openContainer instanceof TerminalMenu && p.openContainer.canInteractWith(p), "the worn terminal did not open");
                p.closeScreen();
                h.succeed();
            });
        });
    }

    private static void portableChargesInAnyCharger(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack portable = Stacks.of(Wifi.PORTABLE.get());
        var store = portable.getCapability(CapabilityEnergy.ENERGY, null);
        b.check(store != null, "the portable terminal offers no energy store");
        b.same(store.getMaxEnergyStored(), Wifi.capacity(), "capacity");
        b.same(store.receiveEnergy(Wifi.capacity() + 500, true), Wifi.capacity(), "that the charger would give");
        b.same(PortableTerminalItem.energy(portable), 0, "charge after only asking");
        b.same(store.receiveEnergy(Wifi.capacity() + 500, false), Wifi.capacity(), "taken from the charger");
        b.same(store.extractEnergy(100, false), 0, "given away");
        b.same(PortableTerminalItem.energy(portable), Wifi.capacity(), "charge in the terminal");
        h.succeed();
    }
}

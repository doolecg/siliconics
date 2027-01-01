package dev.siliconics.test;

import dev.siliconics.Packets;
import dev.siliconics.platform.Platform;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.wifi.PortableTerminalItem;
import dev.siliconics.wifi.Wifi;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;

/** The portable terminal as a charger of any mod sees it. */
public final class LoaderWifiTests {
    private LoaderWifiTests() {}

    public static void register() {
        SharedGameTests.add("portableChargesInAnyCharger", 20, LoaderWifiTests::portableChargesInAnyCharger);
        if (ModList.get().isLoaded("curios")) SharedGameTests.add("wornPortableWorks", 100, LoaderWifiTests::wornPortableWorks);
    }

    /** In the belt slot of Curios the terminal is charged and opened by its key as if it were in the inventory. */
    private static void wornPortableWorks(GameTestHelper h) {
        WifiTests.Site s = new WifiTests.Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            var p = s.b.player;
            ItemStack portable = s.linked(p);
            p.getInventory().clearContent();
            CuriosApi.getCuriosInventory(p).resolve().orElseThrow().setEquippedCurio("belt", 0, portable);
            s.b.same(Platform.GET.worn(p).size(), 1, "things worn");
            PortableTerminalItem.setEnergy(Platform.GET.worn(p).get(0), 1_000);
            s.stand(p, 3);
            h.runAfterDelay(30, () -> {
                s.b.check(PortableTerminalItem.energy(Platform.GET.worn(p).get(0)) > 1_000, "the worn terminal was not charged");
                Packets.receive(new Packets.ToServer("portable_open", Packets.pack(h.getLevel().registryAccess(), buf -> {})), p);
                s.b.check(p.containerMenu instanceof TerminalMenu && p.containerMenu.stillValid(p), "the worn terminal did not open");
                p.closeContainer();
                h.succeed();
            });
        });
    }

    private static void portableChargesInAnyCharger(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack portable = new ItemStack(Wifi.PORTABLE.get());
        var store = portable.getCapability(ForgeCapabilities.ENERGY).resolve().orElse(null);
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

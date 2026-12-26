package dev.siliconics.test;

import dev.siliconics.Packets;
import dev.siliconics.platform.Platform;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.wifi.PortableTerminalItem;
import dev.siliconics.wifi.Wifi;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.transaction.Transaction;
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
            CuriosApi.getCuriosInventory(p).orElseThrow().setEquippedCurio("belt", 0, portable);
            s.b.same(Platform.GET.worn(p).size(), 1, "things worn");
            PortableTerminalItem.setEnergy(Platform.GET.worn(p).getFirst(), 1_000);
            s.stand(p, 3);
            h.runAfterDelay(30, () -> {
                s.b.check(PortableTerminalItem.energy(Platform.GET.worn(p).getFirst()) > 1_000, "the worn terminal was not charged");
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
        var store = ItemAccess.forStack(portable).getCapability(Capabilities.Energy.ITEM);
        b.check(store != null, "the portable terminal offers no energy store");
        b.same(store.getCapacityAsLong(), Wifi.capacity(), "capacity");
        try (Transaction tx = Transaction.openRoot()) {
            b.same(store.insert(Wifi.capacity() + 500, tx), Wifi.capacity(), "taken from the charger");
            b.same(store.extract(100, tx), 0, "given away");
            tx.commit();
        }
        b.same(PortableTerminalItem.energy(portable), Wifi.capacity(), "charge in the terminal");
        h.succeed();
    }
}

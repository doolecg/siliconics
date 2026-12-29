package dev.siliconics.test;

import dev.siliconics.Packets;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.automation.FabricatorMenu;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.automation.MemoryReaderMenu;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.block.Upgrades;
import dev.siliconics.computer.Computer;
import dev.siliconics.making.Lithography;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** Fabricators, memory readers and the modules in machines. */
final class FabricatorTests {
    private FabricatorTests() {}

    static void register() {
        SharedGameTests.add("fabricatorWorksInItsTime", 300, FabricatorTests::fabricatorWorksInItsTime);
        SharedGameTests.add("fabricatorsShareAnOrder", 200, FabricatorTests::fabricatorsShareAnOrder);
        SharedGameTests.add("fabricatorMakesFromItsStick", 200, FabricatorTests::fabricatorMakesFromItsStick);
        SharedGameTests.add("twoPlayersStartOneOrder", 200, FabricatorTests::twoPlayersStartOneOrder);
        SharedGameTests.add("brokenFabricatorLosesNothing", 200, FabricatorTests::brokenFabricatorLosesNothing);
        SharedGameTests.add("memoryReaderInstalls", 200, FabricatorTests::memoryReaderInstalls);
        SharedGameTests.add("memoryReaderSaysNoRoom", 60, FabricatorTests::memoryReaderSaysNoRoom);
        SharedGameTests.add("oldFabricatorSticksMoveToDrives", 100, FabricatorTests::oldFabricatorSticksMoveToDrives);
        SharedGameTests.add("modulesSaveTimeAndEnergy", 200, FabricatorTests::modulesSaveTimeAndEnergy);
        SharedGameTests.add("modulesDropWithTheMachine", 60, FabricatorTests::modulesDropWithTheMachine);
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(9, 1, 10), C = new BlockPos(9, 1, 14);
    private static final String PLANKS = "minecraft:oak_planks", STICK = "minecraft:stick";

    private static Computer computer(Bench b, String... drives) {
        Computer c = b.computer(A, drives);
        c.setInventorySlotContents(Computer.PCIE, Bench.stack("nic", 1));
        return c;
    }
    private static Fabricator fabricator(Bench b, BlockPos at) {
        Fabricator f = (Fabricator) b.machine("fabricator", at, EnumFacing.NORTH);
        b.fine(b.cable(A, at.equals(B) ? EnumFacing.EAST : EnumFacing.SOUTH, at, EnumFacing.WEST));
        return f;
    }
    private static MemoryReader reader(Bench b) {
        MemoryReader r = (MemoryReader) b.machine("memory_reader", B, EnumFacing.NORTH);
        b.fine(b.cable(A, EnumFacing.EAST, B, EnumFacing.WEST));
        return r;
    }
    /** Four sticks from two planks. */
    private static ItemStack sticks(Bench b) { return CardsTests.stick(b, STICK, 4, true, "", List.of(), PLANKS, 2); }
    private static void install(Bench b, Network n) { b.check(RecipeFiles.install(n, Levels.registryAccess(b.h.getLevel()), sticks(b)), "the recipe was not installed"); }
    private static boolean lit(GameTestHelper h, BlockPos at) { return h.getBlockState(at).getValue(BlockStateProperties.LIT); }
    private static void modules(Upgrades upgrades, String module) { for (int i = 0; i < Upgrades.SLOTS; i++) upgrades.setInventorySlotContents(i, Bench.stack(module, 1)); }

    private static <M extends Container> M open(Bench b, TileEntity be, Class<M> type) {
        Acts.move(b.player, Positions.atCenterOf(be.getPos()));
        b.player.openContainer = ((MenuProvider) be).createMenu(1, b.player.inventory, b.player);
        return type.cast(b.player.openContainer);
    }
    private static void press(Bench b, int action, Consumer<RegistryFriendlyByteBuf> more) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(Levels.registryAccess(b.h.getLevel()), buf -> {
            buf.writeVarInt(1);
            buf.writeVarInt(action);
            more.accept(buf);
        })), b.player);
    }

    /** Four crafts take their forty ticks, or eight with four speed modules, and the machine is lit while it works. */
    private static void fabricatorWorksInItsTime(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        Fabricator f = fabricator(b, B);
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            install(b, n);
            n.insert(null, 0, b.key(PLANKS), 16, true);
            CardsTests.start(b, n, b.key(STICK), 16);
        });
        h.runAfterDelay(25, () -> {
            b.check(lit(h, B), "a working fabricator is dark");
            b.check(Stacks.is(f.making(), Items.STICK), "it shows " + f.making() + " on its bed");
        });
        h.runAfterDelay(40, () -> b.check(b.network(c).count(b.key(STICK)) < 16, "four crafts in less than their time"));
        h.runAfterDelay(65, () -> b.same(b.network(c).count(b.key(STICK)), 16, "sticks after the time of four crafts"));
        h.runAfterDelay(110, () -> {
            b.check(!lit(h, B) && f.making().isEmpty(), "an idle fabricator looks busy");
            modules(f.upgrades(), "speed_module");
            CardsTests.start(b, b.network(c), b.key(STICK), 16);
        });
        h.runAfterDelay(130, () -> {
            b.same(b.network(c).count(b.key(STICK)), 32, "sticks with four speed modules");
            b.same(b.network(c).count(b.key(PLANKS)), 0, "planks left");
            h.succeed();
        });
    }

    /** Two of them make one order together, in half the time. */
    private static void fabricatorsShareAnOrder(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        Fabricator one = fabricator(b, B), two = fabricator(b, C);
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            install(b, n);
            n.insert(null, 0, b.key(PLANKS), 16, true);
            CardsTests.start(b, n, b.key(STICK), 32);
        });
        h.runAfterDelay(25, () -> b.check(lit(h, B) && lit(h, C) && !one.making().isEmpty() && !two.making().isEmpty(), "only one of two fabricators works on the order"));
        h.runAfterDelay(65, () -> {
            b.same(b.network(c).count(b.key(STICK)), 32, "sticks after the time of four crafts");
            h.succeed();
        });
    }

    private static void fabricatorMakesFromItsStick(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        Fabricator f = fabricator(b, B);
        Map<Sounds.Cue, List<Long>> orders = new HashMap<>();
        h.runAfterDelay(5, () -> {
            b.network(c).insert(null, 0, b.key(PLANKS), 3, true);
            FabricatorMenu menu = open(b, f, FabricatorMenu.class);
            b.check(!menu.getSlot(0).isItemValid(CardsTests.stick(b, "minecraft:charcoal", 1, false, "Furnace", List.of(), "minecraft:oak_log", 1)), "the slot takes a recipe for a machine");
            b.check(menu.getSlot(0).isItemValid(sticks(b)), "the slot refuses a crafting recipe");
            menu.getSlot(0).putStack(sticks(b));
            for (var cue : List.of(Sounds.BOOP, Sounds.BEEP, Sounds.CHIME)) b.listen(cue, Entities.blockPosition(b.player), orders.computeIfAbsent(cue, k -> new ArrayList<>()));
            press(b, FabricatorMenu.AMOUNT, buf -> buf.writeVarLong(8));
            press(b, FabricatorMenu.START, buf -> {});
        });
        h.runAfterDelay(15, () -> {
            FabricatorMenu menu = (FabricatorMenu) b.player.openContainer;
            menu.detectAndSendChanges();
            b.check(menu.order == FabricatorMenu.Order.MISSING, "an order without enough planks is " + menu.order);
            b.same(menu.missing.size(), 1, "kinds missing");
            b.check(menu.missing.getFirst().key().equals(b.key(PLANKS)) && menu.missing.getFirst().amount() == 1, "missing " + menu.missing);
            b.check(b.network(c).jobs().jobs().isEmpty(), "it began an order it cannot finish");
            b.check(orders.get(Sounds.BOOP).size() == 1 && orders.get(Sounds.BEEP).isEmpty(), "a refused order did not boop");
            press(b, FabricatorMenu.AMOUNT, buf -> buf.writeVarLong(4));
            press(b, FabricatorMenu.START, buf -> {});
        });
        h.runAfterDelay(20, () -> b.player.openContainer.detectAndSendChanges());
        h.runAfterDelay(50, () -> {
            Network n = b.network(c);
            b.same(n.count(b.key(STICK)), 4, "sticks made from its own stick");
            b.same(n.count(b.key(PLANKS)), 1, "planks left");
            b.check(RecipeFiles.of(n).isEmpty(), "the recipe went on the drives");
            b.check(orders.get(Sounds.BEEP).size() == 1 && orders.get(Sounds.BOOP).size() == 1, "an accepted order did not beep");
            b.check(orders.get(Sounds.CHIME).size() == 1, "a finished order did not chime");
            b.check(Stacks.is(f.stick().getStackInSlot(0), sticks(b).getItem()), "the stick is gone");
            b.player.openContainer = b.player.inventoryContainer;
            h.succeed();
        });
    }

    /** Two players press Start while neither order has begun, because plans are worked out away from the server thread. */
    private static void twoPlayersStartOneOrder(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Computer c = computer(b, "ssd");
        Fabricator f = fabricator(b, B);
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            n.insert(null, 0, b.key(PLANKS), 16, true);
            b.networks().setAccess(c.id(), b.networks().access(c.id()).withPlayer(other.player.getUniqueID(), java.util.Set.of(dev.siliconics.core.security.Right.values())));
            FabricatorMenu first = open(b, f, FabricatorMenu.class), second = open(other, f, FabricatorMenu.class);
            first.getSlot(0).putStack(sticks(b));
            press(b, FabricatorMenu.AMOUNT, buf -> buf.writeVarLong(4));
            // A plan this small may be ready before the press returns. Then there is nothing to test, so it is tried again.
            for (int i = 0; i < 50 && first.order != FabricatorMenu.Order.PLANNING; i++) {
                press(b, FabricatorMenu.STOP, buf -> {});
                press(b, FabricatorMenu.START, buf -> {});
            }
            b.check(first.order == FabricatorMenu.Order.PLANNING, "the first order never had to wait for its plan");
            b.check(n.jobs().jobs().isEmpty(), "an order runs before its plan was looked at");
            press(other, FabricatorMenu.START, buf -> {});
            b.check(second.order == FabricatorMenu.Order.PLANNING || !n.jobs().jobs().isEmpty(), "the second player could not press Start");
            h.runAfterDelay(5, () -> {
                first.detectAndSendChanges();
                second.detectAndSendChanges();
                b.check(first.order == FabricatorMenu.Order.NONE && second.order == FabricatorMenu.Order.NONE, "the orders are " + first.order + " and " + second.order);
            });
        });
        h.runAfterDelay(80, () -> {
            Network n = b.network(c);
            b.same(n.count(b.key(STICK)), 4, "sticks of one order");
            b.same(n.count(b.key(PLANKS)), 14, "planks left after one order");
            b.player.openContainer = b.player.inventoryContainer;
            other.player.openContainer = other.player.inventoryContainer;
            h.succeed();
        });
    }

    /** The other fabricator makes what the broken one had on its bed. */
    private static void brokenFabricatorLosesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        fabricator(b, B);
        fabricator(b, C);
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            install(b, n);
            n.insert(null, 0, b.key(PLANKS), 8, true);
            CardsTests.start(b, n, b.key(STICK), 16);
        });
        h.runAfterDelay(14, () -> h.destroyBlock(B));
        h.runAfterDelay(90, () -> {
            Network n = b.network(c);
            b.same(n.count(b.key(STICK)), 16, "sticks");
            b.same(n.count(b.key(PLANKS)), 0, "planks left");
            b.check(n.jobs().jobs().isEmpty(), "the order is still open");
            h.succeed();
        });
    }

    private static void memoryReaderInstalls(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        MemoryReader r = reader(b);
        h.runAfterDelay(5, () -> {
            MemoryReaderMenu menu = open(b, r, MemoryReaderMenu.class);
            b.check(!menu.getSlot(0).isItemValid(Bench.stack("recipe_stick", 1)), "the reader takes a blank stick");
            menu.getSlot(0).putStack(sticks(b));
            // Another recipe for the same thing, so its file would have the same name.
            menu.getSlot(4).putStack(CardsTests.stick(b, STICK, 8, false, "Saw", List.of(), PLANKS, 2));
        });
        h.runAfterDelay(10, () -> {
            b.check(r.shown(0) == MemoryReader.Slot.NEW && r.shown(4) == MemoryReader.Slot.NEW && r.shown(1) == MemoryReader.Slot.EMPTY, "the lights are wrong before the installation");
            b.check(RecipeFiles.of(b.network(c)).isEmpty(), "it installed without being asked");
            press(b, MemoryReaderMenu.INSTALL, buf -> {});
            b.check(lit(h, B), "the reading bar is dark");
        });
        h.runAfterDelay(20, () -> {
            b.check(names(b, c).equals(List.of("stick.rci", "stick_2.rci")), "files " + names(b, c));
            b.check(r.shown(0) == MemoryReader.Slot.INSTALLED && r.shown(4) == MemoryReader.Slot.INSTALLED, "the lights do not say installed");
            b.check(!r.sticks().getStackInSlot(0).isEmpty() && !r.sticks().getStackInSlot(4).isEmpty(), "a stick is gone");
            press(b, MemoryReaderMenu.INSTALL, buf -> {});
            b.same(names(b, c).size(), 2, "files after a second press");
            press(b, MemoryReaderMenu.REMOVE, buf -> buf.writeUtf("stick_2.rci"));
            b.check(names(b, c).equals(List.of("stick.rci")), "files after removing one: " + names(b, c));
        });
        h.runAfterDelay(100, () -> {
            b.check(r.shown(4) == MemoryReader.Slot.NEW, "the light of a recipe that was removed says " + r.shown(4));
            b.check(!lit(h, B), "the reading bar stays lit");
            b.player.openContainer = b.player.inventoryContainer;
            h.succeed();
        });
    }
    private static List<String> names(Bench b, Computer c) { return RecipeFiles.of(b.network(c)).stream().map(RecipeFiles.File::name).toList(); }

    private static void memoryReaderSaysNoRoom(GameTestHelper h) {
        Bench b = new Bench(h);
        computer(b);
        MemoryReader r = reader(b);
        r.sticks().setInventorySlotContents(2, sticks(b));
        h.runAfterDelay(5, () -> {
            b.same(r.install(), 0, "recipes installed without a drive");
            b.check(r.shown(2) == MemoryReader.Slot.NO_ROOM, "the light says " + r.shown(2));
            b.check(!r.sticks().getStackInSlot(2).isEmpty(), "the stick is gone");
            h.succeed();
        });
    }

    /** Sticks that lay in a fabricator before there were memory readers. */
    private static void oldFabricatorSticksMoveToDrives(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        Fabricator f = fabricator(b, B);
        ItemStack slabs = CardsTests.stick(b, "minecraft:oak_slab", 6, true, "", List.of(), PLANKS, 3);
        f.oldStick(0, sticks(b));
        f.oldStick(7, slabs);
        h.runAfterDelay(60, () -> {
            Network n = b.network(c);
            b.check(names(b, c).equals(List.of("stick.rci", "wooden_slab.rci")), "files " + names(b, c));
            b.same(n.count(b.key(sticks(b))) + n.count(b.key(slabs)), 2, "sticks in storage");
            h.destroyBlock(B);
            h.assertItemEntityNotPresent(sticks(b).getItem());
            h.succeed();
        });
    }

    /** A basic chip takes 200 ticks and 4000 FE. Two speed modules halve the first, two efficiency modules bring the second to 2250. */
    private static void modulesSaveTimeAndEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = (Lithography) b.machine("lithography", A, EnumFacing.NORTH);
        m.setInventorySlotContents(Lithography.WAFER, Bench.stack("wafer", 1));
        m.setInventorySlotContents(Lithography.EXTRA, Stacks.of(Items.REDSTONE));
        m.setInventorySlotContents(Lithography.MASK, Bench.stack("mask_basic", 1));
        for (int i = 0; i < Upgrades.SLOTS; i++) m.upgrades().setInventorySlotContents(i, Bench.stack(i < 2 ? "speed_module" : "efficiency_module", 1));
        b.energy(A, 10_000);
        h.runAfterDelay(90, () -> b.check(m.getStackInSlot(Lithography.OUTPUT).isEmpty(), "done sooner than two speed modules allow"));
        h.runAfterDelay(115, () -> {
            b.same(m.getStackInSlot(Lithography.OUTPUT).getCount(), 1, "chips after half the usual time");
            long used = 10_000 - ((Faces.Energy) m).energyAt(null).stored();
            b.check(used >= 2_249 && used <= 2_251, "the chip cost " + used + " FE");
            h.succeed();
        });
    }

    private static void modulesDropWithTheMachine(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = (Lithography) b.machine("lithography", A, EnumFacing.NORTH);
        m.upgrades().setInventorySlotContents(0, Bench.stack("speed_module", 1));
        m.upgrades().setInventorySlotContents(3, Bench.stack("efficiency_module", 1));
        b.check(!m.upgrades().isItemValidForSlot(0, Stacks.of(Items.DIRT)), "a module slot takes dirt");
        h.destroyBlock(A);
        h.runAfterDelay(5, () -> {
            h.assertItemEntityPresent(Bench.stack("speed_module", 1).getItem());
            h.assertItemEntityPresent(Bench.stack("efficiency_module", 1).getItem());
            h.succeed();
        });
    }
}

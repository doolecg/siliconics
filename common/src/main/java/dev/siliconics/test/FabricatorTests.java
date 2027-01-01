package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.Packets;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.core.ResKey;
import dev.siliconics.automation.FabricatorMenu;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.automation.MemoryReaderMenu;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.block.Upgrades;
import dev.siliconics.computer.Computer;
import dev.siliconics.making.Lithography;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Fabricators, memory readers and the modules in machines. */
final class FabricatorTests {
    private FabricatorTests() {}

    static void register() {
        SharedGameTests.add("fabricatorWorksInItsTime", 300, FabricatorTests::fabricatorWorksInItsTime);
        SharedGameTests.add("fabricatorsShareAnOrder", 200, FabricatorTests::fabricatorsShareAnOrder);
        SharedGameTests.add("fabricatorMakesFromItsStick", 200, FabricatorTests::fabricatorMakesFromItsStick);
        SharedGameTests.add("twoPlayersStartOneOrder", 200, FabricatorTests::twoPlayersStartOneOrder);
        SharedGameTests.add("orderNeedsTheRightWhenItStarts", 60, FabricatorTests::orderNeedsTheRightWhenItStarts);
        SharedGameTests.add("orderOutlivesTheOldestMachine", 200, FabricatorTests::orderOutlivesTheOldestMachine);
        SharedGameTests.add("orderOfALastMachineGoesBack", 60, FabricatorTests::orderOfALastMachineGoesBack);
        SharedGameTests.add("orderWithoutDriveDrops", 60, FabricatorTests::orderWithoutDriveDrops);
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
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        return c;
    }
    private static Fabricator fabricator(Bench b, BlockPos at) {
        Fabricator f = (Fabricator) b.machine("fabricator", at, Direction.NORTH);
        b.fine(b.cable(A, at.equals(B) ? Direction.EAST : Direction.SOUTH, at, Direction.WEST));
        return f;
    }
    private static MemoryReader reader(Bench b) {
        MemoryReader r = (MemoryReader) b.machine("memory_reader", B, Direction.NORTH);
        b.fine(b.cable(A, Direction.EAST, B, Direction.WEST));
        return r;
    }
    /** Four sticks from two planks. */
    private static ItemStack sticks(Bench b) { return CardsTests.stick(b, STICK, 4, true, "", List.of(), PLANKS, 2); }
    private static void install(Bench b, Network n) { b.check(RecipeFiles.install(n, b.h.getLevel().registryAccess(), sticks(b)), "the recipe was not installed"); }
    private static boolean lit(GameTestHelper h, BlockPos at) { return h.getBlockState(at).getValue(BlockStateProperties.LIT); }
    private static void modules(Upgrades upgrades, String module) { for (int i = 0; i < Upgrades.SLOTS; i++) upgrades.setItem(i, Bench.stack(module, 1)); }

    private static <M extends AbstractContainerMenu> M open(Bench b, BlockEntity be, Class<M> type) {
        b.player.setPos(Vec3.atCenterOf(be.getBlockPos()));
        b.player.containerMenu = ((MenuProvider) be).createMenu(1, b.player.getInventory(), b.player);
        return type.cast(b.player.containerMenu);
    }
    private static void press(Bench b, int action, Consumer<RegistryFriendlyByteBuf> more) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(b.h.getLevel().registryAccess(), buf -> {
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
            b.check(f.making().is(Items.STICK), "it shows " + f.making() + " on its bed");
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
            b.check(!menu.getSlot(0).mayPlace(CardsTests.stick(b, "minecraft:charcoal", 1, false, "Furnace", List.of(), "minecraft:oak_log", 1)), "the slot takes a recipe for a machine");
            b.check(menu.getSlot(0).mayPlace(sticks(b)), "the slot refuses a crafting recipe");
            menu.getSlot(0).set(sticks(b));
            for (var cue : List.of(Sounds.BOOP, Sounds.BEEP, Sounds.CHIME)) b.listen(cue, b.player.blockPosition(), orders.computeIfAbsent(cue, k -> new ArrayList<>()));
            press(b, FabricatorMenu.AMOUNT, buf -> buf.writeVarLong(8));
            press(b, FabricatorMenu.START, buf -> {});
        });
        h.runAfterDelay(15, () -> {
            FabricatorMenu menu = (FabricatorMenu) b.player.containerMenu;
            menu.broadcastChanges();
            b.check(menu.order == FabricatorMenu.Order.MISSING, "an order without enough planks is " + menu.order);
            b.same(menu.missing.size(), 1, "kinds missing");
            b.check(menu.missing.get(0).key().equals(b.key(PLANKS)) && menu.missing.get(0).amount() == 1, "missing " + menu.missing);
            b.check(b.network(c).jobs().jobs().isEmpty(), "it began an order it cannot finish");
            b.check(orders.get(Sounds.BOOP).size() == 1 && orders.get(Sounds.BEEP).isEmpty(), "a refused order did not boop");
            press(b, FabricatorMenu.AMOUNT, buf -> buf.writeVarLong(4));
            press(b, FabricatorMenu.START, buf -> {});
        });
        h.runAfterDelay(20, () -> b.player.containerMenu.broadcastChanges());
        h.runAfterDelay(50, () -> {
            Network n = b.network(c);
            b.same(n.count(b.key(STICK)), 4, "sticks made from its own stick");
            b.same(n.count(b.key(PLANKS)), 1, "planks left");
            b.check(RecipeFiles.of(n).isEmpty(), "the recipe went on the drives");
            b.check(orders.get(Sounds.BEEP).size() == 1 && orders.get(Sounds.BOOP).size() == 1, "an accepted order did not beep");
            b.check(orders.get(Sounds.CHIME).size() == 1, "a finished order did not chime");
            b.check(f.stick().getItem(0).is(sticks(b).getItem()), "the stick is gone");
            b.player.containerMenu = b.player.inventoryMenu;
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
            b.networks().setAccess(c.id(), b.networks().access(c.id()).withPlayer(other.player.getUUID(), java.util.Set.of(dev.siliconics.core.security.Right.values())));
            FabricatorMenu first = open(b, f, FabricatorMenu.class), second = open(other, f, FabricatorMenu.class);
            first.getSlot(0).set(sticks(b));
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
                first.broadcastChanges();
                second.broadcastChanges();
                b.check(first.order == FabricatorMenu.Order.NONE && second.order == FabricatorMenu.Order.NONE, "the orders are " + first.order + " and " + second.order);
            });
        });
        h.runAfterDelay(80, () -> {
            Network n = b.network(c);
            b.same(n.count(b.key(STICK)), 4, "sticks of one order");
            b.same(n.count(b.key(PLANKS)), 14, "planks left after one order");
            b.player.containerMenu = b.player.inventoryMenu;
            other.player.containerMenu = other.player.inventoryMenu;
            h.succeed();
        });
    }

    /** The right to craft may go while the plan of an order is worked out. */
    private static void orderNeedsTheRightWhenItStarts(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Computer c = computer(b, "ssd");
        Fabricator f = fabricator(b, B);
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            n.insert(null, 0, b.key(PLANKS), 16, true);
            java.util.function.Consumer<java.util.Set<dev.siliconics.core.security.Right>> rights = set -> b.networks().setAccess(f.device().id(), b.networks().access(f.device().id()).withPlayer(other.player.getUUID(), set));
            rights.accept(java.util.Set.of(dev.siliconics.core.security.Right.values()));
            FabricatorMenu menu = open(other, f, FabricatorMenu.class);
            menu.getSlot(0).set(sticks(b));
            for (int i = 0; i < 50 && menu.order != FabricatorMenu.Order.PLANNING; i++) {
                press(other, FabricatorMenu.STOP, buf -> {});
                press(other, FabricatorMenu.START, buf -> {});
            }
            b.check(menu.order == FabricatorMenu.Order.PLANNING, "the order never had to wait for its plan");
            rights.accept(java.util.Set.of(dev.siliconics.core.security.Right.VIEW));
            h.runAfterDelay(10, () -> {
                menu.broadcastChanges();
                // The network was built again when the rights changed.
                Network now = b.network(c);
                b.check(now.jobs().jobs().isEmpty() && menu.order == FabricatorMenu.Order.NONE, "the order is " + menu.order + " with " + now.jobs().jobs().size() + " jobs");
                b.same(now.count(b.key(PLANKS)), 16, "planks");
                b.check(menu.stillValid(other.player), "the screen closed for someone who may look");
                rights.accept(java.util.Set.of());
                b.check(!menu.stillValid(other.player), "the screen stays open without the right to look");
                other.player.containerMenu = other.player.inventoryMenu;
                h.succeed();
            });
        });
    }

    /** Orders belong to the oldest machine of a network. When it is broken the rest of the network carries on with them. */
    private static void orderOutlivesTheOldestMachine(GameTestHelper h) {
        BlockPos second = new BlockPos(5, 1, 14);
        Bench b = new Bench(h);
        computer(b);
        Computer c = b.computer(second, "ssd");
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        b.fine(b.cable(A, Direction.SOUTH, second, Direction.NORTH));
        b.machine("fabricator", C, Direction.NORTH);
        b.fine(b.cable(second, Direction.EAST, C, Direction.WEST));
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            install(b, n);
            n.insert(null, 0, b.key(PLANKS), 16, true);
            h.runAfterDelay(5, () -> CardsTests.start(b, b.network(c), b.key(STICK), 8));
        });
        h.runAfterDelay(20, () -> {
            b.same(b.network(c).count(b.key(PLANKS)), 12, "planks left while the order runs");
            h.destroyBlock(A);
        });
        h.runAfterDelay(170, () -> {
            b.same(b.network(c).count(b.key(STICK)), 8, "sticks");
            b.same(b.network(c).count(b.key(PLANKS)), 12, "planks");
            h.succeed();
        });
    }

    /** With no machine left to carry on, what an order held goes back on the drives. */
    private static void orderOfALastMachineGoesBack(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        fabricator(b, B);
        h.runAfterDelay(5, () -> {
            install(b, b.network(c));
            b.network(c).insert(null, 0, b.key(PLANKS), 16, true);
            h.runAfterDelay(5, () -> CardsTests.start(b, b.network(c), b.key(STICK), 8));
        });
        h.runAfterDelay(20, () -> {
            ItemStack drive = c.getItem(Computer.SATA).copy();
            h.destroyBlock(B);
            h.destroyBlock(A);
            Computer next = b.computer(C);
            next.setItem(Computer.SATA, drive);
            h.runAfterDelay(10, () -> {
                b.same(b.network(next).count(b.key(PLANKS)), 16, "planks on the drive");
                h.succeed();
            });
        });
    }

    private static void orderWithoutDriveDrops(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = computer(b, "ssd");
        fabricator(b, B);
        h.runAfterDelay(5, () -> {
            install(b, b.network(c));
            b.network(c).insert(null, 0, b.key(PLANKS), 16, true);
            h.runAfterDelay(5, () -> CardsTests.start(b, b.network(c), b.key(STICK), 8));
        });
        h.runAfterDelay(20, () -> {
            c.setItem(Computer.SATA, ItemStack.EMPTY);
            h.runAfterDelay(5, () -> {
                h.destroyBlock(B);
                h.destroyBlock(A);
                int planks = 0, sticks = 0;
                for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(A)).inflate(8))) {
                    ResKey key = Keys.in(h.getLevel().registryAccess()).of(e.getItem());
                    if (b.key(PLANKS).equals(key)) planks += e.getItem().getCount();
                    if (b.key(STICK).equals(key)) sticks += e.getItem().getCount();
                }
                // Some of the sticks may have been made by now.
                b.same(planks * 2 + sticks, 8, "sticks on the ground, with those that the planks would make");
                h.succeed();
            });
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
            b.check(!menu.getSlot(0).mayPlace(Bench.stack("recipe_stick", 1)), "the reader takes a blank stick");
            menu.getSlot(0).set(sticks(b));
            // Another recipe for the same thing, so its file would have the same name.
            menu.getSlot(4).set(CardsTests.stick(b, STICK, 8, false, "Saw", List.of(), PLANKS, 2));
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
            b.check(!r.sticks().getItem(0).isEmpty() && !r.sticks().getItem(4).isEmpty(), "a stick is gone");
            press(b, MemoryReaderMenu.INSTALL, buf -> {});
            b.same(names(b, c).size(), 2, "files after a second press");
            press(b, MemoryReaderMenu.REMOVE, buf -> buf.writeUtf("stick_2.rci"));
            b.check(names(b, c).equals(List.of("stick.rci")), "files after removing one: " + names(b, c));
        });
        h.runAfterDelay(100, () -> {
            b.check(r.shown(4) == MemoryReader.Slot.NEW, "the light of a recipe that was removed says " + r.shown(4));
            b.check(!lit(h, B), "the reading bar stays lit");
            b.player.containerMenu = b.player.inventoryMenu;
            h.succeed();
        });
    }
    private static List<String> names(Bench b, Computer c) { return RecipeFiles.of(b.network(c)).stream().map(RecipeFiles.File::name).toList(); }

    private static void memoryReaderSaysNoRoom(GameTestHelper h) {
        Bench b = new Bench(h);
        computer(b);
        MemoryReader r = reader(b);
        r.sticks().setItem(2, sticks(b));
        h.runAfterDelay(5, () -> {
            b.same(r.install(), 0, "recipes installed without a drive");
            b.check(r.shown(2) == MemoryReader.Slot.NO_ROOM, "the light says " + r.shown(2));
            b.check(!r.sticks().getItem(2).isEmpty(), "the stick is gone");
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
            b.check(names(b, c).equals(List.of("oak_slab.rci", "stick.rci")), "files " + names(b, c));
            b.same(n.count(b.key(sticks(b))) + n.count(b.key(slabs)), 2, "sticks in storage");
            h.destroyBlock(B);
            TestCalls.assertItemEntityNotPresent(h, sticks(b).getItem());
            h.succeed();
        });
    }

    /** A basic chip takes 200 ticks and 4000 FE. Two speed modules halve the first, two efficiency modules bring the second to 2250. */
    private static void modulesSaveTimeAndEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = (Lithography) b.machine("lithography", A, Direction.NORTH);
        m.setItem(Lithography.WAFER, Bench.stack("wafer", 1));
        m.setItem(Lithography.EXTRA, new ItemStack(Items.REDSTONE));
        m.setItem(Lithography.MASK, Bench.stack("mask_basic", 1));
        for (int i = 0; i < Upgrades.SLOTS; i++) m.upgrades().setItem(i, Bench.stack(i < 2 ? "speed_module" : "efficiency_module", 1));
        b.energy(A, 10_000);
        h.runAfterDelay(90, () -> b.check(m.getItem(Lithography.OUTPUT).isEmpty(), "done sooner than two speed modules allow"));
        h.runAfterDelay(115, () -> {
            b.same(m.getItem(Lithography.OUTPUT).getCount(), 1, "chips after half the usual time");
            long used = 10_000 - ((Faces.Energy) m).energyAt(null).stored();
            b.check(used >= 2_249 && used <= 2_251, "the chip cost " + used + " FE");
            h.succeed();
        });
    }

    private static void modulesDropWithTheMachine(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = (Lithography) b.machine("lithography", A, Direction.NORTH);
        m.upgrades().setItem(0, Bench.stack("speed_module", 1));
        m.upgrades().setItem(3, Bench.stack("efficiency_module", 1));
        b.check(!m.upgrades().canPlaceItem(0, new ItemStack(Items.DIRT)), "a module slot takes dirt");
        h.destroyBlock(A);
        h.runAfterDelay(5, () -> {
            TestCalls.assertItemEntityPresent(h, Bench.stack("speed_module", 1).getItem());
            TestCalls.assertItemEntityPresent(h, Bench.stack("efficiency_module", 1).getItem());
            h.succeed();
        });
    }
}

package dev.siliconics.test;

import dev.siliconics.automation.Automation;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.MachineSetup;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.automation.StorageInterface;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** A main network on the left and a small one on the right, with a storage interface between them. */
final class StorageInterfaceTests {
    private static final BlockPos MAIN = new BlockPos(4, 1, 10), AT = new BlockPos(9, 1, 10), SMALL = new BlockPos(14, 1, 10);
    private static final ResKey WATER = ResKey.fluid("minecraft:water");
    private static final String[] FAST = {"stack_module", "stack_module", "stack_module", "stack_module"};

    private StorageInterfaceTests() {}

    static void register() {
        SharedGameTests.add("storageInterfaceExportsAndImports", 200, StorageInterfaceTests::exportsAndImports);
        SharedGameTests.add("storageInterfaceStocks", 200, StorageInterfaceTests::stocks);
        SharedGameTests.add("storageInterfaceIsStorage", 200, StorageInterfaceTests::isStorage);
        SharedGameTests.add("storageInterfaceServesHoppers", 200, StorageInterfaceTests::hoppers);
        SharedGameTests.add("storageInterfaceTakesWholeRecipes", 200, StorageInterfaceTests::wholeRecipes);
        SharedGameTests.add("storageInterfaceNeedsNoComputer", 200, StorageInterfaceTests::noComputer);
        SharedGameTests.add("accessPlateTakesWholeRecipes", 200, StorageInterfaceTests::plateToPlate);
        SharedGameTests.add("storageInterfaceTakesAllOrNothing", 200, StorageInterfaceTests::allOrNothing);
        SharedGameTests.add("storageInterfaceFillsUp", 200, StorageInterfaceTests::fillsUp);
        SharedGameTests.add("storageInterfaceNeedsItsNetwork", 400, StorageInterfaceTests::needsItsNetwork);
        SharedGameTests.add("storageInterfaceBreaksClean", 200, StorageInterfaceTests::breaksClean);
        SharedGameTests.add("storageInterfaceUnloads", 300, StorageInterfaceTests::unloads);
        SharedGameTests.add("storageInterfaceAsksForRights", 400, StorageInterfaceTests::rights);
        SharedGameTests.add("storageInterfaceOfOwnNetwork", 200, StorageInterfaceTests::ownNetwork);
        SharedGameTests.add("storageInterfaceTwoWaysCountOnce", 200, StorageInterfaceTests::twoWays);
        SharedGameTests.add("storageInterfacesFaceEachOther", 400, StorageInterfaceTests::faceEachOther);
        SharedGameTests.add("storageInterfacesInARing", 400, StorageInterfaceTests::ring);
    }

    /** @param cable the side with the cable of the network behind it */
    static StorageInterface place(Bench b, BlockPos at, Direction cable) { return place(b, at, cable, b.player.getUUID()); }
    private static StorageInterface place(Bench b, BlockPos at, Direction cable, UUID owner) {
        BlockState s = Automation.STORAGE_INTERFACE.get().defaultBlockState().setValue(StorageInterface.InterfaceBlock.CABLE, cable);
        b.h.setBlock(at, s);
        s.getBlock().setPlacedBy(b.h.getLevel(), b.h.absolutePos(at), s, b.player, ItemStack.EMPTY);
        StorageInterface made = b.entity(at, StorageInterface.class);
        made.owner(owner);
        b.networks().attach(made);
        return made;
    }

    private record Rig(Bench b, Computer main, Computer small, PortPlate plate) {
        Network from() { return b.network(main); }
        Network into() { return b.network(small); }
        ResKey stone() { return b.key("minecraft:stone"); }
        void store(Network n, ResKey key, long amount) { b.same(n.insert(null, 0, key, amount, true), amount, key + " stored"); }
        void cards(CardSettings s) {
            for (int i = 0; i < 4; i++) plate.cards().setItem(i, ItemStack.EMPTY);
            CardsTests.fit(b, plate, CardsTests.card("item_card", s, FAST));
            CardsTests.fit(b, plate, CardsTests.card("fluid_card", s, FAST));
        }
        /** How much there is in the two networks, each asked for its own. */
        void hold(ResKey key, long inMain, long inSmall, String when) {
            b.same(from().ownCount(key), inMain, key + " in the main network " + when);
            b.same(into().ownCount(key), inSmall, key + " in the small network " + when);
        }
    }
    private static Rig rig(GameTestHelper h) { return rig(h, null); }
    /** @param other who placed the block, or null for the player who placed the rest */
    private static Rig rig(GameTestHelper h, @Nullable UUID other) {
        Bench b = new Bench(h);
        Computer main = b.computer(MAIN, "ssd"), small = b.computer(SMALL, "ssd");
        StorageInterface made = place(b, AT, Direction.EAST, other == null ? b.player.getUUID() : other);
        // Else the player may not lay a cable to what a stranger placed.
        if (other != null) b.networks().setAccess(made.device().id(), Access.ownedBy(b.player.getUUID()));
        b.fine(b.cable(AT, Direction.EAST, SMALL, Direction.WEST));
        b.fine(b.cable(MAIN, Direction.EAST, AT, Direction.WEST));
        h.onEachTick(() -> {
            if (!h.getBlockState(MAIN).isAir()) b.energy(MAIN);
            b.energy(SMALL);
        });
        return new Rig(b, main, small, CardsTests.plate(b, AT, Direction.WEST));
    }

    private static void exportsAndImports(GameTestHelper h) {
        Rig r = rig(h);
        h.runAfterDelay(8, () -> {
            r.b.check(r.from() != r.into(), "the two networks are one");
            r.store(r.from(), r.stone(), 300);
            r.store(r.from(), WATER, 20_000);
            r.cards(CardsTests.mode(Mode.EXPORT));
        });
        h.runAfterDelay(80, () -> {
            r.hold(r.stone(), 0, 300, "after the export");
            r.hold(WATER, 0, 20_000, "after the export");
            r.cards(CardsTests.mode(Mode.IMPORT));
        });
        h.runAfterDelay(150, () -> {
            r.hold(r.stone(), 300, 0, "after the import");
            r.hold(WATER, 20_000, 0, "after the import");
            h.succeed();
        });
    }

    /** More than a stack is there, which a view by slots would not show. */
    private static void stocks(GameTestHelper h) {
        Rig r = rig(h);
        h.runAfterDelay(8, () -> {
            r.store(r.from(), r.stone(), 500);
            r.store(r.from(), WATER, 5_000);
            r.store(r.into(), WATER, 2_000);
            r.cards(CardsTests.mode(Mode.STOCK).withFilter(List.of(r.stone(), WATER)).withAmount(200));
        });
        h.runAfterDelay(120, () -> {
            r.hold(r.stone(), 300, 200, "with 200 to stock");
            r.hold(WATER, 6_800, 200, "with 200 to stock");
            h.succeed();
        });
    }

    private static void isStorage(GameTestHelper h) {
        Rig r = rig(h);
        h.runAfterDelay(8, () -> {
            r.store(r.into(), r.stone(), 500);
            r.store(r.into(), WATER, 9_000);
            r.cards(CardsTests.mode(Mode.STORE));
        });
        h.runAfterDelay(20, () -> {
            r.b.same(r.from().count(r.stone()), 500, "stone seen from the main network");
            r.b.same(r.from().count(WATER), 9_000, "water seen from the main network");
            r.hold(r.stone(), 0, 500, "while it is stored");
            r.b.same(r.from().extract(null, 0, r.stone(), 450, true), 450, "stone taken through the main network");
            r.b.same(r.from().count(r.stone()), 50, "stone left for the main network");
            r.b.same(r.into().count(r.stone()), 50, "stone left in the small network");
            // The small network uses some of it without the main one.
            r.b.same(r.into().extract(null, 0, WATER, 4_000, true), 4_000, "water taken from the small network");
            r.b.same(r.from().extract(null, 0, WATER, 9_000, false), 5_000, "water promised");
        });
        h.runAfterDelay(150, () -> {
            r.b.same(r.from().count(WATER), 5_000, "water seen after it was looked at again");
            r.b.same(r.into().count(r.stone()), 50, "stone");
            h.succeed();
        });
    }

    private static void hoppers(GameTestHelper h) {
        Rig r = rig(h);
        BlockPos into = AT.above();
        h.setBlock(into, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        CardsTests.chest(h, into).setItem(0, new ItemStack(Items.STONE, 5));
        h.runAfterDelay(80, () -> {
            r.hold(r.stone(), 0, 5, "from a hopper");
            StorageInterface at = r.b.entity(AT, StorageInterface.class);
            r.b.check(at.accessAt(Direction.EAST, false) == null && at.accessAt(Direction.NORTH, true) != null, "the side with the cable serves pipes, or another does not");
            var fluids = at.accessAt(Direction.UP, true);
            r.b.same(fluids.can(WATER, 3_000, true), 3_000, "water a pipe may put in");
            fluids.hold(WATER, 3_000, true);
            fluids.move(WATER, 3_000, true);
            r.b.same(fluids.stored(WATER), 3_000, "water a pipe sees");
            r.hold(WATER, 0, 3_000, "from a pipe");
            h.succeed();
        });
    }

    private static final int COBBLE = 300, BUCKETS = 50_000;
    private static CardSettings machine(MachineSetup.Blocking blocking) {
        List<MachineSetup.Use> sides = Arrays.stream(Direction.values()).map(d -> d == Direction.WEST ? MachineSetup.Use.IN : MachineSetup.Use.OFF).toList();
        return CardSettings.DEFAULT.withMachine(new MachineSetup(sides, true, MachineSetup.Pull.NEVER, blocking));
    }
    private static void order(Rig r, MachineSetup.Blocking blocking, int runs) { order(r.b, r.from(), r.plate, blocking, runs); }
    private static void order(Bench b, Network from, PortPlate plate, MachineSetup.Blocking blocking, int runs) {
        ResKey stone = b.key("minecraft:stone");
        ItemStack card = CardsTests.card("machine_card", machine(blocking));
        CardItem.setSticks(card, List.of(RecipeStick.write(new Recipe("mud", new ResAmount(b.key("minecraft:mud"), 1),
                List.of(new Ingredient(List.of(stone), COBBLE), new Ingredient(List.of(WATER), BUCKETS)), List.of(), "Mud", false))));
        CardsTests.fit(b, plate, card);
        b.same(from.insert(null, 0, stone, (long) COBBLE * runs, true), (long) COBBLE * runs, "stone stored");
        b.same(from.insert(null, 0, WATER, (long) BUCKETS * runs, true), (long) BUCKETS * runs, "water stored");
    }

    /** Far more than a card moves in a run goes in at once, and the next set waits for the first to be used. */
    private static void wholeRecipes(GameTestHelper h) {
        Rig r = rig(h);
        h.runAfterDelay(8, () -> order(r, MachineSetup.Blocking.INGREDIENTS, 2));
        h.runAfterDelay(20, () -> CardsTests.start(r.b, r.from(), r.b.key("minecraft:mud"), 2));
        h.runAfterDelay(60, () -> {
            r.hold(r.stone(), 0, COBBLE, "after the first set");
            r.hold(WATER, 0, BUCKETS, "after the first set");
            r.into().extract(null, 0, r.stone(), COBBLE, true);
        });
        h.runAfterDelay(90, () -> {
            r.hold(r.stone(), 0, 0, "while the water is still there");
            r.into().extract(null, 0, WATER, BUCKETS, true);
        });
        h.runAfterDelay(130, () -> {
            r.hold(r.stone(), 0, COBBLE, "after the second set");
            r.hold(WATER, 0, BUCKETS, "after the second set");
            h.succeed();
        });
    }

    /** The small network is a cable, a chest and a tank, with no computer, no switch and no power. */
    private static void noComputer(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer main = b.computer(MAIN, "ssd");
        StorageInterface at = place(b, AT, Direction.EAST);
        h.setBlock(SMALL, Blocks.CHEST);
        b.fine(b.cable(AT, Direction.EAST, SMALL, Direction.WEST));
        BlockPos tank = new BlockPos(12, 1, 14);
        b.machine("fluid_tank", tank, Direction.NORTH);
        b.fine(joined(b, tank, Direction.NORTH, new BlockPos(12, 1, 10)));
        b.fine(b.cable(MAIN, Direction.EAST, AT, Direction.WEST));
        CardsTests.fit(b, CardsTests.plate(b, SMALL, Direction.WEST), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        h.onEachTick(() -> b.energy(MAIN));
        twoSets(b, main, CardsTests.plate(b, AT, Direction.WEST), () -> b.network(at.device()));
    }

    /** The same through two plates, face to face, without the block. The Access cards have no modules, so on their own they would pass one item at a time. */
    private static void plateToPlate(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos pc = new BlockPos(8, 1, 5), chest = pc.east(), from = pc.south(5), into = from.east();
        Computer main = b.computer(pc, "ssd");
        h.setBlock(chest, Blocks.CHEST);
        h.setBlock(from.south(5), Blocks.CHEST);
        b.machine("fluid_tank", into.south(5), Direction.NORTH);
        past(b, pc, from, from.south(5));
        past(b, chest, into, into.south(5));
        CardsTests.fit(b, CardsTests.plate(b, chest, Direction.SOUTH), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        PortPlate in = gate(b, into, Direction.WEST), out = gate(b, from, Direction.EAST);
        CardsTests.fit(b, in, CardsTests.card("item_card", CardsTests.mode(Mode.ACCESS)));
        CardsTests.fit(b, in, CardsTests.card("fluid_card", CardsTests.mode(Mode.ACCESS)));
        // The plate has looked at the other side before it gets the machine card, which then has to see it anew.
        CardsTests.fit(b, out, CardsTests.card("fluid_card", CardsTests.mode(Mode.STORE)));
        h.runAfterDelay(6, () -> out.cards().setItem(0, ItemStack.EMPTY));
        h.onEachTick(() -> b.energy(pc));
        twoSets(b, main, out, () -> b.network(in.device()));
    }
    /** Straight past the place of the plate, as cables otherwise bend where it suits them. */
    private static void past(Bench b, BlockPos from, BlockPos plate, BlockPos to) {
        List<LayState.Point> way = new ArrayList<>(List.of(b.point(from, Direction.SOUTH)));
        for (int z = -2; z <= 1; z++) way.add(new LayState.Point(b.h.absolutePos(plate.south(z)), Optional.empty(), 0));
        way.add(b.point(to, Direction.NORTH));
        b.fine(Laying.lay(b.player, CableType.CAT5E, -1, new LayState(b.h.getLevel().dimension(), way)));
    }
    private static PortPlate gate(Bench b, BlockPos at, Direction side) {
        b.fine(Laying.place(b.player, b.h.absolutePos(at), side, PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
        return (PortPlate) b.bundle(at).part(Side.ALL[side.ordinal()]);
    }

    /** Orders two sets of more than a stack. Each goes in whole, and the second only once the first is used. */
    private static void twoSets(Bench b, Computer main, PortPlate plate, Supplier<Network> small) {
        GameTestHelper h = b.h;
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(8, () -> {
            b.check(b.network(main) != small.get(), "the two networks are one");
            order(b, b.network(main), plate, MachineSetup.Blocking.INGREDIENTS, 2);
        });
        h.runAfterDelay(20, () -> CardsTests.start(b, b.network(main), b.key("minecraft:mud"), 2));
        for (int t = 21; t < 150; t++) h.runAfterDelay(t, () -> {
            long in = small.get().count(stone);
            b.check(in == 0 || in == COBBLE, in + " stone went in");
            b.same(small.get().count(WATER), in / COBBLE * BUCKETS, "water beside " + in + " stone");
        });
        for (int set = 1; set <= 2; set++) {
            int left = 2 - set;
            h.runAfterDelay(30 + 60 * set, () -> {
                b.same(small.get().count(stone), COBBLE, "stone that went in, with " + left + " sets to come");
                small.get().extract(null, 0, stone, COBBLE, true);
                small.get().extract(null, 0, WATER, BUCKETS, true);
            });
        }
        h.runAfterDelay(170, () -> {
            b.same(small.get().count(stone) + b.network(main).count(stone), 0, "stone after both sets");
            b.same(small.get().count(WATER) + b.network(main).count(WATER), 0, "water after both sets");
            h.succeed();
        });
    }

    /** The drive has room for either ingredient and not for both. */
    private static void allOrNothing(GameTestHelper h) {
        Rig r = rig(h);
        ResKey lava = ResKey.fluid("minecraft:lava");
        h.runAfterDelay(8, () -> order(r, MachineSetup.Blocking.OFF, 1));
        h.runAfterDelay(20, () -> {
            Network n = r.into();
            long filled = n.insert(null, 0, lava, Long.MAX_VALUE / 4, true);
            r.b.check(filled > 0, "the drive takes nothing");
            while (n.insert(null, 0, WATER, BUCKETS, false) < BUCKETS || n.insert(null, 0, r.stone(), COBBLE, false) < COBBLE) r.b.check(n.extract(null, 0, lava, 1, true) == 1, "no room can be made");
            CardsTests.start(r.b, r.from(), r.b.key("minecraft:mud"), 1);
        });
        for (int t = 21; t < 80; t++) h.runAfterDelay(t, () -> {
            r.hold(r.stone(), 0, 0, "while there is no room for both");
            r.hold(WATER, 0, 0, "while there is no room for both");
        });
        h.runAfterDelay(80, () -> r.into().extract(null, 0, lava, 10_000_000, true));
        h.runAfterDelay(120, () -> {
            r.hold(r.stone(), 0, COBBLE, "after room was made");
            r.hold(WATER, 0, BUCKETS, "after room was made");
            h.succeed();
        });
    }

    private static void fillsUp(GameTestHelper h) {
        Rig r = rig(h);
        long[] room = {0};
        h.runAfterDelay(8, () -> {
            Network n = r.into();
            long filled = n.insert(null, 0, r.b.key("minecraft:dirt"), Long.MAX_VALUE / 4, true);
            n.extract(null, 0, r.b.key("minecraft:dirt"), 40, true);
            room[0] = n.insert(null, 0, r.stone(), 1_000, false);
            r.b.check(filled > 0 && room[0] > 0 && room[0] < 100, "room for " + room[0]);
            r.store(r.from(), r.stone(), 100);
            r.cards(CardsTests.mode(Mode.EXPORT));
        });
        h.runAfterDelay(80, () -> {
            r.hold(r.stone(), 100 - room[0], room[0], "when it is full");
            h.succeed();
        });
    }

    /** Off, and without its cable, it takes and gives nothing. */
    private static void needsItsNetwork(GameTestHelper h) {
        Rig r = rig(h);
        h.runAfterDelay(8, () -> {
            r.store(r.from(), r.stone(), 96 * 20);
            r.cards(CardsTests.mode(Mode.EXPORT));
        });
        long[] inMain = {0};
        h.runAfterDelay(30, () -> {
            inMain[0] = r.from().count(r.stone());
            r.b.check(inMain[0] > 0 && inMain[0] < 96 * 20, "it is not in the middle of the move: " + inMain[0]);
            r.small.switched(false);
        });
        h.runAfterDelay(34, () -> inMain[0] = r.from().count(r.stone()));
        h.runAfterDelay(80, () -> {
            r.b.same(r.from().count(r.stone()), inMain[0], "stone while the small network is off");
            r.small.switched(true);
        });
        h.runAfterDelay(145, () -> {
            r.b.same(r.from().count(r.stone()) + r.into().count(r.stone()), 96 * 20, "stone in both");
            r.b.check(r.from().count(r.stone()) < inMain[0], "it does not go on once the network is back");
            StorageInterface at = r.b.entity(AT, StorageInterface.class);
            for (var run : List.copyOf(r.b.networks().graph().runsOf(at.device().id()))) r.b.networks().cut(run.id(), null, null, false);
            inMain[0] = r.from().count(r.stone());
        });
        h.runAfterDelay(200, () -> {
            r.b.same(r.from().count(r.stone()), inMain[0], "stone without a cable");
            r.b.same(r.from().count(r.stone()) + r.into().count(r.stone()), 96 * 20, "stone in both at the end");
            h.succeed();
        });
    }

    private static void breaksClean(GameTestHelper h) {
        Rig r = rig(h);
        h.runAfterDelay(8, () -> {
            r.store(r.from(), r.stone(), 96 * 20);
            r.store(r.into(), WATER, 5_000);
            r.plate.cards().setItem(3, CardsTests.card("fluid_card", CardsTests.mode(Mode.STORE)));
            CardsTests.fit(r.b, r.plate, CardsTests.card("item_card", CardsTests.mode(Mode.EXPORT), FAST));
        });
        h.runAfterDelay(20, () -> r.b.same(r.from().count(WATER), 5_000, "water stored through it"));
        h.runAfterDelay(30, () -> h.getLevel().destroyBlock(h.absolutePos(AT), false));
        h.runAfterDelay(140, () -> {
            r.b.same(r.from().count(r.stone()) + r.into().count(r.stone()), 96 * 20, "stone in both");
            r.b.check(r.into().count(r.stone()) > 0 && r.from().count(r.stone()) > 0, "it was not broken in the middle of the move");
            r.b.same(r.from().count(WATER), 0, "water still seen after it broke");
            r.b.same(r.into().count(WATER), 5_000, "water in the small network");
            h.succeed();
        });
    }

    /** What happens when the chunk of the block goes in the middle of a move, and comes back. */
    private static void unloads(GameTestHelper h) {
        Rig r = rig(h);
        StorageInterface at = r.b.entity(AT, StorageInterface.class);
        h.runAfterDelay(8, () -> {
            r.store(r.from(), r.stone(), 96 * 20);
            r.cards(CardsTests.mode(Mode.EXPORT));
        });
        long[] inMain = {0};
        h.runAfterDelay(30, () -> {
            r.b.networks().detach(at.device());
            inMain[0] = r.from().count(r.stone());
            r.b.check(inMain[0] > 0 && inMain[0] < 96 * 20, "it is not in the middle of the move: " + inMain[0]);
        });
        h.runAfterDelay(80, () -> {
            r.b.same(r.from().count(r.stone()), inMain[0], "stone while the block is away");
            r.b.same(r.from().count(r.stone()) + r.into().count(r.stone()), 96 * 20, "stone in both");
            r.b.networks().attach(at);
        });
        h.runAfterDelay(260, () -> {
            r.hold(r.stone(), 0, 96 * 20, "after the block came back");
            h.succeed();
        });
    }

    /** A network gets out, or puts in, only what whoever placed the block and whoever placed the plate may take or put there. */
    private static void rights(GameTestHelper h) {
        UUID other = UUID.randomUUID();
        Rig r = rig(h, other);
        UUID me = r.b.player.getUUID(), third = UUID.randomUUID();
        Access owned = Access.ownedBy(me);
        // The network is the player's, and somebody else placed the block and the plate.
        r.plate.cable.owner(other);
        h.runAfterDelay(8, () -> {
            r.store(r.from(), r.stone(), 100);
            r.store(r.into(), r.stone(), 100);
            r.b.networks().setAccess(r.small.id(), owned.withPlayer(other, Set.of(Right.VIEW, Right.REWIRE, Right.INSERT)));
            r.cards(CardsTests.mode(Mode.IMPORT));
        });
        h.runAfterDelay(50, () -> {
            r.hold(r.stone(), 100, 100, "after an import without the right to take");
            r.cards(CardsTests.mode(Mode.STORE));
        });
        h.runAfterDelay(80, () -> {
            r.b.same(r.from().count(r.stone()), 100, "stone seen without the right to take");
            r.cards(CardsTests.mode(Mode.EXPORT));
        });
        h.runAfterDelay(130, () -> {
            r.hold(r.stone(), 0, 200, "after an export with the right to put in");
            r.b.networks().setAccess(r.small.id(), owned.withPlayer(other, Set.of(Right.VIEW, Right.REWIRE, Right.TAKE)));
            r.store(r.from(), r.stone(), 50);
        });
        h.runAfterDelay(180, () -> {
            r.hold(r.stone(), 50, 200, "after an export without the right to put in");
            // Now the block may take, and the plate belongs to somebody who may not.
            r.plate.cable.owner(third);
            r.cards(CardsTests.mode(Mode.IMPORT));
        });
        h.runAfterDelay(230, () -> {
            r.hold(r.stone(), 50, 200, "after an import by a plate of a stranger");
            r.b.networks().setAccess(r.small.id(), owned.withPlayer(other, Set.of(Right.TAKE)).withPlayer(third, Set.of(Right.TAKE)));
        });
        h.runAfterDelay(290, () -> {
            r.hold(r.stone(), 250, 0, "after an import by a plate with the right");
            h.succeed();
        });
    }

    /** With both ends on one network it shows nothing, or that network would count its things twice. */
    private static void ownNetwork(GameTestHelper h) {
        Rig r = rig(h);
        h.runAfterDelay(12, () -> {
            Bench b = r.b;
            b.fine(joined(b, AT, Direction.NORTH, new BlockPos(12, 1, 10)));
            r.store(r.into(), r.stone(), 64);
            PortPlate plate = CardsTests.plate(b, AT, Direction.NORTH);
            b.check(b.networks().graph().networkId(plate.device().id()) == r.into().id, "the plate is not on the same network");
            CardsTests.fit(b, plate, CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
            CardsTests.fit(b, plate, CardsTests.card("item_card", CardsTests.mode(Mode.EXPORT), FAST));
        });
        h.runAfterDelay(100, () -> {
            r.b.same(r.into().count(r.stone()), 64, "stone");
            h.succeed();
        });
    }

    /** Two blocks on one network, both stored by the other, and a card that would send its things round through them. */
    private static void twoWays(GameTestHelper h) {
        Rig r = rig(h);
        BlockPos second = new BlockPos(9, 1, 14);
        place(r.b, second, Direction.EAST);
        r.b.fine(joined(r.b, second, Direction.EAST, new BlockPos(12, 1, 10)));
        r.b.fine(joined(r.b, second, Direction.WEST, new BlockPos(6, 1, 10)));
        PortPlate other = CardsTests.plate(r.b, second, Direction.WEST);
        h.runAfterDelay(8, () -> {
            r.store(r.into(), r.stone(), 300);
            CardsTests.fit(r.b, r.plate, CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
            CardsTests.fit(r.b, other, CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        });
        h.runAfterDelay(60, () -> {
            r.b.same(r.from().count(r.stone()), 300, "stone seen through two blocks");
            r.plate.cards().setItem(0, CardsTests.card("item_card", CardsTests.mode(Mode.EXPORT), FAST));
        });
        h.runAfterDelay(160, () -> {
            r.b.same(r.from().count(r.stone()), 300, "stone seen while a card sends it round");
            r.b.same(r.into().count(r.stone()), 300, "stone in the small network");
            h.succeed();
        });
    }
    private static String joined(Bench b, BlockPos from, Direction side, BlockPos at) {
        var end = new LayState.Point(b.h.absolutePos(at), Optional.empty(), 0, Optional.of(b.bundle(at).strands().getFirst().run()));
        return Laying.lay(b.player, CableType.CAT5E, -1, new LayState(b.h.getLevel().dimension(), List.of(b.point(from, side), end)));
    }

    /** Each of two networks stores the other. */
    private static void faceEachOther(GameTestHelper h) {
        Rig r = rig(h);
        BlockPos back = new BlockPos(9, 1, 14);
        place(r.b, back, Direction.WEST);
        r.b.fine(joined(r.b, back, Direction.WEST, new BlockPos(6, 1, 10)));
        r.b.fine(joined(r.b, back, Direction.EAST, new BlockPos(12, 1, 10)));
        PortPlate other = CardsTests.plate(r.b, back, Direction.EAST);
        long[] runs = {0};
        h.runAfterDelay(8, () -> {
            r.store(r.from(), r.stone(), 10);
            r.store(r.into(), r.stone(), 7);
            CardsTests.fit(r.b, r.plate, CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
            CardsTests.fit(r.b, other, CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        });
        h.runAfterDelay(60, () -> runs[0] = r.from().runs() + r.into().runs());
        h.runAfterDelay(200, () -> {
            r.b.same(r.from().count(r.stone()), 17, "stone seen by the first");
            r.b.same(r.into().count(r.stone()), 17, "stone seen by the second");
            r.hold(r.stone(), 10, 7, "while nothing moves");
            r.b.check(r.from().runs() + r.into().runs() - runs[0] < 100, "called " + (r.from().runs() + r.into().runs() - runs[0]) + " times in 140 ticks at rest");
            r.b.same(r.from().extract(null, 0, r.stone(), 1_000, false), 17, "stone promised");
            r.b.same(r.from().extract(null, 0, r.stone(), 1_000, true), 17, "stone taken");
            r.hold(r.stone(), 0, 0, "after all was taken");
            r.store(r.into(), r.stone(), 5);
        });
        h.runAfterDelay(300, () -> {
            r.b.same(r.from().ownCount(r.stone()) + r.into().ownCount(r.stone()), 5, "stone in both at the end");
            r.b.same(r.from().count(r.stone()), 5, "stone seen by the first at the end");
            r.b.same(r.into().count(r.stone()), 5, "stone seen by the second at the end");
            h.succeed();
        });
    }

    /** Each of three networks stores the next. It sees that one and not the one after. */
    private static void ring(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos[] towers = {new BlockPos(4, 1, 8), new BlockPos(4, 1, 14), new BlockPos(4, 1, 20)};
        Computer[] c = new Computer[3];
        PortPlate[] plates = new PortPlate[3];
        for (int i = 0; i < 3; i++) {
            c[i] = b.computer(towers[i], "ssd");
            // The cable of each passes its own block, which the one before plugs a plate into.
            place(b, towers[i].east(10), Direction.WEST);
            b.fine(b.cable(towers[i], Direction.EAST, towers[i].east(10), Direction.WEST));
        }
        for (int i = 0; i < 3; i++) {
            BlockPos next = towers[(i + 1) % 3].east(10);
            b.fine(joined(b, next, Direction.EAST, towers[i].east(5)));
            plates[i] = CardsTests.plate(b, next, Direction.EAST);
        }
        h.onEachTick(() -> { for (BlockPos t : towers) b.energy(t); });
        ResKey stone = b.key("minecraft:stone");
        int[] own = {1, 10, 100};
        h.runAfterDelay(8, () -> {
            for (int i = 0; i < 3; i++) {
                b.same(b.network(c[i]).insert(null, 0, stone, own[i], true), own[i], "stone stored");
                CardsTests.fit(b, plates[i], CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
            }
        });
        h.runAfterDelay(200, () -> {
            for (int i = 0; i < 3; i++) {
                b.same(b.network(c[i]).ownCount(stone), own[i], "own stone of network " + i);
                b.same(b.network(c[i]).count(stone), own[i] + own[(i + 1) % 3], "stone seen by network " + i);
            }
            b.same(b.network(c[0]).extract(null, 0, stone, 1_000, true), 11, "stone taken by the first");
        });
        h.runAfterDelay(300, () -> {
            long all = 0;
            for (Computer one : c) all += b.network(one).ownCount(stone);
            b.same(all, 100, "stone left");
            b.same(b.network(c[0]).count(stone), 0, "stone seen by the first at the end");
            h.succeed();
        });
    }
}

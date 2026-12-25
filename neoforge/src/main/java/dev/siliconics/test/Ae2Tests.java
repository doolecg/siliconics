package dev.siliconics.test;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.IPartItem;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageCells;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.helpers.InterfaceLogicHost;
import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/** AE2 networks as storage of ours and the other way round, with AE2's own blocks. */
public final class Ae2Tests {
    private Ae2Tests() {}

    public static void register() {
        if (Boolean.getBoolean("siliconics.benchmark")) {
            SharedGameTests.alone("ae2Cost", 400, Ae2Tests::cost);
            return;
        }
        SharedGameTests.add("ae2IsStorage", 300, Ae2Tests::isStorage);
        SharedGameTests.add("ae2WithController", 200, Ae2Tests::withController);
        SharedGameTests.add("ae2ReadsOurs", 400, Ae2Tests::readsOurs);
        SharedGameTests.add("ae2Ring", 700, Ae2Tests::ring);
        SharedGameTests.add("ae2InterfaceChanges", 700, Ae2Tests::interfaceChanges);
        SharedGameTests.add("ae2FeedsCrafts", 400, Ae2Tests::feedsCrafts);
        SharedGameTests.add("ae2ThrowingStopsOneCard", 300, Ae2Tests::throwingStopsOneCard);
        SharedGameTests.add("ae2CardModes", 500, Ae2Tests::cardModes);
        SharedGameTests.add("ae2BusOnChest", 400, Ae2Tests::busOnChest);
        SharedGameTests.add("ae2TwoInterfacesCountOnce", 300, Ae2Tests::twoInterfacesCountOnce);
    }

    // ------------------------------------------------------------------ the blocks
    /** A computer at A. ME Interface at B, with a drive and energy behind it. A cable bus at BUS with a storage bus that looks north. */
    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), DRIVE = B.south(), CELL = DRIVE.south(), BUS = DRIVE.east(3);
    private static final IActionSource SOURCE = IActionSource.empty();
    /** By now a grid of AE2 has found its channels. */
    private static final int READY = 40;
    /** A card that stores a block looks at it again within this time. */
    private static final int SEEN = 50;

    private static void set(GameTestHelper h, BlockPos pos, String block) {
        BlockState state = ((BlockItem) Bench.stack(block, 1).getItem()).getBlock().defaultBlockState();
        // A drive joins nothing at its front.
        h.setBlock(pos, state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, Direction.UP) : state);
    }
    private static void grid(Bench b, String... cells) {
        set(b.h, B, "ae2:interface");
        set(b.h, DRIVE, "ae2:drive");
        set(b.h, CELL, "ae2:creative_energy_cell");
        DriveBlockEntity drive = b.entity(DRIVE, DriveBlockEntity.class);
        for (int i = 0; i < cells.length; i++) drive.getInternalInventory().setItemDirect(i, Bench.stack("ae2:" + cells[i], 1));
    }
    private static void part(Bench b, BlockPos pos, @Nullable Direction side, String item) {
        b.check(PartHelper.setPart(b.h.getLevel(), b.h.absolutePos(pos), side, null, (IPartItem<?>) Bench.stack(item, 1).getItem()) != null, "no room for " + item);
    }
    /** The cable from the drive to the storage bus. */
    private static void bus(Bench b) {
        for (BlockPos at = DRIVE.east(); !at.equals(BUS.east()); at = at.east()) part(b, at, null, "ae2:fluix_glass_cable");
        part(b, BUS, Direction.NORTH, "ae2:storage_bus");
    }
    /** A switch with the computer and these blocks, since a computer passes nothing on. */
    private static void hub(Bench b, BlockPos one, BlockPos two) {
        BlockPos hub = new BlockPos(9, 1, 12), feed = hub.north(4);
        b.machine("switch_8", hub, Direction.NORTH);
        b.machine("tower_case", feed, Direction.NORTH);
        b.h.onEachTick(() -> b.energy(feed));
        b.fine(b.cable(CableType.POWER, -1, feed, Direction.SOUTH, hub, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, hub, Direction.WEST));
        b.fine(b.cable(hub, Direction.SOUTH, one, Direction.NORTH));
        b.fine(b.cable(hub, Direction.EAST, two, Direction.NORTH));
    }
    private static IGrid grid(Bench b, BlockPos at) { return ((IActionHost) b.entity(at, BlockEntity.class)).getActionableNode().getGrid(); }
    private static MEStorage me(Bench b) { return grid(b, DRIVE).getStorageService().getInventory(); }
    private static long held(Bench b, AEKey what) { return me(b).getAvailableStacks().get(what); }
    private static void give(Bench b, AEKey what, long n) { b.same(me(b).insert(what, n, Actionable.MODULATE, SOURCE), n, "put into AE2 of " + what); }

    private static PortPlate plate(Bench b, BlockPos block) {
        CableEntity c = b.bundle(block.north());
        b.check(c != null && c.part(Direction.SOUTH) instanceof PortPlate, "no plate on " + block);
        return (PortPlate) c.part(Direction.SOUTH);
    }
    private static void fit(Bench b, PortPlate plate, String name, CardSettings settings, int modules) {
        ItemStack card = Bench.stack(name, 1);
        CardItem.set(card, settings);
        if (modules > 0) CardItem.setModules(card, Collections.nCopies(modules, Bench.stack("stack_module", 1)));
        b.check(plate.fit(card), "the card did not go in");
    }
    private static CardSettings mode(Mode mode) { return CardSettings.DEFAULT.withMode(mode); }

    private static AEItemKey item(String name) { return AEItemKey.of(Bench.stack(name, 1)); }
    private static AEFluidKey water() { return AEFluidKey.of(Fluids.WATER); }
    private static ResKey water(Bench b) { return Keys.in(b.h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY); }
    private static ItemStack named(String name) {
        ItemStack out = new ItemStack(Items.PAPER);
        out.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return out;
    }
    private static ItemStack book(GameTestHelper h) {
        ItemStack out = new ItemStack(Items.ENCHANTED_BOOK);
        out.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
        return out;
    }

    // ------------------------------------------------------------------ the tests
    /** All of AE2 shows with its true amounts, and moves both ways. */
    private static void isStorage(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        grid(b, "item_storage_cell_64k", "fluid_storage_cell_64k");
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        ItemStack book = book(h), note = named("a note");
        ResKey cobble = b.key("minecraft:cobblestone");
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:cobblestone"), 10_000);
            give(b, AEItemKey.of(book), 3);
            give(b, AEItemKey.of(note), 5);
            give(b, water(), 10_000);
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
            fit(b, plate(b, B), "fluid_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(READY + 10, () -> {
            Network n = b.network(c);
            b.same(n.count(cobble), 10_000, "cobblestone of AE2 in our network");
            b.same(n.ownCount(cobble), 0, "cobblestone of AE2 taken for ours");
            b.same(n.count(b.key(book)), 3, "books");
            b.same(n.count(b.key(note)), 5, "named paper");
            b.same(n.count(water(b)), 10_000, "water");
            b.same(n.extract(null, 0, cobble, 64, true), 64, "cobblestone taken");
            b.same(held(b, item("minecraft:cobblestone")), 9_936, "left in AE2");
            b.same(n.count(cobble), 9_936, "left in our list");
            b.same(n.extract(null, 0, b.key(book), 2, true), 2, "books taken");
            b.same(held(b, AEItemKey.of(book)), 1, "books left in AE2");
            b.same(n.insert(null, 0, b.key(note), 7, true), 7, "named paper put in");
            b.same(held(b, AEItemKey.of(note)), 12, "named paper in AE2");
            b.same(n.extract(null, 0, water(b), 2_500, true), 2_500, "water taken");
            b.same(held(b, water()), 7_500, "water left in AE2");
            b.same(n.insert(null, 0, water(b), 500, true), 500, "water put in");
            give(b, item("minecraft:cobblestone"), 64);
        });
        h.runAfterDelay(READY + 10 + SEEN, () -> {
            Network n = b.network(c);
            b.same(n.count(cobble), 10_000, "cobblestone after AE2 changed it");
            b.same(n.count(water(b)), 8_000, "water at the end");
            b.same(n.count(b.key(note)), 12, "named paper at the end");
            h.succeed();
        });
    }

    /** With a controller AE2 gives out channels, and the interface gets its own through the drive. */
    private static void withController(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        grid(b, "item_storage_cell_64k");
        set(h, CELL, "ae2:controller");
        set(h, CELL.south(), "ae2:creative_energy_cell");
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:iron_ingot"), 1_000);
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(READY + SEEN, () -> {
            b.same(b.network(c).count(b.key("minecraft:iron_ingot")), 1_000, "iron of a network with a controller");
            h.succeed();
        });
    }

    /** A storage bus on an Access plate reads more kinds than a pipe may, and follows the card and the cable. */
    private static void readsOurs(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        grid(b);
        bus(b);
        b.fine(b.cable(A, Direction.SOUTH, BUS, Direction.NORTH));
        ResKey stone = b.key("minecraft:stone");
        PortPlate plate = plate(b, BUS);
        h.runAfterDelay(READY, () -> {
            Network n = b.network(c);
            b.same(n.insert(null, 0, stone, 10_000, true), 10_000, "stone stored");
            for (int i = 0; i < 600; i++) b.same(n.insert(null, 0, b.key(named("sheet " + i)), i % 5 + 1, true), i % 5 + 1, "sheet stored");
            b.same(n.insert(null, 0, b.key(book(h)), 2, true), 2, "books stored");
            b.same(n.insert(null, 0, water(b), 5_000, true), 5_000, "water stored");
            fit(b, plate, "item_card", mode(Mode.ACCESS), 3);
            fit(b, plate, "fluid_card", mode(Mode.ACCESS), 3);
        });
        h.runAfterDelay(READY + 30, () -> {
            Network n = b.network(c);
            KeyCounter all = me(b).getAvailableStacks();
            b.same(all.get(item("minecraft:stone")), 10_000, "stone in AE2");
            for (int i = 0; i < 600; i++) b.same(all.get(AEItemKey.of(named("sheet " + i))), i % 5 + 1, "sheet " + i + " in AE2");
            b.same(all.get(AEItemKey.of(book(h))), 2, "books in AE2");
            b.same(all.get(water()), 5_000, "water in AE2");
            b.same(me(b).extract(item("minecraft:stone"), 10, Actionable.SIMULATE, SOURCE), 10, "stone AE2 could take");
            b.same(n.count(stone), 10_000, "stone after only asking");
            b.same(me(b).extract(item("minecraft:stone"), 10, Actionable.MODULATE, SOURCE), 10, "stone AE2 took");
            b.same(n.count(stone), 9_990, "stone left");
        });
        // One at a time, as they share what the cable carries in a tick.
        h.runAfterDelay(READY + 33, () -> {
            b.same(me(b).insert(AEItemKey.of(book(h)), 5, Actionable.MODULATE, SOURCE), 5, "books AE2 put in");
            b.same(b.network(c).count(b.key(book(h))), 7, "books after");
        });
        h.runAfterDelay(READY + 36, () -> {
            b.same(me(b).extract(water(), 1_000, Actionable.MODULATE, SOURCE), 1_000, "water AE2 took");
            b.same(b.network(c).count(water(b)), 4_000, "water left");
        });
        h.runAfterDelay(READY + 40, () -> {
            long more = me(b).extract(item("minecraft:stone"), 1_000, Actionable.MODULATE, SOURCE);
            b.same(more, CardItem.perRun(plate.card(0)), "stone AE2 took in one tick, at the speed of the card");
            plate.cards().setItem(0, ItemStack.EMPTY);
        });
        h.runAfterDelay(READY + 60, () -> {
            b.same(held(b, item("minecraft:stone")), 0, "stone in AE2 without the card");
            b.same(held(b, water()), 4_000, "water in AE2 without the item card");
            fit(b, plate, "item_card", mode(Mode.ACCESS).withFilter(List.of(stone)), 3);
        });
        h.runAfterDelay(READY + 90, () -> {
            b.same(held(b, item("minecraft:stone")), b.network(c).count(stone), "stone in AE2 with a new card");
            b.same(held(b, AEItemKey.of(named("sheet 5"))), 0, "a sheet past the filter");
            b.same(me(b).insert(item("minecraft:dirt"), 1, Actionable.SIMULATE, SOURCE), 0, "dirt past the filter");
            h.setBlock(BUS.north(), Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(READY + 120, () -> {
            b.same(held(b, item("minecraft:stone")), 0, "stone in AE2 without the plate");
            b.same(held(b, water()), 0, "water in AE2 without the plate");
            h.succeed();
        });
    }

    /** Each network reads the other. Both must show the sum, however much moves. */
    private static void ring(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        grid(b, "item_storage_cell_64k");
        bus(b);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, BUS, Direction.NORTH));
        String[] names = {"minecraft:stone", "minecraft:iron_ingot", "minecraft:cobblestone"};
        long[] total = {10_000, 10_000, 2_000};
        h.runAfterDelay(READY, () -> {
            Network n = b.network(c);
            n.insert(null, 0, b.key(names[0]), 10_000, true);
            n.insert(null, 0, b.key(names[2]), 1_000, true);
            give(b, item(names[1]), 10_000);
            give(b, item(names[2]), 1_000);
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 3);
            fit(b, plate(b, BUS), "item_card", mode(Mode.ACCESS), 3);
        });
        Random random = new Random(7);
        int from = READY + 30, to = from + 400;
        // What AE2 moved by itself lately, which our list may not show yet.
        long[] late = new long[3];
        for (int t = from; t < to; t++) {
            int now = t;
            h.runAfterDelay(t, () -> {
                Network n = b.network(c);
                int i = random.nextInt(3), many = 1 + random.nextInt(40);
                AEKey what = item(names[i]);
                ResKey key = b.key(names[i]);
                switch (random.nextInt(4)) {
                    case 0 -> total[i] -= n.extract(c, 0, key, many, true);
                    case 1 -> total[i] += n.insert(c, 0, key, many, true);
                    case 2 -> { long out = me(b).extract(what, many, Actionable.MODULATE, SOURCE); total[i] -= out; late[i] += out; }
                    default -> { long in = me(b).insert(what, many, Actionable.MODULATE, SOURCE); total[i] += in; late[i] += in; }
                }
                if ((now - from) % 20 != 0) return;
                KeyCounter all = me(b).getAvailableStacks();
                for (int k = 0; k < 3; k++) {
                    b.same(all.get(item(names[k])), total[k], names[k] + " in AE2 at " + now);
                    long off = Math.abs(n.count(b.key(names[k])) - total[k]);
                    b.check(off <= late[k], names[k] + " in our list is " + off + " off at " + now + ", and AE2 moved only " + late[k]);
                }
            });
        }
        h.runAfterDelay(to + SEEN, () -> {
            Network n = b.network(c);
            for (int k = 0; k < 3; k++) {
                b.same(n.count(b.key(names[k])), total[k], names[k] + " in our list at the end");
                b.same(held(b, item(names[k])), total[k], names[k] + " in AE2 at the end");
            }
            b.same(n.index().types(), 3, "kinds in our list");
            h.succeed();
        });
    }

    private static void interfaceChanges(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        grid(b, "item_storage_cell_64k");
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        ResKey iron = b.key("minecraft:iron_ingot"), gold = b.key("minecraft:gold_ingot");
        InterfaceLogicHost face = (InterfaceLogicHost) b.entity(B, BlockEntity.class);
        int[] at = {READY};
        h.runAfterDelay(at[0], () -> {
            give(b, item("minecraft:iron_ingot"), 5_000);
            give(b, item("minecraft:gold_ingot"), 700);
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(at[0] += SEEN, () -> {
            b.same(b.network(c).count(iron), 5_000, "iron at first");
            face.getConfig().setStack(0, new GenericStack(item("minecraft:iron_ingot"), 32));
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 32, "iron in the slot of the interface");
            b.same(b.network(c).count(gold), 0, "gold past an interface with a setting");
            face.getConfig().setStack(0, null);
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 5_000, "iron after the setting went");
            b.same(b.network(c).count(gold), 700, "gold after the setting went");
            h.setBlock(CELL, Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 0, "iron without power");
            b.same(b.network(c).extract(null, 0, iron, 1, true), 0, "iron taken without power");
            set(h, CELL, "ae2:creative_energy_cell");
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 5_000, "iron with power again");
            h.setBlock(B, Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(at[0] += SEEN, () -> {
            b.same(b.network(c).count(iron), 0, "iron without the interface");
            b.same(b.network(c).count(gold), 0, "gold without the interface");
            h.succeed();
        });
    }

    /** A craft takes what only AE2 holds. */
    private static void feedsCrafts(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        BlockPos maker = new BlockPos(9, 1, 10);
        b.machine("fabricator", maker, Direction.NORTH);
        grid(b, "item_storage_cell_1k");
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, maker, Direction.WEST));
        ResKey planks = b.key("minecraft:oak_planks"), sticks = b.key("minecraft:stick");
        ItemStack stick = RecipeStick.write(new Recipe("minecraft:stick", new ResAmount(sticks, 4), List.of(new Ingredient(List.of(planks), 2)), List.of(), "", true));
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:oak_planks"), 20);
            b.check(RecipeFiles.install(b.network(c), h.getLevel().registryAccess(), stick), "the recipe was not installed");
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(READY + SEEN, () -> {
            Network n = b.network(c);
            var plan = b.networks().craft().plan(n, sticks, 8).join();
            b.check(b.networks().craft().start(n, plan) != null, "the job did not start, missing " + plan.missing());
        });
        h.succeedWhen(() -> {
            b.check(h.getTick() > READY + SEEN, "not yet");
            b.same(b.network(c).count(sticks), 8, "sticks");
            b.same(held(b, item("minecraft:oak_planks")), 16, "planks left in AE2");
        });
    }

    /** What throws inside AE2 stops the card that leads there. Whoever asked goes on. */
    private static void throwingStopsOneCard(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        grid(b, "item_storage_cell_1k");
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        AEKey bad = item("minecraft:tnt");
        MEStorage broken = new MEStorage() {
            @Override public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
                if (what.equals(bad)) throw new IllegalArgumentException("a fault made by the tests");
                return 0;
            }
            @Override public void getAvailableStacks(KeyCounter out) { out.add(bad, 10); }
            @Override public Component getDescription() { return Component.literal("broken"); }
        };
        ResKey stone = b.key("minecraft:stone"), tnt = b.key("minecraft:tnt");
        PortPlate plate = plate(b, B);
        h.runAfterDelay(READY, () -> {
            grid(b, DRIVE).getStorageService().addGlobalStorageProvider((IStorageProvider) mounts -> mounts.mount(broken));
            fit(b, plate, "item_card", mode(Mode.STORE), 0);
            b.network(c).insert(null, 0, stone, 100, true);
        });
        h.runAfterDelay(READY + SEEN, () -> {
            Network n = b.network(c);
            b.same(n.count(tnt), 10, "TNT on show");
            b.same(n.extract(c, 0, tnt, 1, true), 0, "TNT taken");
            b.check(plate.device().crashed() != null, "the plate does not say that it stopped");
            b.check(c.crashed() == null, "the computer stopped with it");
            b.same(n.extract(c, 0, stone, 10, true), 10, "stone taken after the fault");
        });
        h.runAfterDelay(READY + SEEN + 20, () -> {
            b.same(b.network(c).count(stone), 90, "stone at the end");
            b.check(!b.network(c).jobsStopped(), "the jobs stopped");
            h.succeed();
        });
    }

    /** Import, export and keeping a level, straight from and to a chest and through storage. */
    private static void cardModes(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        BlockPos chest = new BlockPos(10, 1, 17);
        h.setBlock(chest, Blocks.CHEST.defaultBlockState());
        grid(b, "item_storage_cell_64k", "fluid_storage_cell_64k");
        hub(b, B, chest);
        Container box = (Container) b.entity(chest, BlockEntity.class);
        PortPlate plate = plate(b, B), other = plate(b, chest);
        ResKey iron = b.key("minecraft:iron_ingot"), gold = b.key("minecraft:gold_ingot"), coal = b.key("minecraft:coal");
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:iron_ingot"), 100);
            b.network(c).insert(null, 0, gold, 100, true);
            b.network(c).insert(null, 0, coal, 100, true);
            fit(b, plate, "item_card", mode(Mode.IMPORT).withFilter(List.of(iron)), 3);
            fit(b, plate, "item_card", mode(Mode.EXPORT).withFilter(List.of(gold)), 3);
            fit(b, plate, "item_card", mode(Mode.STOCK).withFilter(List.of(coal)).withAmount(30), 3);
        });
        h.runAfterDelay(READY + 100, () -> {
            Network n = b.network(c);
            b.same(n.count(iron), 100, "iron brought in");
            b.same(held(b, item("minecraft:iron_ingot")), 0, "iron left in AE2");
            b.same(n.count(gold), 0, "gold left");
            b.same(held(b, item("minecraft:gold_ingot")), 100, "gold sent to AE2");
            b.same(held(b, item("minecraft:coal")), 30, "coal kept in AE2");
            give(b, item("minecraft:coal"), 50);
        });
        h.runAfterDelay(READY + 200, () -> {
            b.same(held(b, item("minecraft:coal")), 30, "coal after some more came");
            b.same(b.network(c).count(coal), 120, "coal brought back");
            plate.cards().clearContent();
            // Straight from the chest to AE2 and back.
            box.setItem(0, new ItemStack(Items.DIRT, 64));
            fit(b, other, "item_card", mode(Mode.IMPORT), 3);
            fit(b, plate, "item_card", mode(Mode.EXPORT).withFilter(List.of(b.key("minecraft:dirt"))), 3);
        });
        h.runAfterDelay(READY + 260, () -> {
            b.same(held(b, item("minecraft:dirt")), 64, "dirt from the chest in AE2");
            b.check(box.isEmpty(), "dirt left in the chest");
            plate.cards().clearContent();
            other.cards().clearContent();
            fit(b, other, "item_card", mode(Mode.EXPORT).withFilter(List.of(b.key("minecraft:dirt"))), 3);
            fit(b, plate, "item_card", mode(Mode.IMPORT).withFilter(List.of(b.key("minecraft:dirt"))), 3);
        });
        h.runAfterDelay(READY + 320, () -> {
            b.same(held(b, item("minecraft:dirt")), 0, "dirt left in AE2");
            b.same(box.countItem(Items.DIRT), 64, "dirt back in the chest");
            h.succeed();
        });
    }

    /** AE2 that keeps things in a plain chest opens transactions of its own, also while a card of ours moves something in. */
    private static void busOnChest(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.onEachTick(() -> b.energy(A));
        BlockPos theirs = BUS.north(), ours = new BlockPos(12, 1, 14);
        h.setBlock(theirs, Blocks.CHEST.defaultBlockState());
        h.setBlock(ours, Blocks.CHEST.defaultBlockState());
        grid(b);
        bus(b);
        hub(b, B, ours);
        Container far = (Container) b.entity(theirs, BlockEntity.class), near = (Container) b.entity(ours, BlockEntity.class);
        ResKey dirt = b.key("minecraft:dirt");
        near.setItem(0, new ItemStack(Items.DIRT, 64));
        h.runAfterDelay(READY, () -> {
            fit(b, plate(b, B), "item_card", mode(Mode.STORE).withPriority(9), 0);
            fit(b, plate(b, ours), "item_card", mode(Mode.IMPORT), 3);
        });
        h.runAfterDelay(READY + 80, () -> {
            b.same(far.countItem(Items.DIRT), 64, "dirt in the chest behind AE2");
            b.check(near.isEmpty(), "dirt left in our chest");
            b.same(b.network(c).count(dirt), 64, "dirt in our list");
            b.check(plate(b, ours).device().crashed() == null && plate(b, B).device().crashed() == null, "a card stopped");
            plate(b, ours).cards().clearContent();
            fit(b, plate(b, ours), "item_card", mode(Mode.EXPORT), 3);
        });
        h.runAfterDelay(READY + 160, () -> {
            b.same(near.countItem(Items.DIRT), 64, "dirt back in our chest");
            b.check(far.isEmpty(), "dirt left behind AE2");
            b.same(b.network(c).count(dirt), 0, "dirt still in our list");
            // A pipe asks inside its own transaction. It may get nothing, but no more goes out than comes in.
            near.clearContent();
            far.setItem(0, new ItemStack(Items.DIRT, 64));
            plate(b, ours).cards().clearContent();
            fit(b, plate(b, ours), "item_card", mode(Mode.ACCESS), 3);
        });
        h.runAfterDelay(READY + 160 + SEEN, () -> {
            PortPlate plate = plate(b, ours);
            var pipe = Platform.GET.neighbour(h.getLevel(), plate.cable.getBlockPos(), plate.direction()).items();
            b.same(pipe.count(dirt), 64, "dirt on offer to a pipe");
            long got = pipe.extract(dirt, 10, true);
            b.same(far.countItem(Items.DIRT), 64 - got, "dirt left after a pipe took " + got);
            b.check(plate.device().crashed() == null && plate(b, B).device().crashed() == null, "a card stopped");
            h.succeed();
        });
    }

    private static void twoInterfacesCountOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        BlockPos second = DRIVE.east();
        grid(b, "item_storage_cell_64k");
        set(h, second, "ae2:interface");
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, second, Direction.NORTH));
        ResKey iron = b.key("minecraft:iron_ingot");
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:iron_ingot"), 1_000);
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
            fit(b, plate(b, second), "item_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(READY + SEEN, () -> {
            b.same(b.network(c).count(iron), 1_000, "iron seen through two interfaces");
            h.setBlock(B, Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(READY + 3 * SEEN, () -> {
            b.same(b.network(c).count(iron), 1_000, "iron seen through the one that is left");
            h.succeed();
        });
    }

    /** What reading ten thousand kinds costs, both ways. For the log: gradlew :neoforge:runGameTestServer -Pbenchmark */
    private static void cost(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd_enterprise");
        h.onEachTick(() -> b.energy(A));
        c.setItem(Computer.PCIE, Bench.stack("nic", 1));
        grid(b);
        bus(b);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.fine(b.cable(A, Direction.EAST, BUS, Direction.NORTH));
        Map<String, long[]> took = new HashMap<>();
        h.runAfterDelay(80, () -> {
            // The cells of sixteen drives, which would need more channels than fit here.
            List<MEStorage> cells = new ArrayList<>();
            for (int i = 0; i < 160; i++) cells.add(StorageCells.getCellInventory(Bench.stack("ae2:item_storage_cell_4k", 1), null));
            grid(b, DRIVE).getStorageService().addGlobalStorageProvider((IStorageProvider) mounts -> cells.forEach(mounts::mount));
            for (int i = 0; i < 10_000; i++) give(b, AEItemKey.of(named("theirs " + i)), 1);
            Network n = b.network(c);
            for (int i = 0; i < 10_000; i++) b.same(n.insert(null, 0, b.key(named("ours " + i)), 1, true), 1, "stored");
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(140, () -> {
            Network n = b.network(c);
            b.same(n.index().types(), 20_000, "kinds in our list");
            BlockPos at = h.absolutePos(B);
            var block = Platform.GET.neighbour(h.getLevel(), at, Direction.NORTH);
            var port = block.items();
            long[] runs = new long[40];
            // An empty insert that commits makes the port read again within the tick.
            for (int i = 0; i < runs.length; i++) {
                port.insert(b.key("minecraft:stone"), 1, true);
                port.extract(b.key("minecraft:stone"), 1, true);
                long began = System.nanoTime();
                port.each((key, k) -> {});
                runs[i] = System.nanoTime() - began;
            }
            took.put("AE2 read by us, 10,000 kinds", runs.clone());
            fit(b, plate(b, BUS), "item_card", mode(Mode.ACCESS), 3);
        });
        h.runAfterDelay(155, () -> {
            for (String what : List.of("AE2 reading itself with 10,000 of ours that change", "AE2 reading itself with 10,000 of ours")) {
                long[] runs = new long[40];
                for (int i = 0; i < runs.length; i++) {
                    if (what.endsWith("change")) b.network(c).insert(null, 0, b.key("minecraft:stone"), 1, true);
                    long began = System.nanoTime();
                    me(b).getAvailableStacks();
                    runs[i] = System.nanoTime() - began;
                }
                took.put(what, runs);
            }
            took.forEach((what, ns) -> {
                Arrays.sort(ns);
                Siliconics.LOG.info("AE2 COST {}: first {} us, middle {} us, most {} us", what, ns[0] / 1_000, ns[ns.length / 2] / 1_000, ns[ns.length - 1] / 1_000);
            });
        });
        long[] most = {0};
        for (int t = 160; t < 360; t += 5) h.runAfterDelay(t, () -> most[0] = Math.max(most[0], plate(b, B).device().cost()));
        h.runAfterDelay(365, () -> {
            Siliconics.LOG.info("AE2 COST plate that stores 10,000 kinds: at most {} us in a second", most[0] / 1_000);
            h.succeed();
        });
    }
}

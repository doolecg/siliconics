package dev.siliconics.test;

import appeng.api.AEApi;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.definitions.IItemDefinition;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPartHost;
import appeng.api.storage.ICellProvider;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.channels.IFluidStorageChannel;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AEColor;
import appeng.api.util.AEPartLocation;
import appeng.helpers.IInterfaceHost;
import appeng.me.helpers.BaseActionSource;
import appeng.me.storage.NetworkInventoryHandler;
import appeng.tile.storage.TileDrive;
import dev.siliconics.Keys;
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
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Fluids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Enchantments;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.jspecify.annotations.Nullable;

/** AE2 networks as storage of ours and the other way round, with AE2's own blocks. */
final class Ae2Tests {
    private Ae2Tests() {}

    static void register() {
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
    /** A second bus, for fluids: in this version one bus takes only items or only fluids. */
    private static final BlockPos WET = BUS.east(3);
    /** By now a grid of AE2 has found its channels. */
    private static final int READY = 40;
    /** A card that stores a block looks at it again within this time. */
    private static final int SEEN = 50;

    private static void set(GameTestHelper h, BlockPos pos, String block) {
        h.setBlock(pos, ((ItemBlock) Bench.stack("appliedenergistics2:" + block, 1).getItem()).getBlock());
        // A drive joins nothing at its front.
        if (h.getBlockEntity(pos) instanceof TileDrive drive) drive.setOrientation(EnumFacing.UP, EnumFacing.NORTH);
    }
    private static void grid(Bench b, String... cells) {
        set(b.h, B, "interface");
        set(b.h, DRIVE, "drive");
        set(b.h, CELL, "creative_energy_cell");
        TileDrive drive = b.entity(DRIVE, TileDrive.class);
        for (int i = 0; i < cells.length; i++) b.check(drive.getInternalInventory().insertItem(i, Bench.stack("appliedenergistics2:" + cells[i], 1), false).isEmpty(), "the cell did not go in");
    }
    private static void part(Bench b, BlockPos pos, @Nullable EnumFacing side, ItemStack part) {
        if (!(b.h.getBlockEntity(pos) instanceof IPartHost)) b.h.setBlock(pos, AEApi.instance().definitions().blocks().multiPart().maybeBlock().orElseThrow());
        IPartHost host = (IPartHost) b.h.getBlockEntity(pos);
        b.check(host.addPart(part, AEPartLocation.fromFacing(side), b.player, EnumHand.MAIN_HAND) != null, "no room for " + part);
    }
    /** The cable from the drive to a storage bus. */
    private static void bus(Bench b) { bus(b, DRIVE.east(), BUS, AEApi.instance().definitions().parts().storageBus()); }
    private static void bus(Bench b, BlockPos from, BlockPos to, IItemDefinition bus) {
        for (BlockPos at = from; !at.equals(to.east()); at = at.east()) part(b, at, null, AEApi.instance().definitions().parts().cableGlass().stack(AEColor.TRANSPARENT, 1));
        part(b, to, EnumFacing.NORTH, bus.maybeStack(1).orElseThrow());
    }
    /** A switch with the computer and these blocks, since a computer passes nothing on. */
    private static void hub(Bench b, BlockPos one, BlockPos two) {
        BlockPos hub = new BlockPos(9, 1, 12), feed = hub.north(4);
        b.machine("switch_8", hub, EnumFacing.NORTH);
        b.machine("tower_case", feed, EnumFacing.NORTH);
        b.h.onEachTick(() -> b.energy(feed));
        b.fine(b.cable(CableType.POWER, -1, feed, EnumFacing.SOUTH, hub, EnumFacing.NORTH));
        b.fine(b.cable(A, EnumFacing.EAST, hub, EnumFacing.WEST));
        b.fine(b.cable(hub, EnumFacing.SOUTH, one, EnumFacing.NORTH));
        b.fine(b.cable(hub, EnumFacing.EAST, two, EnumFacing.NORTH));
    }
    private static IStorageGrid storage(Bench b) { return ((IActionHost) b.entity(DRIVE, TileEntity.class)).getActionableNode().getGrid().getCache(IStorageGrid.class); }
    private static long size(@Nullable IAEStack<?> s) { return s == null ? 0 : s.getStackSize(); }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static long held(Bench b, IAEStack what) {
        IMEMonitor all = storage(b).getInventory(what.getChannel());
        return size((IAEStack<?>) all.getAvailableItems(what.getChannel().createList()).findPrecise(what));
    }
    /** How much of this went in. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static long insert(Bench b, IAEStack what, long n, Actionable mode) { return n - size(storage(b).getInventory(what.getChannel()).injectItems(what.copy().setStackSize(n), mode, new BaseActionSource())); }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static long extract(Bench b, IAEStack what, long n, Actionable mode) { return size(storage(b).getInventory(what.getChannel()).extractItems(what.copy().setStackSize(n), mode, new BaseActionSource())); }
    private static void give(Bench b, IAEStack<?> what, long n) { b.same(insert(b, what, n, Actionable.MODULATE), n, "put into AE2 of " + what); }

    private static PortPlate plate(Bench b, BlockPos block) {
        CableEntity c = b.bundle(block.north());
        b.check(c != null && c.part(EnumFacing.SOUTH) instanceof PortPlate, "no plate on " + block);
        return (PortPlate) c.part(EnumFacing.SOUTH);
    }
    private static void fit(Bench b, PortPlate plate, String name, CardSettings settings, int modules) {
        ItemStack card = Bench.stack(name, 1);
        CardItem.set(card, settings);
        if (modules > 0) CardItem.setModules(card, Collections.nCopies(modules, Bench.stack("stack_module", 1)));
        b.check(plate.fit(card), "the card did not go in");
    }
    private static CardSettings mode(Mode mode) { return CardSettings.DEFAULT.withMode(mode); }

    private static IAEStack<?> item(ItemStack one) { return AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class).createStack(one); }
    private static IAEStack<?> item(String name) { return item(Bench.stack(name, 1)); }
    private static IAEStack<?> water() { return AEApi.instance().storage().getStorageChannel(IFluidStorageChannel.class).createStack(new FluidStack(FluidRegistry.WATER, 1)); }
    private static ResKey water(Bench b) { return Keys.in(Levels.registryAccess(b.h.getLevel())).of(Fluids.WATER, DataComponentPatch.EMPTY); }
    private static ItemStack named(String name) { return Stacks.of(net.minecraft.init.Items.PAPER).setStackDisplayName(name); }
    private static ItemStack book() { return ItemEnchantedBook.getEnchantedItemStack(new EnchantmentData(Enchantments.MENDING, 1)); }

    // ------------------------------------------------------------------ the tests
    /** All of AE2 shows with its true amounts, and moves both ways. */
    private static void isStorage(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        grid(b, "storage_cell_64k", "fluid_storage_cell_64k");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        ItemStack book = book(), note = named("a note");
        ResKey cobble = b.key("minecraft:cobblestone");
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:cobblestone"), 10_000);
            give(b, item(book), 3);
            give(b, item(note), 5);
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
            b.same(held(b, item(book)), 1, "books left in AE2");
            b.same(n.insert(null, 0, b.key(note), 7, true), 7, "named paper put in");
            b.same(held(b, item(note)), 12, "named paper in AE2");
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
        grid(b, "storage_cell_64k");
        set(h, CELL, "controller");
        set(h, CELL.south(), "creative_energy_cell");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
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
        bus(b, BUS.east(), WET, AEApi.instance().definitions().parts().fluidStorageBus());
        c.setInventorySlotContents(Computer.PCIE, Bench.stack("nic", 1));
        b.fine(b.cable(A, EnumFacing.SOUTH, BUS, EnumFacing.NORTH));
        b.fine(b.cable(A, EnumFacing.EAST, WET, EnumFacing.NORTH));
        ResKey stone = b.key("minecraft:stone");
        PortPlate plate = plate(b, BUS), wet = plate(b, WET);
        h.runAfterDelay(READY, () -> {
            Network n = b.network(c);
            b.same(n.insert(null, 0, stone, 10_000, true), 10_000, "stone stored");
            for (int i = 0; i < 600; i++) b.same(n.insert(null, 0, b.key(named("sheet " + i)), i % 5 + 1, true), i % 5 + 1, "sheet stored");
            b.same(n.insert(null, 0, b.key(book()), 2, true), 2, "books stored");
            b.same(n.insert(null, 0, water(b), 5_000, true), 5_000, "water stored");
            fit(b, plate, "item_card", mode(Mode.ACCESS), 3);
            fit(b, wet, "fluid_card", mode(Mode.ACCESS), 3);
        });
        h.runAfterDelay(READY + 30, () -> {
            Network n = b.network(c);
            b.same(held(b, item("minecraft:stone")), 10_000, "stone in AE2");
            for (int i = 0; i < 600; i++) b.same(held(b, item(named("sheet " + i))), i % 5 + 1, "sheet " + i + " in AE2");
            b.same(held(b, item(book())), 2, "books in AE2");
            b.same(held(b, water()), 5_000, "water in AE2");
            b.same(extract(b, item("minecraft:stone"), 10, Actionable.SIMULATE), 10, "stone AE2 could take");
            b.same(n.count(stone), 10_000, "stone after only asking");
            b.same(extract(b, item("minecraft:stone"), 10, Actionable.MODULATE), 10, "stone AE2 took");
            b.same(n.count(stone), 9_990, "stone left");
        });
        // One at a time, as they share what the cable carries in a tick.
        h.runAfterDelay(READY + 33, () -> {
            b.same(insert(b, item(book()), 5, Actionable.MODULATE), 5, "books AE2 put in");
            b.same(b.network(c).count(b.key(book())), 7, "books after");
        });
        h.runAfterDelay(READY + 36, () -> {
            b.same(extract(b, water(), 1_000, Actionable.MODULATE), 1_000, "water AE2 took");
            b.same(b.network(c).count(water(b)), 4_000, "water left");
        });
        h.runAfterDelay(READY + 40, () -> {
            long more = extract(b, item("minecraft:stone"), 1_000, Actionable.MODULATE);
            b.same(more, CardItem.perRun(plate.card(0)), "stone AE2 took in one tick, at the speed of the card");
            plate.cards().setInventorySlotContents(0, ItemStack.EMPTY);
        });
        h.runAfterDelay(READY + 60, () -> {
            b.same(held(b, item("minecraft:stone")), 0, "stone in AE2 without the card");
            b.same(held(b, water()), 4_000, "water in AE2 without the item card");
            fit(b, plate, "item_card", mode(Mode.ACCESS).withFilter(List.of(stone)), 3);
        });
        h.runAfterDelay(READY + 90, () -> {
            b.same(held(b, item("minecraft:stone")), b.network(c).count(stone), "stone in AE2 with a new card");
            b.same(held(b, item(named("sheet 5"))), 0, "a sheet past the filter");
            b.same(insert(b, item("minecraft:dirt"), 1, Actionable.SIMULATE), 0, "dirt past the filter");
            h.setBlock(BUS.north(), Blocks.AIR);
            h.setBlock(WET.north(), Blocks.AIR);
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
        c.setInventorySlotContents(Computer.PCIE, Bench.stack("nic", 1));
        grid(b, "storage_cell_64k");
        bus(b);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        b.fine(b.cable(A, EnumFacing.EAST, BUS, EnumFacing.NORTH));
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
                IAEStack<?> what = item(names[i]);
                ResKey key = b.key(names[i]);
                switch (random.nextInt(4)) {
                    case 0 -> total[i] -= n.extract(c, 0, key, many, true);
                    case 1 -> total[i] += n.insert(c, 0, key, many, true);
                    case 2 -> { long out = extract(b, what, many, Actionable.MODULATE); total[i] -= out; late[i] += out; }
                    default -> { long in = insert(b, what, many, Actionable.MODULATE); total[i] += in; late[i] += in; }
                }
                if ((now - from) % 20 != 0) return;
                    for (int k = 0; k < 3; k++) {
                    b.same(held(b, item(names[k])), total[k], names[k] + " in AE2 at " + now);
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
        grid(b, "storage_cell_64k");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        ResKey iron = b.key("minecraft:iron_ingot"), gold = b.key("minecraft:gold_ingot");
        IInterfaceHost face = (IInterfaceHost) b.entity(B, TileEntity.class);
        int[] at = {READY};
        h.runAfterDelay(at[0], () -> {
            give(b, item("minecraft:iron_ingot"), 5_000);
            give(b, item("minecraft:gold_ingot"), 700);
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(at[0] += SEEN, () -> {
            b.same(b.network(c).count(iron), 5_000, "iron at first");
            face.getInterfaceDuality().getConfig().insertItem(0, Bench.stack("minecraft:iron_ingot", 32), false);
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 32, "iron in the slot of the interface");
            b.same(b.network(c).count(gold), 0, "gold past an interface with a setting");
            face.getInterfaceDuality().getConfig().extractItem(0, 64, false);
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 5_000, "iron after the setting went");
            b.same(b.network(c).count(gold), 700, "gold after the setting went");
            h.setBlock(CELL, Blocks.AIR.getDefaultState());
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 0, "iron without power");
            b.same(b.network(c).extract(null, 0, iron, 1, true), 0, "iron taken without power");
            set(h, CELL, "creative_energy_cell");
        });
        h.runAfterDelay(at[0] += 2 * SEEN, () -> {
            b.same(b.network(c).count(iron), 5_000, "iron with power again");
            h.setBlock(B, Blocks.AIR.getDefaultState());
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
        c.setInventorySlotContents(Computer.PCIE, Bench.stack("nic", 1));
        BlockPos maker = new BlockPos(9, 1, 10);
        b.machine("fabricator", maker, EnumFacing.NORTH);
        grid(b, "storage_cell_1k");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        b.fine(b.cable(A, EnumFacing.EAST, maker, EnumFacing.WEST));
        ResKey planks = b.key("minecraft:oak_planks"), sticks = b.key("minecraft:stick");
        ItemStack stick = RecipeStick.write(new Recipe("minecraft:stick", new ResAmount(sticks, 4), List.of(new Ingredient(List.of(planks), 2)), List.of(), "", true));
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:oak_planks"), 20);
            b.check(RecipeFiles.install(b.network(c), Levels.registryAccess(h.getLevel()), stick), "the recipe was not installed");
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
        grid(b, "storage_cell_1k");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        IAEStack<?> bad = item("minecraft:tnt");
        ICellProvider broken = new ICellProvider() {
            @Override public int getPriority() { return 0; }
            @SuppressWarnings("rawtypes") @Override public List<IMEInventoryHandler> getCellArray(IStorageChannel<?> channel) { return channel == bad.getChannel() ? List.of(new Broken(bad)) : List.of(); }
        };
        ResKey stone = b.key("minecraft:stone"), tnt = b.key("minecraft:tnt");
        PortPlate plate = plate(b, B);
        h.runAfterDelay(READY, () -> {
            storage(b).registerCellProvider(broken);
            fit(b, plate, "item_card", mode(Mode.STORE), 0);
            b.network(c).insert(null, 0, stone, 100, true);
        });
        h.runAfterDelay(READY + SEEN, () -> {
            Network n = b.network(c);
            b.same(n.count(tnt), 10, "TNT on show");
            b.same(n.extract(c, 0, tnt, 1, true), 0, "TNT taken");
            // AE2 notes for all its networks at once how deep it is in a question, and a fault leaves that note behind.
            for (String depth : List.of("DEPTH_SIM", "DEPTH_MOD")) ReflectionHelper.<ThreadLocal<?>, NetworkInventoryHandler<?>>getPrivateValue((Class) NetworkInventoryHandler.class, null, depth).remove();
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

    /** Shows ten of a thing and has a fault when somebody takes one. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private record Broken(IAEStack bad) implements IMEInventoryHandler {
        @Override public IAEStack injectItems(IAEStack what, Actionable mode, IActionSource by) { return what; }
        @Override public @Nullable IAEStack extractItems(IAEStack what, Actionable mode, IActionSource by) {
            if (what.equals(bad)) throw new IllegalArgumentException("a fault made by the tests");
            return null;
        }
        @Override public IItemList getAvailableItems(IItemList out) { out.add(bad.copy().setStackSize(10)); return out; }
        @Override public IStorageChannel getChannel() { return bad.getChannel(); }
        @Override public AccessRestriction getAccess() { return AccessRestriction.READ_WRITE; }
        @Override public boolean isPrioritized(IAEStack what) { return false; }
        @Override public boolean canAccept(IAEStack what) { return false; }
        @Override public int getPriority() { return 0; }
        @Override public int getSlot() { return 0; }
        @Override public boolean validForPass(int pass) { return true; }
    }

    /** Import, export and keeping a level, straight from and to a chest and through storage. */
    private static void cardModes(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        BlockPos chest = new BlockPos(10, 1, 17);
        h.setBlock(chest, Blocks.CHEST.getDefaultState());
        grid(b, "storage_cell_64k", "fluid_storage_cell_64k");
        hub(b, B, chest);
        IInventory box = (IInventory) b.entity(chest, TileEntity.class);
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
            plate.cards().clear();
            // Straight from the chest to AE2 and back.
            box.setInventorySlotContents(0, Stacks.of(Items.DIRT, 64));
            fit(b, other, "item_card", mode(Mode.IMPORT), 3);
            fit(b, plate, "item_card", mode(Mode.EXPORT).withFilter(List.of(b.key("minecraft:dirt"))), 3);
        });
        h.runAfterDelay(READY + 260, () -> {
            b.same(held(b, item("minecraft:dirt")), 64, "dirt from the chest in AE2");
            b.check(box.isEmpty(), "dirt left in the chest");
            plate.cards().clear();
            other.cards().clear();
            fit(b, other, "item_card", mode(Mode.EXPORT).withFilter(List.of(b.key("minecraft:dirt"))), 3);
            fit(b, plate, "item_card", mode(Mode.IMPORT).withFilter(List.of(b.key("minecraft:dirt"))), 3);
        });
        h.runAfterDelay(READY + 320, () -> {
            b.same(held(b, item("minecraft:dirt")), 0, "dirt left in AE2");
            b.same(Containers.countItem(box, Items.DIRT), 64, "dirt back in the chest");
            h.succeed();
        });
    }

    /** AE2 that keeps things in a plain chest opens transactions of its own, also while a card of ours moves something in. */
    private static void busOnChest(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.onEachTick(() -> b.energy(A));
        BlockPos theirs = BUS.north(), ours = new BlockPos(12, 1, 14);
        h.setBlock(theirs, Blocks.CHEST.getDefaultState());
        h.setBlock(ours, Blocks.CHEST.getDefaultState());
        grid(b);
        bus(b);
        hub(b, B, ours);
        IInventory far = (IInventory) b.entity(theirs, TileEntity.class), near = (IInventory) b.entity(ours, TileEntity.class);
        ResKey dirt = b.key("minecraft:dirt");
        near.setInventorySlotContents(0, Stacks.of(Items.DIRT, 64));
        h.runAfterDelay(READY, () -> {
            fit(b, plate(b, B), "item_card", mode(Mode.STORE).withPriority(9), 0);
            fit(b, plate(b, ours), "item_card", mode(Mode.IMPORT), 3);
        });
        h.runAfterDelay(READY + 80, () -> {
            b.same(Containers.countItem(far, Items.DIRT), 64, "dirt in the chest behind AE2");
            b.check(near.isEmpty(), "dirt left in our chest");
            b.same(b.network(c).count(dirt), 64, "dirt in our list");
            b.check(plate(b, ours).device().crashed() == null && plate(b, B).device().crashed() == null, "a card stopped");
            plate(b, ours).cards().clear();
            fit(b, plate(b, ours), "item_card", mode(Mode.EXPORT), 3);
        });
        h.runAfterDelay(READY + 160, () -> {
            b.same(Containers.countItem(near, Items.DIRT), 64, "dirt back in our chest");
            b.check(far.isEmpty(), "dirt left behind AE2");
            b.same(b.network(c).count(dirt), 0, "dirt still in our list");
            // A pipe asks inside its own transaction. It may get nothing, but no more goes out than comes in.
            near.clear();
            far.setInventorySlotContents(0, Stacks.of(Items.DIRT, 64));
            plate(b, ours).cards().clear();
            fit(b, plate(b, ours), "item_card", mode(Mode.ACCESS), 3);
        });
        h.runAfterDelay(READY + 160 + SEEN, () -> {
            PortPlate plate = plate(b, ours);
            var pipe = Platform.GET.neighbour(h.getLevel(), plate.cable.getPos(), plate.direction()).items();
            b.same(pipe.count(dirt), 64, "dirt on offer to a pipe");
            long got = pipe.extract(dirt, 10, true);
            b.same(Containers.countItem(far, Items.DIRT), 64 - got, "dirt left after a pipe took " + got);
            b.check(plate.device().crashed() == null && plate(b, B).device().crashed() == null, "a card stopped");
            h.succeed();
        });
    }

    private static void twoInterfacesCountOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.onEachTick(() -> b.energy(A));
        c.setInventorySlotContents(Computer.PCIE, Bench.stack("nic", 1));
        BlockPos second = DRIVE.east();
        grid(b, "storage_cell_64k");
        set(h, second, "interface");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        b.fine(b.cable(A, EnumFacing.EAST, second, EnumFacing.NORTH));
        ResKey iron = b.key("minecraft:iron_ingot");
        h.runAfterDelay(READY, () -> {
            give(b, item("minecraft:iron_ingot"), 1_000);
            fit(b, plate(b, B), "item_card", mode(Mode.STORE), 0);
            fit(b, plate(b, second), "item_card", mode(Mode.STORE), 0);
        });
        h.runAfterDelay(READY + SEEN, () -> {
            b.same(b.network(c).count(iron), 1_000, "iron seen through two interfaces");
            h.setBlock(B, Blocks.AIR.getDefaultState());
        });
        h.runAfterDelay(READY + 3 * SEEN, () -> {
            b.same(b.network(c).count(iron), 1_000, "iron seen through the one that is left");
            h.succeed();
        });
    }
}

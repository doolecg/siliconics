package dev.siliconics.test;

import dev.siliconics.Siliconics;
import dev.siliconics.block.Sides;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Hardware;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.CableType;
import dev.siliconics.making.Generator;
import dev.siliconics.making.Lithography;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.CraftingInput;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Recipe;
import dev.siliconics.mc.RecipeHolder;
import dev.siliconics.mc.RecipeInput;
import dev.siliconics.mc.RecipeManager;
import dev.siliconics.mc.RecipeType;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SingleRecipeInput;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.Tiles;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.block.BlockHopper;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** The chip chain, the lithography machine, the generator and the recipes of the hardware. */
final class MakingTests {
    private MakingTests() {}

    static void register() {
        SharedGameTests.add("machineWorksAtItsSides", 200, MakingTests::machineWorksAtItsSides);
        SharedGameTests.add("chainMakesChip", 300, MakingTests::chainMakesChip);
        SharedGameTests.add("wrongMaskDoesNothing", 300, MakingTests::wrongMaskDoesNothing);
        SharedGameTests.add("maskIsKept", 500, MakingTests::maskIsKept);
        SharedGameTests.add("machineWorksWithHoppers", 500, MakingTests::machineWorksWithHoppers);
        SharedGameTests.add("shortEnergyStopsLithography", 600, MakingTests::shortEnergyStopsLithography);
        SharedGameTests.add("usedDriveIsNotPrintedOver", 40, MakingTests::usedDriveIsNotPrintedOver);
        SharedGameTests.add("fullOutputStopsLithography", 100, MakingTests::fullOutputStopsLithography);
        SharedGameTests.add("extraJobWaitsForCleanRoom", 200, MakingTests::extraJobWaitsForCleanRoom);
        SharedGameTests.add("powerCableFeedsLithography", 500, MakingTests::powerCableFeedsLithography);
        SharedGameTests.add("strangerMayNotTouchLithography", 40, MakingTests::strangerMayNotTouchLithography);
        SharedGameTests.add("burnsCoalForExpectedEnergy", 1800, MakingTests::burnsCoalForExpectedEnergy);
        SharedGameTests.add("fullBufferSavesFuel", 700, MakingTests::fullBufferSavesFuel);
        SharedGameTests.add("lavaBucketReturns", 40, MakingTests::lavaBucketReturns);
        SharedGameTests.add("generatorPushesToNeighbour", 40, MakingTests::generatorPushesToNeighbour);
        SharedGameTests.add("breakingMachineDropsContents", 40, MakingTests::breakingMachineDropsContents);
        SharedGameTests.add("copperGivesSixtyWatts", 80, MakingTests::copperGivesSixtyWatts);
        SharedGameTests.add("hardwareRecipesLoad", 20, MakingTests::hardwareRecipesLoad);
        SharedGameTests.add("firstComputerCostsSixDiamonds", 20, MakingTests::firstComputerCostsSixDiamonds);
        SharedGameTests.add("machinesKeepContentsOverReload", 140, MakingTests::machinesKeepContentsOverReload);
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 15);

    private static Lithography lithography(Bench b, BlockPos pos) { return (Lithography) b.machine("lithography", pos, EnumFacing.NORTH); }
    private static Generator generator(Bench b, BlockPos pos) { return (Generator) b.machine("generator", pos, EnumFacing.NORTH); }

    private static void load(Lithography m, String mask, int wafers, ItemStack extra) {
        m.setInventorySlotContents(Lithography.WAFER, Bench.stack("wafer", wafers));
        m.setInventorySlotContents(Lithography.EXTRA, extra);
        m.setInventorySlotContents(Lithography.MASK, Bench.stack(mask, 1));
    }

    private static long stored(TileEntity be) { return ((Faces.Energy) be).energyAt(null).stored(); }

    private static void holds(GameTestHelper h, IInventory c, int slot, String item, int count, String what) {
        ItemStack s = c.getStackInSlot(slot);
        h.assertTrue(count == 0 ? s.isEmpty() : Stacks.is(s, Bench.stack(item, 1).getItem()) && s.getCount() == count, what + ": slot " + slot + " holds " + s);
    }

    private static <I extends RecipeInput, T extends Recipe<I>> ItemStack made(GameTestHelper h, RecipeType<T> type, I input) {
        var found = Levels.getRecipeManager(h.getLevel()).getRecipeFor(type, input, h.getLevel());
        h.assertTrue(found.isPresent(), "no recipe takes " + input.getItem(0));
        return found.get().value().assemble(input, Levels.registryAccess(h.getLevel()));
    }

    private static void chainMakesChip(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack raw = made(h, RecipeType.CRAFTING, CraftingInput.ofPositioned(1, 2, List.of(Stacks.of(Items.QUARTZ), Stacks.of(Items.COAL))).input());
        h.assertTrue(Stacks.is(raw, Bench.stack("raw_silicon", 1).getItem()), "quartz and coal make " + raw);
        ItemStack sandy = made(h, RecipeType.CRAFTING, CraftingInput.ofPositioned(1, 2, List.of(Stacks.of(Items.QUARTZ), Stacks.of(Items.SAND))).input());
        h.assertTrue(Stacks.is(sandy, raw.getItem()), "quartz and sand make " + sandy);
        ItemStack silicon = FurnaceRecipes.instance().getSmeltingResult(raw).copy();
        h.assertTrue(Stacks.is(silicon, Bench.stack("silicon", 1).getItem()), "raw silicon smelts to " + silicon);
        ItemStack wafer = made(h, RecipeType.CRAFTING, CraftingInput.ofPositioned(3, 1, List.of(silicon.copy(), silicon.copy(), silicon.copy())).input());
        h.assertTrue(Stacks.is(wafer, Bench.stack("wafer", 1).getItem()), "silicon makes " + wafer);

        Lithography m = lithography(b, A);
        load(m, "mask_basic", 1, Stacks.of(Items.REDSTONE));
        b.energy(A, 10_000);
        h.runAfterDelay(20, () -> h.assertTrue(h.getBlockState(A).getValue(BlockStateProperties.LIT), "a working machine is not lit"));
        h.runAfterDelay(190, () -> holds(h, m, Lithography.OUTPUT, "chip_basic", 0, "done sooner than the recipe says"));
        h.runAfterDelay(215, () -> {
            holds(h, m, Lithography.OUTPUT, "chip_basic", 1, "no chip");
            holds(h, m, Lithography.WAFER, "wafer", 0, "the wafer was not used");
            holds(h, m, Lithography.EXTRA, "minecraft:redstone", 0, "the redstone was not used");
            b.same(stored(m), 6_000, "energy left after a basic chip");
            h.assertTrue(!h.getBlockState(A).getValue(BlockStateProperties.LIT), "an idle machine is lit");
            h.succeed();
        });
    }

    private static void usedDriveIsNotPrintedOver(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography used = lithography(b, A), fresh = lithography(b, A.east(3));
        ItemStack drive = Bench.stack("quantum_drive", 1);
        Stacks.set(drive, Hardware.DRIVE_LABEL.get(), new DriveItem.Label(java.util.UUID.randomUUID(), 5_000, 1, 1, false, "", List.of()));
        b.check(!DriveItem.empty(drive) && DriveItem.empty(Bench.stack("quantum_drive", 1)), "which drives are empty");
        h.runAfterDelay(2, () -> {
            b.check(!used.isItemValidForSlot(Lithography.WAFER, drive) && fresh.isItemValidForSlot(Lithography.WAFER, Bench.stack("quantum_drive", 1)), "what the slot takes");
            for (Lithography m : new Lithography[] {used, fresh}) {
                load(m, "mask_quantum", 1, Stacks.of(Items.SHULKER_SHELL));
                m.setInventorySlotContents(Lithography.WAFER, m == used ? drive : Bench.stack("quantum_drive", 1));
                b.energy(m == used ? A : A.east(3));
            }
        });
        h.runAfterDelay(25, () -> {
            // Neither stands in a clean room, but only the empty drive gets as far as being told so.
            b.check(used.state() != Lithography.State.NOT_CLEAN, "a drive with items on it would be used up");
            b.check(fresh.state() == Lithography.State.NOT_CLEAN, "an empty drive was refused: " + fresh.state());
            h.succeed();
        });
    }

    private static void wrongMaskDoesNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, A);
        // Redstone goes with the basic mask only.
        load(m, "mask_advanced", 1, Stacks.of(Items.REDSTONE));
        b.energy(A, 10_000);
        h.runAfterDelay(250, () -> {
            holds(h, m, Lithography.OUTPUT, "chip_basic", 0, "a chip was made");
            holds(h, m, Lithography.WAFER, "wafer", 1, "the wafer changed");
            holds(h, m, Lithography.EXTRA, "minecraft:redstone", 1, "the redstone changed");
            holds(h, m, Lithography.MASK, "mask_advanced", 1, "the mask changed");
            b.same(stored(m), 10_000, "energy used for nothing");
            h.succeed();
        });
    }

    private static void maskIsKept(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, A);
        load(m, "mask_basic", 2, Stacks.of(Items.REDSTONE, 2));
        b.energy(A, 10_000);
        h.runAfterDelay(430, () -> {
            holds(h, m, Lithography.OUTPUT, "chip_basic", 2, "two wafers make two chips");
            holds(h, m, Lithography.MASK, "mask_basic", 1, "the mask was used up");
            h.succeed();
        });
    }

    private static void machineWorksWithHoppers(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chestAt = new BlockPos(5, 1, 10), under = chestAt.up(), at = under.up(), over = at.up();
        h.setBlock(chestAt, Blocks.CHEST);
        h.setBlock(under, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.DOWN));
        Lithography m = lithography(b, at);
        m.setInventorySlotContents(Lithography.MASK, Bench.stack("mask_basic", 1));
        h.setBlock(over, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.DOWN));
        IInventory feed = TileEntityHopper.class.cast(h.getBlockEntity(over));
        feed.setInventorySlotContents(0, Stacks.of(Items.DIRT));
        feed.setInventorySlotContents(1, Bench.stack("wafer", 1));
        feed.setInventorySlotContents(2, Stacks.of(Items.REDSTONE));
        b.energy(at, 10_000);
        h.runAfterDelay(300, () -> {
            IInventory chest = TileEntityChest.class.cast(h.getBlockEntity(chestAt));
            b.same(Containers.countItem(chest, Bench.stack("chip_basic", 1).getItem()), 1, "chips taken out by the hopper");
            b.same(Containers.countItem(chest, Bench.stack("mask_basic", 1).getItem()), 0, "masks taken out by the hopper");
            holds(h, m, Lithography.MASK, "mask_basic", 1, "the mask left the machine");
            b.same(Containers.countItem(feed, Items.DIRT), 1, "the machine took dirt");

            // Pipes of other mods use the loader's item interface.
            ResourcePort pipe = Platform.GET.neighbour(h.getLevel(), h.absolutePos(at), EnumFacing.EAST).items();
            b.same(pipe.insert(b.key("minecraft:dirt"), 1, true), 0, "dirt put in by a pipe");
            b.same(pipe.insert(b.key("wafer"), 5, true), 5, "wafers put in by a pipe");
            b.same(pipe.extract(b.key("wafer"), 5, true), 0, "inputs taken out by a pipe");
            b.same(pipe.extract(b.key("mask_basic"), 1, true), 0, "the mask taken out by a pipe");
            b.same(pipe.insert(b.key("chip_basic"), 1, true), 0, "a result put in by a pipe");
            m.setInventorySlotContents(Lithography.OUTPUT, Bench.stack("chip_basic", 3));
            b.same(pipe.extract(b.key("chip_basic"), 3, true), 3, "results taken out by a pipe");
            h.succeed();
        });
    }

    private static void shortEnergyStopsLithography(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, A);
        load(m, "mask_basic", 1, Stacks.of(Items.REDSTONE));
        h.runAfterDelay(20, () -> {
            h.assertTrue(!h.getBlockState(A).getValue(BlockStateProperties.LIT), "lit with no power");
            b.energy(A, 2_000);
        });
        h.runAfterDelay(260, () -> {
            holds(h, m, Lithography.OUTPUT, "chip_basic", 0, "a chip from half the energy");
            holds(h, m, Lithography.WAFER, "wafer", 1, "the wafer was used early");
            b.energy(A, 2_000);
        });
        h.runAfterDelay(380, () -> {
            holds(h, m, Lithography.OUTPUT, "chip_basic", 1, "the work done before the power failed was lost");
            h.succeed();
        });
    }

    private static void fullOutputStopsLithography(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, A);
        load(m, "mask_basic", 1, Stacks.of(Items.REDSTONE));
        m.setInventorySlotContents(Lithography.OUTPUT, Stacks.of(Items.DIRT, 64));
        b.energy(A, 10_000);
        h.runAfterDelay(40, () -> {
            b.same(stored(m), 10_000, "energy used with a full output");
            holds(h, m, Lithography.WAFER, "wafer", 1, "the wafer was lost");
            h.succeed();
        });
    }

    private static void extraJobWaitsForCleanRoom(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, A);
        Lithography.Job job = new Lithography.Job() {
            @Override public boolean takes(int slot, ItemStack stack) { return slot == Lithography.WAFER && Stacks.is(stack, Items.STICK); }
            @Override public Lithography.Work match(WorldServer level, ItemStack input, ItemStack extra, ItemStack mask) {
                return Stacks.is(input, Items.STICK) ? new Lithography.Work(1, 0, Stacks.of(Items.BLAZE_ROD), 100, 10, true) : null;
            }
        };
        Lithography.JOBS.add(job);
        h.assertTrue(m.isItemValidForSlot(Lithography.WAFER, Stacks.of(Items.STICK)), "the job's input is refused");
        m.setInventorySlotContents(Lithography.WAFER, Stacks.of(Items.STICK));
        b.energy(A, 1_000);
        h.runAfterDelay(40, () -> {
            holds(h, m, Lithography.OUTPUT, "minecraft:blaze_rod", 0, "clean work was done in a dirty room");
            BiPredicate<WorldServer, BlockPos> before = Lithography.CLEAN;
            BlockPos here = m.getPos();
            Lithography.CLEAN = (level, pos) -> pos.equals(here) || before.test(level, pos);
            h.runAfterDelay(20, () -> {
                Lithography.JOBS.remove(job);
                holds(h, m, Lithography.OUTPUT, "minecraft:blaze_rod", 1, "the job did not run in a clean room");
                h.succeed();
            });
        });
    }

    private static void powerCableFeedsLithography(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, B);
        Generator g = generator(b, A);
        g.setInventorySlotContents(Generator.FUEL, Stacks.of(Items.COAL, 2));
        load(m, "mask_basic", 1, Stacks.of(Items.REDSTONE));
        b.fine(b.cable(CableType.POWER, -1, A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        h.runAfterDelay(320, () -> {
            holds(h, m, Lithography.OUTPUT, "chip_basic", 1, "no chip with power by cable");
            h.succeed();
        });
    }

    private static void strangerMayNotTouchLithography(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        Lithography m = lithography(b, A);
        m.setInventorySlotContents(Lithography.OUTPUT, Bench.stack("chip_basic", 1));
        h.runAfterDelay(5, () -> {
            Container own = m.createMenu(1, b.player.inventory, b.player);
            h.assertTrue(own.getSlot(Lithography.OUTPUT).canTakeStack(b.player), "the owner may not take");
            Container other = m.createMenu(2, stranger.player.inventory, stranger.player);
            h.assertTrue(!other.getSlot(Lithography.OUTPUT).canTakeStack(stranger.player), "a stranger may take");
            h.assertTrue(!other.getSlot(Lithography.WAFER).isItemValid(Bench.stack("wafer", 1)), "a stranger may put in");
            h.succeed();
        });
    }

    private static void machinesKeepContentsOverReload(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, A);
        Generator g = generator(b, B);
        load(m, "mask_basic", 2, Stacks.of(Items.REDSTONE, 2));
        g.setInventorySlotContents(Generator.FUEL, Stacks.of(Items.COAL, 3));
        b.energy(A, 10_000);
        h.runAfterDelay(100, () -> {
            var registries = Levels.registryAccess(h.getLevel());
            var copy = (Lithography) Tiles.loadStatic(m.getPos(), Tiles.getBlockState(m), Tiles.saveWithFullMetadata(m, registries), registries);
            holds(h, copy, Lithography.WAFER, "wafer", 2, "the wafers");
            holds(h, copy, Lithography.MASK, "mask_basic", 1, "the mask");
            b.same(stored(copy), stored(m), "energy");
            h.assertTrue(copy.progress() > 0.3 && copy.progress() == m.progress(), "work done: " + copy.progress() + " of " + m.progress());
            var burning = (Generator) Tiles.loadStatic(g.getPos(), Tiles.getBlockState(g), Tiles.saveWithFullMetadata(g, registries), registries);
            holds(h, burning, Generator.FUEL, "minecraft:coal", 2, "the fuel");
            h.assertTrue(burning.flame() > 0 && burning.flame() == g.flame(), "the burning coal: " + burning.flame() + " of " + g.flame());
            h.succeed();
        });
    }

    private static void burnsCoalForExpectedEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        Generator g = generator(b, A);
        g.setInventorySlotContents(Generator.FUEL, Stacks.of(Items.COAL));
        long[] total = {0}, most = {0};
        h.onEachTick(() -> {
            EnergyPort out = g.energyAt(EnumFacing.EAST);
            long got = out.extract(Long.MAX_VALUE / 4, true);
            total[0] += got;
            most[0] = Math.max(most[0], got);
        });
        h.runAfterDelay(1_700, () -> {
            // Coal burns for 1,600 ticks in a furnace, at 40 FE a tick here.
            b.same(total[0], 64_000, "energy from one coal");
            b.same(most[0], 40, "most energy in one tick");
            holds(h, g, Generator.FUEL, "minecraft:coal", 0, "the coal is still there");
            h.assertTrue(!h.getBlockState(A).getValue(BlockStateProperties.LIT), "lit without fuel");
            h.succeed();
        });
    }

    private static void fullBufferSavesFuel(GameTestHelper h) {
        Bench b = new Bench(h);
        Generator g = generator(b, A);
        g.setInventorySlotContents(Generator.FUEL, Stacks.of(Items.COAL, 2));
        // 20,000 FE takes 500 ticks, so the first coal is still alight when the buffer is full.
        h.runAfterDelay(560, () -> {
            b.same(stored(g), 20_000, "a full buffer");
            holds(h, g, Generator.FUEL, "minecraft:coal", 1, "coal burned into a full buffer");
            h.assertTrue(!h.getBlockState(A).getValue(BlockStateProperties.LIT), "lit while full");
            long[] total = {g.energyAt(null).extract(Long.MAX_VALUE / 4, true)};
            h.runAfterDelay(20, () -> {
                total[0] += g.energyAt(null).extract(Long.MAX_VALUE / 4, true);
                b.same(total[0], 20_000 + 20 * 40, "energy kept from the coal already alight");
                holds(h, g, Generator.FUEL, "minecraft:coal", 1, "a second coal was lit early");
                h.succeed();
            });
        });
    }

    private static void lavaBucketReturns(GameTestHelper h) {
        Bench b = new Bench(h);
        Generator g = generator(b, A);
        g.setInventorySlotContents(Generator.FUEL, Stacks.of(Items.LAVA_BUCKET));
        h.runAfterDelay(10, () -> {
            holds(h, g, Generator.FUEL, "minecraft:bucket", 1, "the empty bucket");
            h.assertTrue(stored(g) > 0, "no energy from lava");
            ResourcePort pipe = Platform.GET.neighbour(h.getLevel(), h.absolutePos(A), EnumFacing.DOWN).items();
            b.same(pipe.insert(b.key("minecraft:dirt"), 1, true), 0, "dirt put in by a pipe");
            b.same(pipe.extract(b.key("minecraft:bucket"), 1, true), 1, "the bucket taken out by a pipe");
            b.same(pipe.insert(b.key("minecraft:coal"), 8, true), 8, "coal put in by a pipe");
            b.same(pipe.extract(b.key("minecraft:coal"), 8, true), 0, "fuel taken out by a pipe");
            h.succeed();
        });
    }

    private static void generatorPushesToNeighbour(GameTestHelper h) {
        Bench b = new Bench(h);
        TowerCase tower = (TowerCase) b.machine("tower_case", A.east(), EnumFacing.NORTH);
        Generator g = generator(b, A);
        g.setInventorySlotContents(Generator.FUEL, Stacks.of(Items.COAL));
        h.runAfterDelay(10, () -> {
            h.assertTrue(tower.energyAt(null).stored() >= 300, "the neighbour got " + tower.energyAt(null).stored());
            h.succeed();
        });
    }

    private static void breakingMachineDropsContents(GameTestHelper h) {
        Bench b = new Bench(h);
        Lithography m = lithography(b, A);
        Generator g = generator(b, B);
        load(m, "mask_advanced", 5, Stacks.of(Items.REDSTONE, 3));
        m.setInventorySlotContents(Lithography.OUTPUT, Bench.stack("chip_basic", 2));
        g.setInventorySlotContents(Generator.FUEL, Bench.stack("minecraft:charcoal", 7));
        h.runAfterDelay(5, () -> {
            Levels.destroyBlock(h.getLevel(), h.absolutePos(A), false);
            Levels.destroyBlock(h.getLevel(), h.absolutePos(B), false);
            b.same(dropped(h, Bench.stack("wafer", 1).getItem()), 5, "wafers dropped");
            b.same(dropped(h, Items.REDSTONE), 3, "redstone dropped");
            b.same(dropped(h, Bench.stack("mask_advanced", 1).getItem()), 1, "masks dropped");
            b.same(dropped(h, Bench.stack("chip_basic", 1).getItem()), 2, "chips dropped");
            // The generator lit one piece before it broke.
            b.same(dropped(h, Items.COAL), 6, "charcoal dropped");
            h.succeed();
        });
    }

    private static int dropped(GameTestHelper h, Item item) {
        AxisAlignedBB around = new AxisAlignedBB(h.absolutePos(A), h.absolutePos(B)).grow(4);
        return Levels.getEntitiesOfClass(h.getLevel(), EntityItem.class, around, e -> Stacks.is(e.getItem(), item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static void copperGivesSixtyWatts(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A);
        Computer fed = b.computer(B);
        // A compute card, so that even at rest the computer wants much more than one run carries.
        fed.setInventorySlotContents(Computer.PCIE, Bench.stack("gpu_server", 1));
        b.drain(fed);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        h.runAfterDelay(40, () -> {
            double got = fed.power() * fed.wants();
            h.assertTrue(fed.wants() > 60, "the computer wants only " + fed.wants() + " W");
            h.assertTrue(got > 59.9 && got < 60.1, "over one copper run it gets " + got + " W");
            h.succeed();
        });
    }

    private static final String[] HARDWARE = {"motherboard", "motherboard_workstation", "motherboard_server", "cpu_dual", "cpu_octo", "cpu_server", "cooler", "cooler_liquid",
            "psu", "psu_gold", "psu_server", "ram_4", "ram_16", "ram_64", "gpu", "gpu_server", "nic", "nic_10g", "nic_100g", "hdd", "hdd_16", "hdd_64", "hdd_archive", "ssd_16", "ssd", "nvme", "ssd_enterprise", "tower_case"};

    private static void hardwareRecipesLoad(GameTestHelper h) {
        var recipes = Levels.getRecipeManager(h.getLevel());
        List<String> wanted = new ArrayList<>(List.of(HARDWARE));
        wanted.addAll(List.of("raw_silicon", "raw_silicon_from_sand", "wafer",
                "mask_basic", "mask_advanced", "mask_elite", "mask_quantum", "generator", "lithography",
                "lithography/chip_basic", "lithography/chip_advanced", "lithography/chip_elite", "lithography/chip_quantum", "lithography/network_chip"));
        for (String name : wanted) h.assertTrue(recipes.byKey(Siliconics.id(name)).isPresent(), "no recipe " + name);
        h.assertTrue(Stacks.is(FurnaceRecipes.instance().getSmeltingResult(Bench.stack("raw_silicon", 1)), Bench.stack("silicon", 1).getItem()), "raw silicon does not smelt");
        h.succeed();
    }

    /** Diamonds needed to craft one of an item, following the parts this mod makes. */
    private static int diamonds(GameTestHelper h, Item item) {
        if (item == Items.DIAMOND) return 1;
        var id = BuiltInRegistries.ITEM.getKey(item);
        if (!id.getNamespace().equals(Siliconics.ID)) return 0;
        var recipe = Levels.getRecipeManager(h.getLevel()).byKey(id);
        if (recipe.isEmpty()) return 0;
        int sum = 0;
        for (Ingredient i : recipe.get().value().getIngredients()) if (i != Ingredient.EMPTY) sum += diamonds(h, i.getMatchingStacks()[0].getItem());
        return sum;
    }

    private static void firstComputerCostsSixDiamonds(GameTestHelper h) {
        int total = 0;
        for (String part : new String[] {"tower_case", "motherboard", "cpu_dual", "ram_4", "hdd", "psu", "cooler"}) total += diamonds(h, Bench.stack(part, 1).getItem());
        h.assertTrue(total > 0 && total <= 6, "the first computer costs " + total + " diamonds");
        h.succeed();
    }

    private static void press(Bench b, Lithography machine, int action, java.util.function.Consumer<RegistryFriendlyByteBuf> more) {
        Acts.move(b.player, Positions.atCenterOf(machine.getPos()));
        b.player.openContainer = machine.createMenu(1, b.player.inventory, b.player);
        dev.siliconics.Packets.receive(new dev.siliconics.Packets.ToServer("menu", dev.siliconics.Packets.pack(Levels.registryAccess(b.h.getLevel()), buf -> {
            buf.writeVarInt(1);
            buf.writeVarInt(action);
            more.accept(buf);
        })), b.player);
        b.player.openContainer = b.player.inventoryContainer;
    }
    /** One click on a side in the map of a machine. */
    private static void turn(Bench b, Lithography machine, Sides.Face face, boolean back) {
        press(b, machine, -1, buf -> { buf.writeEnum(face); buf.writeBoolean(back); });
    }

    /** It takes from a chest on its left, puts into a barrel below, and leaves alone what no side was set for. */
    private static void machineWorksAtItsSides(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(5, 2, 5);
        // It faces north, so its left side is the east.
        for (BlockPos box : List.of(at.down(), at.east(), at.south())) h.setBlock(box, Blocks.BARREL.getDefaultState());
        Lithography machine = (Lithography) b.machine("lithography", at, EnumFacing.NORTH);
        machine.setInventorySlotContents(Lithography.OUTPUT, Bench.stack("chip_basic", 5));
        var below = (IInventory) h.getLevel().getTileEntity(h.absolutePos(at.down()));
        var left = (IInventory) h.getLevel().getTileEntity(h.absolutePos(at.east()));
        var behind = (IInventory) h.getLevel().getTileEntity(h.absolutePos(at.south()));
        left.setInventorySlotContents(0, Stacks.of(Items.DIRT, 9));
        left.setInventorySlotContents(4, Bench.stack("wafer", 6));
        h.runAfterDelay(30, () -> {
            b.check(below.isEmpty() && machine.getStackInSlot(Lithography.WAFER).isEmpty(), "it moves things before anyone set a side");
            turn(b, machine, Sides.Face.LEFT, false);
            turn(b, machine, Sides.Face.BOTTOM, false);
            turn(b, machine, Sides.Face.BOTTOM, false);
            turn(b, machine, Sides.Face.TOP, true);
            b.check(machine.sides().mode(Sides.Face.LEFT) == Sides.Mode.IN && machine.sides().mode(Sides.Face.BOTTOM) == Sides.Mode.OUT && machine.sides().mode(Sides.Face.TOP) == Sides.Mode.BOTH, "the clicks set other modes");
        });
        h.runAfterDelay(60, () -> {
            b.same(below.getStackInSlot(0).getCount(), 5, "chips in the barrel below");
            b.check(machine.getStackInSlot(Lithography.OUTPUT).isEmpty(), "chips are still in the machine");
            b.same(machine.getStackInSlot(Lithography.WAFER).getCount(), 6, "wafers taken from the left");
            b.same(left.getStackInSlot(0).getCount(), 9, "dirt that it has no use for");
            b.check(behind.isEmpty(), "something went to the back");
            ItemStack chip = Bench.stack("chip_basic", 1), wafer = Bench.stack("wafer", 1);
            b.check(!machine.canExtractItem(Lithography.OUTPUT, chip, EnumFacing.EAST), "a pipe takes chips out of a side for input");
            b.check(!machine.canInsertItem(Lithography.WAFER, wafer, EnumFacing.DOWN), "a pipe puts wafers into a side for output");
            b.check(machine.canExtractItem(Lithography.OUTPUT, chip, EnumFacing.SOUTH) && machine.canInsertItem(Lithography.WAFER, wafer, EnumFacing.SOUTH), "a side that was left alone is closed");
            press(b, machine, -2, buf -> {});
            b.same(machine.sides().packed(), 0, "sides set after a reset");
            h.succeed();
        });
    }
}

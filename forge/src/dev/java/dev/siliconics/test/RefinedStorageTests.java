package dev.siliconics.test;

import com.raoulvdberge.refinedstorage.api.network.INetwork;
import com.raoulvdberge.refinedstorage.api.util.Action;
import com.raoulvdberge.refinedstorage.api.util.IComparer;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.NetworkNodeExternalStorage;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.NetworkNodeInterface;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.diskdrive.NetworkNodeDiskDrive;
import com.raoulvdberge.refinedstorage.tile.TileBase;
import com.raoulvdberge.refinedstorage.tile.TileController;
import com.raoulvdberge.refinedstorage.tile.TileDiskDrive;
import com.raoulvdberge.refinedstorage.tile.TileExternalStorage;
import com.raoulvdberge.refinedstorage.tile.TileInterface;
import com.raoulvdberge.refinedstorage.tile.config.IType;
import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Fluids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Enchantments;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;
import org.jspecify.annotations.Nullable;

/** A network of Refined Storage as storage of ours and the other way round, with its own blocks. */
final class RefinedStorageTests {
    private static final BlockPos HUB = new BlockPos(5, 1, 10);
    private static final BlockPos COMPUTER = HUB.up(3);
    private static final BlockPos INTERFACE = HUB.south(6);
    private static final BlockPos EXTERNAL = HUB.east(6), WET = EXTERNAL.south(2);
    private static final BlockPos DRIVE = INTERFACE.east();
    private static final BlockPos CONTROLLER = INTERFACE.east(2);
    private static final BlockPos FABRICATOR = HUB.west(3);
    private static final BlockPos TANK = HUB.north(3);
    private static final ItemStack STONE = Stacks.of(Items.STONE), COBBLESTONE = Stacks.of(Items.COBBLESTONE), PLANKS = Stacks.of(Items.OAK_PLANKS);
    private static final FluidStack WATER = new FluidStack(FluidRegistry.WATER, 1), LAVA = new FluidStack(FluidRegistry.LAVA, 1);
    private static final int EXACT = IComparer.COMPARE_DAMAGE | IComparer.COMPARE_NBT;

    private RefinedStorageTests() {}

    static void register() {
        SharedGameTests.add("refinedStorageNetworkRing", 780, RefinedStorageTests::ring);
        SharedGameTests.add("refinedStorageCardModes", 260, RefinedStorageTests::modes);
    }

    private static void set(Bench b, BlockPos pos, String name) { set(b, pos, name, EnumFacing.NORTH); }
    private static void set(Bench b, BlockPos pos, String name, EnumFacing towards) {
        Block block = ((ItemBlock) Bench.stack("refinedstorage:" + name, 1).getItem()).getBlock();
        b.h.setBlock(pos, block);
        ((TileBase) b.h.getBlockEntity(pos)).setDirection(towards);
        block.onBlockPlacedBy(b.h.getLevel(), b.h.absolutePos(pos), block.getDefaultState(), b.player, ItemStack.EMPTY);
    }

    private static void card(Bench b, PortPlate plate, String type, Mode mode) {
        card(b, plate, type, CardSettings.DEFAULT.withMode(mode));
    }

    private static void card(Bench b, PortPlate plate, String type, CardSettings settings) {
        ItemStack card = Bench.stack(type + "_card", 1);
        CardItem.set(card, settings);
        if (type.equals("fluid") && settings.mode() != Mode.ACCESS && settings.mode() != Mode.STORE) {
            CardItem.setModules(card, List.of(Bench.stack("stack_module", 1)));
        }
        b.check(plate.fit(card), "could not fit " + type + " " + settings.mode());
    }

    private static PortPlate plate(Bench b, BlockPos block, EnumFacing side) {
        return (PortPlate) b.bundle(block.offset(side)).part(side.getOpposite());
    }

    private static ItemStack disk(Bench b, String name) {
        ItemStack stack = Bench.stack("refinedstorage:" + name, 1);
        // Refined Storage creates a disk's backing storage when the item first ticks in an inventory.
        stack.getItem().onUpdate(stack, b.h.getLevel(), b.player, 0, false);
        return stack;
    }
    private static void disks(Bench b) {
        var drive = (NetworkNodeDiskDrive) b.entity(DRIVE, TileDiskDrive.class).getNode();
        b.check(drive.getDisks().insertItem(0, disk(b, "storage_disk:3"), false).isEmpty(), "the disk did not go in");
        b.check(drive.getDisks().insertItem(1, disk(b, "fluid_storage_disk:0"), false).isEmpty(), "the fluid disk did not go in");
    }

    private static ItemStack named(int number) { return Stacks.of(net.minecraft.init.Items.PAPER).setStackDisplayName("Page " + number); }

    private static void keepPowered(Bench b, TileController controller, int until) {
        fill(controller);
        for (int tick = 20; tick <= until; tick += 20) {
            b.h.runAfterDelay(tick, () -> {
                b.energy(COMPUTER);
                fill(controller);
            });
        }
    }
    private static void fill(TileController controller) { controller.getEnergy().setStored(controller.getEnergy().getCapacity()); }

    private static long size(@Nullable Object s) { return s instanceof ItemStack item ? item.getCount() : s instanceof FluidStack fluid ? fluid.amount : 0; }
    private static long put(INetwork rs, Object what, int amount) {
        return amount - size(what instanceof ItemStack item ? rs.insertItem(item, amount, Action.PERFORM) : rs.insertFluid((FluidStack) what, amount, Action.PERFORM));
    }
    private static long take(INetwork rs, Object what, int amount) {
        return size(what instanceof ItemStack item ? rs.extractItem(item, amount, EXACT, Action.PERFORM) : rs.extractFluid((FluidStack) what, amount, EXACT, Action.PERFORM));
    }
    private static long held(INetwork rs, Object what) {
        return size(what instanceof ItemStack item ? rs.getItemStorageCache().getList().get(item, EXACT) : rs.getFluidStorageCache().getList().get((FluidStack) what, EXACT));
    }

    private static void partialMoves(Bench b, INetwork rs, ResKey stone, ResKey water) {
        var neighbour = Platform.GET.neighbour(b.h.getLevel(), b.h.absolutePos(INTERFACE), EnumFacing.NORTH);
        var items = neighbour.items();
        var fluids = neighbour.fluids();
        b.check(items != null && items.foreign() && fluids != null && fluids.foreign(), "the Interface does not expose network storage");

        b.same(items.take(stone::equals, 4, (key, amount, commit) -> commit ? 1 : amount), 1, "the sink took less than it offered");
        b.same(held(rs, STONE), 9_999, "only what the sink accepted left storage");
        b.same(items.fill(stone, 4, (key, amount, commit) -> commit ? 1 : amount), 1, "the source gave less than it offered");
        b.same(held(rs, STONE), 10_000, "only what the source gave entered storage");
        b.same(items.move(fluids, stone::equals, 4), 0, "an item did not go into the fluid port");
        b.check(items.fillAll(List.of(items), List.of(fluids), List.of(new ResAmount(stone, 1), new ResAmount(water, 1))), "mixed batch did not fit");
        b.same(items.extract(stone, 1, true), 1, "undo mixed batch item");
        b.same(fluids.extract(water, 1, true), 1, "undo mixed batch fluid");

        BlockPos barrel = INTERFACE.west(2);
        b.h.setBlock(barrel, Blocks.BARREL);
        var plain = Platform.GET.neighbour(b.h.getLevel(), b.h.absolutePos(barrel), EnumFacing.UP).items();
        b.check(plain != null, "barrel handler missing");
        b.check(plain.fillAll(List.of(plain), List.of(fluids), List.of(new ResAmount(stone, 1), new ResAmount(water, 1))), "mixed handler and network batch did not fit");
        b.same(plain.extract(stone, 1, true), 1, "undo barrel batch item");
        b.same(fluids.extract(water, 1, true), 1, "undo network batch fluid");
    }

    private static void ring(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer computer = b.computer(COMPUTER, "ssd");
        b.machine("switch_8", HUB, EnumFacing.NORTH);
        b.fine(b.cable(CableType.POWER, -1, COMPUTER, EnumFacing.DOWN, HUB, EnumFacing.UP));
        b.fine(b.cable(COMPUTER, EnumFacing.DOWN, HUB, EnumFacing.UP));
        b.machine("fabricator", FABRICATOR, EnumFacing.NORTH);
        b.machine("fluid_tank", TANK, EnumFacing.NORTH);
        b.fine(b.cable(HUB, EnumFacing.WEST, FABRICATOR, EnumFacing.EAST));
        b.fine(b.cable(HUB, EnumFacing.NORTH, TANK, EnumFacing.SOUTH));

        set(b, INTERFACE, "interface");
        set(b, DRIVE, "disk_drive");
        set(b, CONTROLLER, "controller");
        set(b, EXTERNAL, "external_storage", EnumFacing.WEST);
        for (int i = 3; i <= 6; i++) set(b, INTERFACE.east(i), "cable");
        for (int i = 1; i < 6; i++) if (i != 2) set(b, EXTERNAL.south(i), "cable");
        // In this version one takes either items or fluids.
        set(b, WET, "external_storage", EnumFacing.WEST);
        ((NetworkNodeExternalStorage) b.entity(WET, TileExternalStorage.class).getNode()).setType(IType.FLUIDS);

        TileController controller = b.entity(CONTROLLER, TileController.class);
        keepPowered(b, controller, 620);

        b.fine(b.cable(HUB, EnumFacing.SOUTH, INTERFACE, EnumFacing.NORTH));
        b.fine(b.cable(HUB, EnumFacing.EAST, EXTERNAL, EnumFacing.WEST));
        b.fine(b.cable(HUB, EnumFacing.EAST, WET, EnumFacing.WEST));
        PortPlate store = plate(b, INTERFACE, EnumFacing.NORTH);
        PortPlate access = plate(b, EXTERNAL, EnumFacing.WEST);
        card(b, access, "item", Mode.ACCESS);
        card(b, plate(b, WET, EnumFacing.WEST), "fluid", Mode.ACCESS);

        var filter = (IItemHandlerModifiable) ((NetworkNodeInterface) b.entity(INTERFACE, TileInterface.class).getNode()).getExportFilterItems();
        ItemStack book = ItemEnchantedBook.getEnchantedItemStack(new EnchantmentData(Enchantments.UNBREAKING, 2));
        ResKey stone = b.key("minecraft:stone");
        ResKey cobblestone = b.key("minecraft:cobblestone");
        ResKey water = Keys.in(Levels.registryAccess(h.getLevel())).of(Fluids.WATER, DataComponentPatch.EMPTY);
        var external = (NetworkNodeExternalStorage) b.entity(EXTERNAL, TileExternalStorage.class).getNode();
        external.setPriority(-100);
        ResKey lava = Keys.in(Levels.registryAccess(h.getLevel())).of(Fluids.LAVA, DataComponentPatch.EMPTY);
        h.runAfterDelay(10, () -> {
            disks(b);
            Network n = b.network(computer);
            b.same(n.insert(null, 0, lava, 10_000, true), 10_000, "local lava inserted");
            b.same(n.insert(null, 0, cobblestone, 10_000, true), 10_000, "local cobblestone inserted");
            for (int i = 0; i < 600; i++) b.same(n.insert(null, 0, b.key(named(i)), 1, true), 1, "local named paper " + i);
            INetwork rs = controller;
            b.same(put(rs, STONE, 10_000), 10_000, "stone in the Refined Storage disk");
            b.same(put(rs, WATER, 12_000), 12_000, "water in the Refined Storage disk");
            b.same(put(rs, book, 1), 1, "enchanted book in the Refined Storage disk");
            b.same(put(rs, PLANKS, 2), 2, "planks in the Refined Storage disk");
            partialMoves(b, rs, stone, water);
            for (int i = 0; i < 10_000; i++) {
                b.same(put(rs, named(i + 600), 1), 1, "Refined Storage named paper " + i);
            }
            card(b, store, "item", Mode.STORE);
            card(b, store, "fluid", Mode.STORE);
        });
        h.runAfterDelay(55, () -> {
            Network n = b.network(computer);
            INetwork rs = controller;
            b.same(n.count(stone), 10_000, "stone seen through the Interface");
            b.same(n.count(water), 12_000, "water seen through the Interface");
            b.same(n.count(b.key(book)), 1, "enchanted book seen through the Interface");
            b.same(n.count(b.key(named(10_599))), 1, "named paper seen through the Interface");
            b.same(held(rs, LAVA), 10_000, "lava seen through External Storage");
            b.same(n.count(lava), 10_000, "local lava counted once");
            b.same(held(rs, COBBLESTONE), 10_000, "cobblestone seen through External Storage");
            b.same(held(rs, named(599)), 1, "more than 512 kinds through External Storage");
            b.same(n.count(cobblestone), 10_000, "local cobblestone counted once");
            b.same(n.ownCount(stone), 0, "the stone remains Refined Storage's");
            b.same(take(rs, COBBLESTONE, 1), 1, "take through External Storage");
            b.same(n.extract(null, 0, stone, 1, true), 1, "take through the Interface");
            b.same(held(rs, STONE), 9_999, "stone remaining");
            ItemStack stick = CardsTests.stick(b, "minecraft:stick", 4, true, "", List.of(), "minecraft:oak_planks", 2);
            b.check(RecipeFiles.install(n, Levels.registryAccess(h.getLevel()), stick), "could not install the stick recipe");
            CardsTests.start(b, n, b.key("minecraft:stick"), 4);
        });
        h.runAfterDelay(57, () -> {
            INetwork rs = controller;
            external.setPriority(100);
            rs.getItemStorageCache().sort();
            b.same(put(rs, COBBLESTONE, 1), 1, "put through External Storage");
            b.same(b.network(computer).count(cobblestone), 10_000, "local cobblestone after putting");
            external.setPriority(-100);
            rs.getItemStorageCache().sort();
        });
        h.runAfterDelay(60, () -> b.same(take(controller, COBBLESTONE, 1), 1, "take after putting"));
        for (int delay = 80; delay <= 480; delay += 40) {
            int tick = delay;
            h.runAfterDelay(delay, () -> {
                Network n = b.network(computer);
                INetwork rs = controller;
                b.same(n.count(stone), 9_999, "stone through the ring at tick " + tick);
                b.same(n.count(cobblestone), 9_999, "cobblestone through the ring at tick " + tick);
                b.same(held(rs, COBBLESTONE), 9_999, "Refined Storage cobblestone through the ring at tick " + tick);
                b.same(n.extract(null, 0, stone, 1, true), 1, "stone moved through the ring");
                b.same(n.insert(null, 0, stone, 1, true), 1, "stone returned through the Interface");
                b.same(held(rs, STONE), 9_999, "stone on the Refined Storage disk");
                b.same(take(rs, COBBLESTONE, 1), 1, "cobblestone moved through the ring");
                b.same(n.insert(null, 0, cobblestone, 1, true), 1, "cobblestone returned to Siliconics");
            });
        }
        h.runAfterDelay(490, () -> {
            b.same(held(controller, PLANKS), 0, "only the Refined Storage planks were used");
            b.same(b.network(computer).count(b.key("minecraft:stick")), 4, "sticks made from Refined Storage planks");
            access.takeLast();
            filter.setStackInSlot(0, Stacks.of(Items.GOLD_INGOT));
        });
        h.runAfterDelay(550, () -> {
            b.same(held(controller, COBBLESTONE), 0, "removed Access card");
            b.check(b.network(computer).count(stone) <= 1, "a configured Interface exposes the whole storage");
            filter.setStackInSlot(0, ItemStack.EMPTY);
            card(b, access, "item", Mode.ACCESS);
        });
        h.runAfterDelay(595, () -> {
            b.same(b.network(computer).count(stone), 9_999, "Interface restored");
            b.same(held(controller, COBBLESTONE), 9_999, "Access restored");
            h.setBlock(EXTERNAL.west(3), Blocks.AIR);
        });
        h.runAfterDelay(630, () -> {
            b.same(held(controller, COBBLESTONE), 0, "cut Access cable");
            controller.getEnergy().setStored(0);
        });
        h.runAfterDelay(660, () -> {
            b.same(b.network(computer).count(stone), 0, "unpowered network");
            fill(controller);
        });
        h.runAfterDelay(695, () -> {
            b.same(b.network(computer).count(stone), 9_999, "network restored");
            h.setBlock(INTERFACE, Blocks.AIR);
        });
        h.runAfterDelay(735, () -> {
            b.same(b.network(computer).count(stone), 0, "broken Interface");
            h.succeed();
        });
    }

    private static void modes(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer computer = b.computer(COMPUTER, "ssd");
        b.machine("switch_8", HUB, EnumFacing.NORTH);
        b.fine(b.cable(CableType.POWER, -1, COMPUTER, EnumFacing.DOWN, HUB, EnumFacing.UP));
        b.fine(b.cable(COMPUTER, EnumFacing.DOWN, HUB, EnumFacing.UP));
        b.machine("fluid_tank", TANK, EnumFacing.NORTH);
        b.fine(b.cable(HUB, EnumFacing.NORTH, TANK, EnumFacing.SOUTH));
        set(b, INTERFACE, "interface");
        set(b, DRIVE, "disk_drive");
        set(b, CONTROLLER, "controller");
        TileController controller = b.entity(CONTROLLER, TileController.class);
        keepPowered(b, controller, 240);

        b.fine(b.cable(HUB, EnumFacing.SOUTH, INTERFACE, EnumFacing.NORTH));
        PortPlate plate = plate(b, INTERFACE, EnumFacing.NORTH);
        ResKey stone = b.key("minecraft:stone");
        ResKey water = Keys.in(Levels.registryAccess(h.getLevel())).of(Fluids.WATER, DataComponentPatch.EMPTY);
        h.runAfterDelay(10, () -> {
            disks(b);
            b.same(put(controller, STONE, 4), 4, "stone to import");
            b.same(put(controller, WATER, 4_000), 4_000, "water to import");
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.IMPORT).withFilter(List.of(stone)));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.IMPORT).withFilter(List.of(water)));
        });
        h.runAfterDelay(60, () -> {
            Network n = b.network(computer);
            b.same(n.count(stone), 4, "stone imported (" + plate.why(0) + ")");
            b.same(n.count(water), 4_000, "water imported (" + plate.why(1) + ")");
            plate.takeLast();
            plate.takeLast();
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.EXPORT).withFilter(List.of(stone)));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.EXPORT).withFilter(List.of(water)));
        });
        h.runAfterDelay(110, () -> {
            b.same(held(controller, STONE), 4, "stone exported");
            b.same(held(controller, WATER), 4_000, "water exported");
            plate.takeLast();
            plate.takeLast();
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(stone)).withAmount(2));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(water)).withAmount(2_000));
        });
        h.runAfterDelay(160, () -> {
            b.same(held(controller, STONE), 2, "excess stone removed");
            b.same(held(controller, WATER), 2_000, "excess water removed");
            plate.takeLast();
            plate.takeLast();
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(stone)).withAmount(3));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(water)).withAmount(3_000));
        });
        h.runAfterDelay(220, () -> {
            b.same(held(controller, STONE), 3, "missing stone filled (" + plate.why(0) + ")");
            b.same(held(controller, WATER), 3_000, "missing water filled (" + plate.why(1) + ")");
            h.succeed();
        });
    }
}

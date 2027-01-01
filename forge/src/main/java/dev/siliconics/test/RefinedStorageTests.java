package dev.siliconics.test;

import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.apiimpl.API;
import com.refinedmods.refinedstorage.apiimpl.network.node.ExternalStorageNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.InterfaceNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.diskdrive.DiskDriveNetworkNode;
import com.refinedmods.refinedstorage.block.BaseBlock;
import com.refinedmods.refinedstorage.blockentity.config.IType;
import com.refinedmods.refinedstorage.energy.BaseEnergyStorage;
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
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.siliconics.mc.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandlerModifiable;

public final class RefinedStorageTests {
    private static final BlockPos HUB = new BlockPos(5, 1, 10);
    private static final BlockPos COMPUTER = HUB.above(3);
    private static final BlockPos INTERFACE = HUB.south(6);
    private static final BlockPos EXTERNAL = HUB.east(6);
    private static final BlockPos DRIVE = INTERFACE.east();
    private static final BlockPos CONTROLLER = INTERFACE.east(2);
    private static final BlockPos FABRICATOR = HUB.west(3);
    private static final BlockPos TANK = HUB.north(3);
    private static final ItemStack STONE = new ItemStack(Items.STONE);
    private static final ItemStack COBBLESTONE = new ItemStack(Items.COBBLESTONE);
    private static final ItemStack PLANKS = new ItemStack(Items.OAK_PLANKS);
    private static final FluidStack WATER = new FluidStack(Fluids.WATER, 1);
    private static final FluidStack LAVA = new FluidStack(Fluids.LAVA, 1);

    public static void register() {
        SharedGameTests.add("refinedStorageNetworkRing", 780, RefinedStorageTests::ring);
        SharedGameTests.add("refinedStorageCardModes", 260, RefinedStorageTests::modes);
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation("refinedstorage:" + name)).orElseThrow().defaultBlockState();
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

    private static PortPlate plate(Bench b, BlockPos block, Direction side) {
        return (PortPlate) b.bundle(block.relative(side)).part(side.getOpposite());
    }

    private static ItemStack disk(Bench b, String name) {
        ItemStack stack = Bench.stack("refinedstorage:" + name, 1);
        // Refined Storage makes a disk's backing storage when the item first ticks in an inventory.
        stack.getItem().inventoryTick(stack, b.h.getLevel(), b.player, 0, false);
        return stack;
    }

    private static void disks(Bench b) {
        IItemHandlerModifiable disks = (IItemHandlerModifiable) node(b, DRIVE, DiskDriveNetworkNode.class).getDisks();
        disks.setStackInSlot(0, disk(b, "64k_storage_disk"));
        disks.setStackInSlot(1, disk(b, "64k_fluid_storage_disk"));
    }

    private static <N> N node(Bench b, BlockPos at, Class<N> type) {
        return type.cast(API.instance().getNetworkNodeManager(b.h.getLevel()).getNode(b.h.absolutePos(at)));
    }

    /** Refined Storage looks for new blocks when a player places one, which nobody does here. */
    private static void join(Bench b) { root(b).getNodeGraph().invalidate(Action.PERFORM, b.h.getLevel(), b.h.absolutePos(CONTROLLER)); }

    private static INetwork root(Bench b) { return API.instance().getNetworkManager(b.h.getLevel()).getNetwork(b.h.absolutePos(CONTROLLER)); }

    private static ItemStack named(int number) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Page " + number));
        return stack;
    }

    private static void power(Bench b, int amount) { ((BaseEnergyStorage) root(b).getEnergyStorage()).setStored(amount); }

    private static void keepPowered(Bench b, int until) {
        power(b, 32_000);
        for (int tick = 20; tick <= until; tick += 20) {
            b.h.runAfterDelay(tick, () -> {
                b.energy(COMPUTER);
                power(b, 32_000);
            });
        }
    }

    private static long put(INetwork network, ItemStack thing, int amount) { return amount - network.insertItem(thing, amount, Action.PERFORM).getCount(); }
    private static long put(INetwork network, FluidStack thing, int amount) { return amount - network.insertFluid(thing, amount, Action.PERFORM).getAmount(); }
    private static long take(INetwork network, ItemStack thing, int amount) { return network.extractItem(thing, amount, Action.PERFORM).getCount(); }
    private static long held(INetwork network, ItemStack thing) { return network.getItemStorageCache().getList().getCount(thing); }
    private static long held(INetwork network, FluidStack thing) { return network.getFluidStorageCache().getList().getCount(thing); }

    private static void partialMoves(Bench b, INetwork rs, ResKey stone, ResKey water) {
        var neighbour = Platform.GET.neighbour(b.h.getLevel(), b.h.absolutePos(INTERFACE), Direction.NORTH);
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
        b.h.setBlock(barrel, Blocks.BARREL.defaultBlockState());
        var plain = Platform.GET.neighbour(b.h.getLevel(), b.h.absolutePos(barrel), Direction.UP).items();
        b.check(plain != null, "barrel handler missing");
        b.check(plain.fillAll(List.of(plain), List.of(fluids), List.of(new ResAmount(stone, 1), new ResAmount(water, 1))), "mixed handler and network batch did not fit");
        b.same(plain.extract(stone, 1, true), 1, "undo barrel batch item");
        b.same(fluids.extract(water, 1, true), 1, "undo network batch fluid");
    }

    private static void ring(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer computer = b.computer(COMPUTER, "ssd");
        b.machine("switch_8", HUB, Direction.NORTH);
        b.fine(b.cable(CableType.POWER, -1, COMPUTER, Direction.DOWN, HUB, Direction.UP));
        b.fine(b.cable(COMPUTER, Direction.DOWN, HUB, Direction.UP));
        b.machine("fabricator", FABRICATOR, Direction.NORTH);
        b.machine("fluid_tank", TANK, Direction.NORTH);
        b.fine(b.cable(HUB, Direction.WEST, FABRICATOR, Direction.EAST));
        b.fine(b.cable(HUB, Direction.NORTH, TANK, Direction.SOUTH));

        h.setBlock(INTERFACE, block("interface"));
        h.setBlock(DRIVE, block("disk_drive"));
        h.setBlock(CONTROLLER, block("controller"));
        BlockState external = block("external_storage");
        h.setBlock(EXTERNAL, external.setValue(((BaseBlock) external.getBlock()).getDirection().getProperty(), Direction.WEST));
        for (int i = 3; i <= 6; i++) h.setBlock(INTERFACE.east(i), block("cable"));
        for (int i = 1; i < 6; i++) h.setBlock(EXTERNAL.south(i), block("cable"));

        join(b);
        keepPowered(b, 620);

        b.fine(b.cable(HUB, Direction.SOUTH, INTERFACE, Direction.NORTH));
        b.fine(b.cable(HUB, Direction.EAST, EXTERNAL, Direction.WEST));
        PortPlate store = plate(b, INTERFACE, Direction.NORTH);
        PortPlate access = plate(b, EXTERNAL, Direction.WEST);
        card(b, access, "item", Mode.ACCESS);
        card(b, access, "fluid", Mode.ACCESS);

        // What the Interface is told to keep ready.
        IItemHandlerModifiable setting = (IItemHandlerModifiable) node(b, INTERFACE, InterfaceNetworkNode.class).getExportFilterItems();
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(Enchantments.UNBREAKING, 2);
        ResKey stone = b.key("minecraft:stone");
        ResKey cobblestone = b.key("minecraft:cobblestone");
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, dev.siliconics.mc.DataComponentPatch.EMPTY);
        var config = node(b, EXTERNAL, ExternalStorageNetworkNode.class);
        config.setPriority(-100);
        ResKey lava = Keys.in(h.getLevel().registryAccess()).of(Fluids.LAVA, dev.siliconics.mc.DataComponentPatch.EMPTY);
        h.runAfterDelay(10, () -> {
            disks(b);
            Network n = b.network(computer);
            b.same(n.insert(null, 0, lava, 10_000, true), 10_000, "local lava inserted");
            b.same(n.insert(null, 0, cobblestone, 10_000, true), 10_000, "local cobblestone inserted");
            for (int i = 0; i < 600; i++) b.same(n.insert(null, 0, b.key(named(i)), 1, true), 1, "local named paper " + i);
            INetwork rs = root(b);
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
            INetwork rs = root(b);
            b.same(n.count(stone), 10_000, "stone seen through the Interface");
            b.same(n.count(water), 12_000, "water seen through the Interface");
            b.same(n.count(b.key(book)), 1, "enchanted book seen through the Interface");
            b.same(n.count(b.key(named(10_599))), 1, "named paper seen through the Interface");
            b.same(n.count(lava), 10_000, "local lava counted once");
            b.same(held(rs, COBBLESTONE), 10_000, "cobblestone seen through External Storage");
            b.same(held(rs, named(599)), 1, "more than 512 kinds through External Storage");
            b.same(n.count(cobblestone), 10_000, "local cobblestone counted once");
            b.same(n.ownCount(stone), 0, "the stone remains Refined Storage's");
            b.same(take(rs, COBBLESTONE, 1), 1, "take through External Storage");
            b.same(n.extract(null, 0, stone, 1, true), 1, "take through the Interface");
            b.same(held(rs, STONE), 9_999, "stone remaining");
            ItemStack stick = CardsTests.stick(b, "minecraft:stick", 4, true, "", List.of(), "minecraft:oak_planks", 2);
            b.check(RecipeFiles.install(n, h.getLevel().registryAccess(), stick), "could not install the stick recipe");
            CardsTests.start(b, n, b.key("minecraft:stick"), 4);
        });
        h.runAfterDelay(57, () -> {
            INetwork rs = root(b);

            config.setPriority(100);
            b.same(put(rs, COBBLESTONE, 1), 1, "put through External Storage");
            b.same(b.network(computer).count(cobblestone), 10_000, "local cobblestone after putting");
            config.setPriority(-100);
        });
        h.runAfterDelay(60, () -> {
            b.same(take(root(b), COBBLESTONE, 1), 1, "take after putting");
            // This version shows either the items or the fluids behind an External Storage.
            config.setType(IType.FLUIDS);
        });
        h.runAfterDelay(66, () -> {
            b.same(held(root(b), LAVA), 10_000, "lava seen through External Storage");
            b.same(b.network(computer).count(lava), 10_000, "local lava counted once");
            b.same(held(root(b), COBBLESTONE), 0, "items through an External Storage for fluids");
            b.same(root(b).extractFluid(LAVA, 100, Action.PERFORM).getAmount(), 100, "lava taken through External Storage");
            b.same(b.network(computer).count(lava), 9_900, "local lava left");
            config.setType(IType.ITEMS);
        });
        for (int delay = 80; delay <= 480; delay += 40) {
            int tick = delay;
            h.runAfterDelay(delay, () -> {
                Network n = b.network(computer);
                INetwork rs = root(b);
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
            b.same(held(root(b), PLANKS), 0, "only the Refined Storage planks were used");
            b.same(b.network(computer).count(b.key("minecraft:stick")), 4, "sticks made from Refined Storage planks");
            access.takeLast();
            access.takeLast();
            setting.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        });
        h.runAfterDelay(550, () -> {
            b.same(held(root(b), COBBLESTONE), 0, "removed Access card");
            b.check(b.network(computer).count(stone) <= 1, "a configured Interface exposes the whole storage");
            setting.setStackInSlot(0, ItemStack.EMPTY);
            card(b, access, "item", Mode.ACCESS);
        });
        h.runAfterDelay(595, () -> {
            b.same(b.network(computer).count(stone), 9_999, "Interface restored");
            b.same(held(root(b), COBBLESTONE), 9_999, "Access restored");
            h.setBlock(EXTERNAL.west(3), Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(630, () -> {
            b.same(held(root(b), COBBLESTONE), 0, "cut Access cable");
            power(b, 0);
        });
        h.runAfterDelay(660, () -> {
            b.same(b.network(computer).count(stone), 0, "unpowered network");
            power(b, 32_000);
        });
        h.runAfterDelay(695, () -> {
            b.same(b.network(computer).count(stone), 9_999, "network restored");
            h.setBlock(INTERFACE, Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(735, () -> {
            b.same(b.network(computer).count(stone), 0, "broken Interface");
            h.succeed();
        });
    }

    private static void modes(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer computer = b.computer(COMPUTER, "ssd");
        b.machine("switch_8", HUB, Direction.NORTH);
        b.fine(b.cable(CableType.POWER, -1, COMPUTER, Direction.DOWN, HUB, Direction.UP));
        b.fine(b.cable(COMPUTER, Direction.DOWN, HUB, Direction.UP));
        b.machine("fluid_tank", TANK, Direction.NORTH);
        b.fine(b.cable(HUB, Direction.NORTH, TANK, Direction.SOUTH));
        h.setBlock(INTERFACE, block("interface"));
        h.setBlock(DRIVE, block("disk_drive"));
        h.setBlock(CONTROLLER, block("controller"));
        join(b);
        keepPowered(b, 240);

        b.fine(b.cable(HUB, Direction.SOUTH, INTERFACE, Direction.NORTH));
        PortPlate plate = plate(b, INTERFACE, Direction.NORTH);
        ResKey stone = b.key("minecraft:stone");
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, dev.siliconics.mc.DataComponentPatch.EMPTY);
        h.runAfterDelay(10, () -> {
            disks(b);
            b.same(put(root(b), STONE, 4), 4, "stone to import");
            b.same(put(root(b), WATER, 4_000), 4_000, "water to import");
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
            b.same(held(root(b), STONE), 4, "stone exported");
            b.same(held(root(b), WATER), 4_000, "water exported");
            plate.takeLast();
            plate.takeLast();
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(stone)).withAmount(2));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(water)).withAmount(2_000));
        });
        h.runAfterDelay(160, () -> {
            b.same(held(root(b), STONE), 2, "excess stone removed");
            b.same(held(root(b), WATER), 2_000, "excess water removed");
            plate.takeLast();
            plate.takeLast();
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(stone)).withAmount(3));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(water)).withAmount(3_000));
        });
        h.runAfterDelay(220, () -> {
            b.same(held(root(b), STONE), 3, "missing stone filled (" + plate.why(0) + ")");
            b.same(held(root(b), WATER), 3_000, "missing water filled (" + plate.why(1) + ")");
            h.succeed();
        });
    }
}

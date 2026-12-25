package dev.siliconics.test;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.energy.EnergyStorage;
import com.refinedmods.refinedstorage.api.network.impl.node.externalstorage.ExternalStorageNetworkNode;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.ResourceKey;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.common.controller.ControllerBlockEntity;
import com.refinedmods.refinedstorage.common.iface.InterfaceBlockEntity;
import com.refinedmods.refinedstorage.common.iface.InterfaceContainerMenu;
import com.refinedmods.refinedstorage.common.storage.diskdrive.AbstractDiskDriveBlockEntity;
import com.refinedmods.refinedstorage.common.storage.externalstorage.AbstractExternalStorageBlockEntity;
import com.refinedmods.refinedstorage.common.support.AbstractDirectionalCableBlock;
import com.refinedmods.refinedstorage.common.support.resource.FluidResource;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.material.Fluids;

public final class RefinedStorageTests {
    private static final BlockPos HUB = new BlockPos(5, 1, 10);
    private static final BlockPos COMPUTER = HUB.above(3);
    private static final BlockPos INTERFACE = HUB.south(6);
    private static final BlockPos EXTERNAL = HUB.east(6);
    private static final BlockPos DRIVE = INTERFACE.east();
    private static final BlockPos CONTROLLER = INTERFACE.east(2);
    private static final BlockPos FABRICATOR = HUB.west(3);
    private static final BlockPos TANK = HUB.north(3);
    private static final ItemResource STONE = new ItemResource(Items.STONE);
    private static final ItemResource COBBLESTONE = new ItemResource(Items.COBBLESTONE);
    private static final ItemResource PLANKS = new ItemResource(Items.OAK_PLANKS);
    private static final FluidResource WATER = new FluidResource(Fluids.WATER);
    private static final FluidResource LAVA = new FluidResource(Fluids.LAVA);

    public static void register() {
        SharedGameTests.add("refinedStorageNetworkRing", 780, RefinedStorageTests::ring);
        SharedGameTests.add("refinedStorageCardModes", 260, RefinedStorageTests::modes);
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("refinedstorage:" + name)).orElseThrow().defaultBlockState();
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
        // Refined Storage creates a disk's backing storage when the item first ticks in an inventory.
        stack.getItem().inventoryTick(stack, b.h.getLevel(), b.player, 0, false);
        return stack;
    }

    /** Once the network is there: Refined Storage 2 does not look at a disk put into a drive before that. */
    private static void disks(Bench b, AbstractDiskDriveBlockEntity drive) {
        drive.getDiskInventory().setItem(0, disk(b, "64k_storage_disk"));
        drive.getDiskInventory().setItem(1, disk(b, "64b_fluid_storage_disk"));
    }

    private static StorageNetworkComponent root(InterfaceBlockEntity iface) {
        return iface.getContainerProvider().getContainers().iterator().next().getNode().getNetwork()
                .getComponent(StorageNetworkComponent.class);
    }

    private static ItemStack named(int number) {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Page " + number));
        return stack;
    }

    private static void keepPowered(Bench b, EnergyStorage controller, int until) {
        controller.receive(Long.MAX_VALUE, Action.EXECUTE);
        for (int tick = 20; tick <= until; tick += 20) {
            b.h.runAfterDelay(tick, () -> {
                b.energy(COMPUTER);
                controller.receive(Long.MAX_VALUE, Action.EXECUTE);
            });
        }
    }

    private static long put(StorageNetworkComponent storage, ResourceKey key, long amount) {
        return storage.insert(key, amount, Action.EXECUTE, Actor.EMPTY);
    }

    private static long take(StorageNetworkComponent storage, ResourceKey key, long amount) {
        return storage.extract(key, amount, Action.EXECUTE, Actor.EMPTY);
    }

    private static void partialMoves(Bench b, StorageNetworkComponent rs, ResKey stone, ResKey water) {
        var neighbour = Platform.GET.neighbour(b.h.getLevel(), b.h.absolutePos(INTERFACE), Direction.NORTH);
        var items = neighbour.items();
        var fluids = neighbour.fluids();
        b.check(items != null && items.foreign() && fluids != null && fluids.foreign(), "the Interface does not expose network storage");

        b.same(items.take(stone::equals, 4, (key, amount, commit) -> commit ? 1 : amount), 1, "the sink took less than it offered");
        b.same(rs.get(STONE), 9_999, "only what the sink accepted left storage");
        b.same(items.fill(stone, 4, (key, amount, commit) -> commit ? 1 : amount), 1, "the source gave less than it offered");
        b.same(rs.get(STONE), 10_000, "only what the source gave entered storage");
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
        h.setBlock(EXTERNAL, ((AbstractDirectionalCableBlock) block("external_storage").getBlock()).rotated(Direction.WEST));
        for (int i = 3; i <= 6; i++) h.setBlock(INTERFACE.east(i), block("cable"));
        for (int i = 1; i < 6; i++) h.setBlock(EXTERNAL.south(i), block("cable"));

        var drive = b.entity(DRIVE, AbstractDiskDriveBlockEntity.class);
        var controller = b.entity(CONTROLLER, ControllerBlockEntity.class).getEnergyStorage();
        var iface = b.entity(INTERFACE, InterfaceBlockEntity.class);
        keepPowered(b, controller, 620);

        b.fine(b.cable(HUB, Direction.SOUTH, INTERFACE, Direction.NORTH));
        b.fine(b.cable(HUB, Direction.EAST, EXTERNAL, Direction.WEST));
        PortPlate store = plate(b, INTERFACE, Direction.NORTH);
        PortPlate access = plate(b, EXTERNAL, Direction.WEST);
        card(b, access, "item", Mode.ACCESS);
        card(b, access, "fluid", Mode.ACCESS);

        var menu = (InterfaceContainerMenu) iface.createMenu(1, b.player.getInventory(), b.player);
        var setting = menu.getResourceSlots().getFirst();
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.enchant(h.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.UNBREAKING), 2);
        ResKey stone = b.key("minecraft:stone");
        ResKey cobblestone = b.key("minecraft:cobblestone");
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, net.minecraft.core.component.DataComponentPatch.EMPTY);
        var external = b.entity(EXTERNAL, AbstractExternalStorageBlockEntity.class);
        var externalNode = (ExternalStorageNetworkNode) external.getContainerProvider().getContainers().iterator().next().getNode();
        var config = externalNode.getStorageConfiguration();
        config.setInsertPriority(-100);
        ResKey lava = Keys.in(h.getLevel().registryAccess()).of(Fluids.LAVA, net.minecraft.core.component.DataComponentPatch.EMPTY);
        h.runAfterDelay(10, () -> {
            disks(b, drive);
            Network n = b.network(computer);
            b.same(n.insert(null, 0, lava, 10_000, true), 10_000, "local lava inserted");
            b.same(n.insert(null, 0, cobblestone, 10_000, true), 10_000, "local cobblestone inserted");
            for (int i = 0; i < 600; i++) b.same(n.insert(null, 0, b.key(named(i)), 1, true), 1, "local named paper " + i);
            StorageNetworkComponent rs = root(iface);
            b.same(put(rs, STONE, 10_000), 10_000, "stone in the Refined Storage disk");
            b.same(put(rs, WATER, 12_000), 12_000, "water in the Refined Storage disk");
            b.same(put(rs, ItemResource.ofItemStack(book), 1), 1, "enchanted book in the Refined Storage disk");
            b.same(put(rs, PLANKS, 2), 2, "planks in the Refined Storage disk");
            partialMoves(b, rs, stone, water);
            for (int i = 0; i < 10_000; i++) {
                b.same(put(rs, ItemResource.ofItemStack(named(i + 600)), 1), 1, "Refined Storage named paper " + i);
            }
            card(b, store, "item", Mode.STORE);
            card(b, store, "fluid", Mode.STORE);
        });
        h.runAfterDelay(55, () -> {
            Network n = b.network(computer);
            StorageNetworkComponent rs = root(iface);
            b.same(n.count(stone), 10_000, "stone seen through the Interface");
            b.same(n.count(water), 12_000, "water seen through the Interface");
            b.same(n.count(b.key(book)), 1, "enchanted book seen through the Interface");
            b.same(n.count(b.key(named(10_599))), 1, "named paper seen through the Interface");
            b.same(rs.get(LAVA), 10_000, "lava seen through External Storage");
            b.same(n.count(lava), 10_000, "local lava counted once");
            b.same(rs.get(COBBLESTONE), 10_000, "cobblestone seen through External Storage");
            b.same(rs.get(ItemResource.ofItemStack(named(599))), 1, "more than 512 kinds through External Storage");
            b.same(n.count(cobblestone), 10_000, "local cobblestone counted once");
            b.same(n.ownCount(stone), 0, "the stone remains Refined Storage's");
            b.same(take(rs, COBBLESTONE, 1), 1, "take through External Storage");
            b.same(n.extract(null, 0, stone, 1, true), 1, "take through the Interface");
            b.same(rs.get(STONE), 9_999, "stone remaining");
            ItemStack stick = CardsTests.stick(b, "minecraft:stick", 4, true, "", List.of(), "minecraft:oak_planks", 2);
            b.check(RecipeFiles.install(n, h.getLevel().registryAccess(), stick), "could not install the stick recipe");
            CardsTests.start(b, n, b.key("minecraft:stick"), 4);
        });
        h.runAfterDelay(57, () -> {
            var rs = root(iface);

            config.setInsertPriority(100);
            rs.sortSources();
            b.same(put(rs, COBBLESTONE, 1), 1, "put through External Storage");
            b.same(b.network(computer).count(cobblestone), 10_000, "local cobblestone after putting");
            config.setInsertPriority(-100);
            rs.sortSources();
        });
        h.runAfterDelay(60, () -> b.same(take(root(iface), COBBLESTONE, 1), 1, "take after putting"));
        // Refined Storage 2 looks at an External Storage again only about once a second.
        for (int delay = 80; delay <= 480; delay += 40) {
            int tick = delay;
            h.runAfterDelay(delay, () -> {
                Network n = b.network(computer);
                StorageNetworkComponent rs = root(iface);
                b.same(n.count(stone), 9_999, "stone through the ring at tick " + tick);
                b.same(n.count(cobblestone), 9_999, "cobblestone through the ring at tick " + tick);
                b.same(rs.get(COBBLESTONE), 9_999, "Refined Storage cobblestone through the ring at tick " + tick);
                b.same(n.extract(null, 0, stone, 1, true), 1, "stone moved through the ring");
                b.same(n.insert(null, 0, stone, 1, true), 1, "stone returned through the Interface");
                b.same(rs.get(STONE), 9_999, "stone on the Refined Storage disk");
                b.same(take(rs, COBBLESTONE, 1), 1, "cobblestone moved through the ring");
                b.same(n.insert(null, 0, cobblestone, 1, true), 1, "cobblestone returned to Siliconics");
            });
        }
        h.runAfterDelay(490, () -> {
            b.same(root(iface).get(PLANKS), 0, "only the Refined Storage planks were used");
            b.same(b.network(computer).count(b.key("minecraft:stick")), 4, "sticks made from Refined Storage planks");
            access.takeLast();
            access.takeLast();
            setting.change(new ResourceAmount(new ItemResource(Items.GOLD_INGOT), 1));
        });
        h.runAfterDelay(550, () -> {
            b.same(root(iface).get(COBBLESTONE), 0, "removed Access card");
            b.check(b.network(computer).count(stone) <= 1, "a configured Interface exposes the whole storage");
            setting.change((ResourceAmount) null);
            card(b, access, "item", Mode.ACCESS);
        });
        h.runAfterDelay(595, () -> {
            b.same(b.network(computer).count(stone), 9_999, "Interface restored");
            b.same(root(iface).get(COBBLESTONE), 9_999, "Access restored");
            h.setBlock(EXTERNAL.west(3), Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(630, () -> {
            b.same(root(iface).get(COBBLESTONE), 0, "cut Access cable");
            controller.extract(Long.MAX_VALUE, Action.EXECUTE);
        });
        h.runAfterDelay(660, () -> {
            b.same(b.network(computer).count(stone), 0, "unpowered network");
            controller.receive(Long.MAX_VALUE, Action.EXECUTE);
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
        var drive = b.entity(DRIVE, AbstractDiskDriveBlockEntity.class);
        var controller = b.entity(CONTROLLER, ControllerBlockEntity.class).getEnergyStorage();
        var iface = b.entity(INTERFACE, InterfaceBlockEntity.class);
        keepPowered(b, controller, 240);

        b.fine(b.cable(HUB, Direction.SOUTH, INTERFACE, Direction.NORTH));
        PortPlate plate = plate(b, INTERFACE, Direction.NORTH);
        ResKey stone = b.key("minecraft:stone");
        ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, net.minecraft.core.component.DataComponentPatch.EMPTY);
        h.runAfterDelay(10, () -> {
            disks(b, drive);
            b.same(put(root(iface), STONE, 4), 4, "stone to import");
            b.same(put(root(iface), WATER, 4_000), 4_000, "water to import");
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
            b.same(root(iface).get(STONE), 4, "stone exported");
            b.same(root(iface).get(WATER), 4_000, "water exported");
            plate.takeLast();
            plate.takeLast();
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(stone)).withAmount(2));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(water)).withAmount(2_000));
        });
        h.runAfterDelay(160, () -> {
            b.same(root(iface).get(STONE), 2, "excess stone removed");
            b.same(root(iface).get(WATER), 2_000, "excess water removed");
            plate.takeLast();
            plate.takeLast();
            card(b, plate, "item", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(stone)).withAmount(3));
            card(b, plate, "fluid", CardSettings.DEFAULT.withMode(Mode.STOCK).withFilter(List.of(water)).withAmount(3_000));
        });
        h.runAfterDelay(220, () -> {
            b.same(root(iface).get(STONE), 3, "missing stone filled (" + plate.why(0) + ")");
            b.same(root(iface).get(WATER), 3_000, "missing water filled (" + plate.why(1) + ")");
            h.succeed();
        });
    }
}

package dev.siliconics.test;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.logistics.BigItemStack;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.LogisticsManager;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/** Create's funnels, chutes and packages at a plate with an Access card, and a Store card on its Item Vault. */
public final class CreateTests {
    private static final BlockPos COMPUTER = new BlockPos(5, 1, 10), AT = new BlockPos(5, 1, 17);
    private static final int STORED = 1_000;

    private CreateTests() {}

    public static void register() {
        SophisticatedStorageTests.store("create:item_vault", 1_000);
        SharedGameTests.add("createVaultCountsOnce", 200, CreateTests::vaultCountsOnce);
        SharedGameTests.add("createFunnelTakesFromAccess", 220, CreateTests::funnelOut);
        SharedGameTests.add("createFunnelPutsIntoAccess", 160, CreateTests::funnelIn);
        SharedGameTests.add("createChuteTakesFromAccess", 300, CreateTests::chuteOut);
        SharedGameTests.add("createChutePutsIntoAccess", 300, CreateTests::chuteIn);
        for (CableType cable : List.of(CableType.CAT5E, CableType.CAT6A)) {
            String name = cable.name().toLowerCase(java.util.Locale.ROOT);
            SharedGameTests.add("createPackagesFromAccess_" + name, 400, h -> packages(h, cable));
            SharedGameTests.add("createPackagesIntoAccess_" + name, 260, h -> unpack(h, cable));
        }
        SharedGameTests.add("createBigOrderAmongManyKinds", 300, CreateTests::bigOrder);
        SharedGameTests.add("createOrderFromOneBigSlot", 200, CreateTests::bigSlot);
        SharedGameTests.add("createPackagerAfterAnotherBlock", 100, CreateTests::swapped);
        SharedGameTests.add("createPackageNeedsRoom", 120, CreateTests::fullStorage);
    }

    private static BlockState block(String name) {
        return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation("create:" + name)).orElseThrow().defaultBlockState();
    }

    /** A computer with stone, and a cable from it to a plate with a fast Access card on this side of a block. */
    private static Computer access(Bench b, BlockPos block, Direction side) { return access(b, block, side, CableType.CAT5E); }
    private static Computer access(Bench b, BlockPos block, Direction side, CableType cable) {
        Computer c = b.computer(COMPUTER, "ssd");
        b.h.onEachTick(() -> b.energy(COMPUTER));
        b.fine(b.cable(cable, -1, COMPUTER, Direction.SOUTH, block, side));
        CardsTests.fit(b, CardsTests.plate(b, block, side), CardsTests.card("item_card", CardsTests.mode(Mode.ACCESS), "stack_module", "stack_module", "stack_module", "stack_module"));
        return c;
    }

    private static long stored(Bench b, Computer c, Item item) { return b.network(c).count(b.key(new ItemStack(item))); }
    private static void put(Bench b, Computer c, Item item, long amount) {
        b.same(b.network(c).insert(null, 0, b.key(new ItemStack(item)), amount, true), amount, "stored at the start");
    }

    private static long lying(GameTestHelper h, Item item) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(AT)).inflate(6)).stream().map(ItemEntity::getItem)
                .filter(s -> s.is(item)).mapToLong(ItemStack::getCount).sum();
    }

    /** Two blocks of one Item Vault, with a Store card on each. */
    private static void vaultCountsOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "ssd");
        c.setItem(Computer.PCIE, Bench.stack("nic_10g", 1));
        b.h.onEachTick(() -> b.energy(COMPUTER));
        BlockPos one = AT, two = AT.east();
        for (BlockPos at : List.of(one, two)) h.setBlock(at, block("item_vault").setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
        h.runAfterDelay(20, () -> {
            SophisticatedStorageTests.fill(b, SophisticatedStorageTests.handler(h, one), Items.STONE, 100);
            b.same(SophisticatedStorageTests.held(SophisticatedStorageTests.handler(h, two), Items.STONE), 100, "stone in the other half, so the two are one vault");
            b.fine(b.cable(COMPUTER, Direction.SOUTH, one, Direction.NORTH));
            b.fine(b.cable(COMPUTER, Direction.EAST, two, Direction.NORTH));
            for (BlockPos at : List.of(one, two)) CardsTests.fit(b, CardsTests.plate(b, at, Direction.NORTH), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        });
        h.runAfterDelay(90, () -> {
            b.same(stored(b, c, Items.STONE), 100, "stone shown");
            b.same(b.network(c).extract(null, 0, b.key("minecraft:stone"), 1_000, false), 100, "stone promised");
            h.succeed();
        });
    }

    private static BlockState funnel(boolean extracting) {
        // It faces away from what it is on.
        BlockState out = block("andesite_funnel").setValue(BlockStateProperties.FACING, Direction.SOUTH);
        return out.setValue((BooleanProperty) out.getBlock().getStateDefinition().getProperty("extracting"), extracting);
    }

    private static void funnelOut(GameTestHelper h) {
        Bench b = new Bench(h);
        h.setBlock(AT, funnel(true));
        Computer c = access(b, AT, Direction.NORTH);
        h.runAfterDelay(10, () -> put(b, c, Items.STONE, STORED));
        h.runAfterDelay(200, () -> {
            long out = lying(h, Items.STONE);
            LogUtils.getLogger().info("Create funnel out: {} on the floor, {} stored", out, stored(b, c, Items.STONE));
            b.check(out > 0, "the funnel took nothing");
            b.same(stored(b, c, Items.STONE) + out, STORED, "stone in all");
            h.succeed();
        });
    }

    private static void funnelIn(GameTestHelper h) {
        Bench b = new Bench(h);
        h.setBlock(AT, funnel(false));
        Computer c = access(b, AT, Direction.NORTH);
        h.runAfterDelay(20, () -> {
            Vec3 from = Vec3.atBottomCenterOf(h.absolutePos(AT)).add(0, 0.3, 0.9);
            h.getLevel().addFreshEntity(new ItemEntity(h.getLevel(), from.x, from.y, from.z, new ItemStack(Items.GOLD_INGOT, 40), 0, 0, -0.2));
        });
        h.runAfterDelay(140, () -> {
            LogUtils.getLogger().info("Create funnel in: {} stored, {} on the floor", stored(b, c, Items.GOLD_INGOT), lying(h, Items.GOLD_INGOT));
            b.same(stored(b, c, Items.GOLD_INGOT), 40, "gold put in by the funnel");
            b.same(lying(h, Items.GOLD_INGOT), 0, "gold left on the floor");
            h.succeed();
        });
    }

    private static void chuteOut(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chute = AT.above();
        h.setBlock(AT, Blocks.BARREL);
        h.setBlock(chute, block("chute"));
        Computer c = access(b, chute, Direction.UP);
        h.runAfterDelay(10, () -> put(b, c, Items.STONE, STORED));
        h.runAfterDelay(280, () -> {
            long inside = SophisticatedStorageTests.held(SophisticatedStorageTests.handler(h, chute), Items.STONE), out = CardsTests.held(CardsTests.chest(h, AT), Items.STONE);
            LogUtils.getLogger().info("Create chute out: {} in the barrel, {} in the chute, {} stored", out, inside, stored(b, c, Items.STONE));
            b.check(out > 0, "nothing came through the chute");
            b.same(stored(b, c, Items.STONE) + inside + out, STORED, "stone in all");
            h.succeed();
        });
    }

    private static void chuteIn(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos chute = AT.above(), from = chute.above();
        h.setBlock(from, Blocks.BARREL);
        h.setBlock(chute, block("chute"));
        Computer c = access(b, chute, Direction.DOWN);
        h.runAfterDelay(10, () -> CardsTests.chest(h, from).setItem(0, new ItemStack(Items.STONE, 64)));
        h.runAfterDelay(280, () -> {
            long inside = SophisticatedStorageTests.held(SophisticatedStorageTests.handler(h, chute), Items.STONE), left = CardsTests.held(CardsTests.chest(h, from), Items.STONE);
            LogUtils.getLogger().info("Create chute in: {} stored, {} in the chute, {} left", stored(b, c, Items.STONE), inside, left);
            b.check(stored(b, c, Items.STONE) > 0, "nothing came through the chute");
            b.same(stored(b, c, Items.STONE) + inside + left, 64, "stone in all");
            h.succeed();
        });
    }

    private static long boxed(List<ItemStack> boxes, Item item) {
        long n = 0;
        for (ItemStack box : boxes) {
            ItemStackHandler in = PackageItem.getContents(box);
            for (int i = 0; i < in.getSlots(); i++) if (in.getStackInSlot(i).is(item)) n += in.getStackInSlot(i).getCount();
        }
        return n;
    }

    /** A Packager with a Stock Link on an Access plate: the stock it reports, an order from it, and the packages put back. */
    private static void packages(GameTestHelper h, CableType cable) {
        Bench b = new Bench(h);
        h.setBlock(AT, block("packager").setValue(BlockStateProperties.FACING, Direction.SOUTH));
        h.setBlock(AT.above(), block("stock_link").setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        UUID frequency = h.getBlockEntity(AT.above()).saveWithoutMetadata().getUUID("Freq");
        Computer c = access(b, AT, Direction.NORTH, cable);
        IItemHandler packager = SophisticatedStorageTests.handler(h, AT);
        List<ItemStack> boxes = new ArrayList<>();
        h.runAfterDelay(10, () -> {
            put(b, c, Items.STONE, STORED);
            put(b, c, Items.GOLD_INGOT, 50);
        });
        h.runAfterDelay(60, () -> {
            var stock = LogisticsManager.getSummaryOfNetwork(frequency, true);
            LogUtils.getLogger().info("Create stock over {}: {} stone and {} gold shown, {} and 50 stored", cable, stock.getCountOf(new ItemStack(Items.STONE)), stock.getCountOf(new ItemStack(Items.GOLD_INGOT)), STORED);
            b.same(stock.getCountOf(new ItemStack(Items.STONE)), STORED, "stone shown by the Stock Link");
            b.same(stock.getCountOf(new ItemStack(Items.GOLD_INGOT)), 50, "gold shown by the Stock Link");
            boolean sent = LogisticsManager.broadcastPackageRequest(frequency, LogisticallyLinkedBehaviour.RequestType.PLAYER,
                    PackageOrderWithCrafts.simple(List.of(new BigItemStack(new ItemStack(Items.STONE), 200), new BigItemStack(new ItemStack(Items.GOLD_INGOT), 10))), null, "Test");
            b.check(sent, "the order was refused");
        });
        for (int t = 62; t < 250; t++) h.runAfterDelay(t, () -> {
            ItemStack box = packager.extractItem(0, 1, false);
            if (!box.isEmpty()) boxes.add(box);
        });
        h.runAfterDelay(250, () -> {
            long stone = boxed(boxes, Items.STONE), gold = boxed(boxes, Items.GOLD_INGOT);
            LogUtils.getLogger().info("Create order over {} of 200 stone and 10 gold: {} boxes with {} stone and {} gold", cable, boxes.size(), stone, gold);
            b.same(stone, 200, "stone in the packages");
            b.same(gold, 10, "gold in the packages");
            b.same(stored(b, c, Items.STONE) + stone, STORED, "stone in all after the order");
            b.same(stored(b, c, Items.GOLD_INGOT) + gold, 50, "gold in all after the order");
        });
        for (int t = 255; t < 380; t += 5) h.runAfterDelay(t, () -> {
            if (!boxes.isEmpty() && packager.insertItem(0, boxes.get(0), false).isEmpty()) boxes.remove(0);
        });
        h.runAfterDelay(385, () -> {
            LogUtils.getLogger().info("Create unpacking: {} boxes left, {} stone and {} gold stored", boxes.size(), stored(b, c, Items.STONE), stored(b, c, Items.GOLD_INGOT));
            b.same(stored(b, c, Items.STONE) + boxed(boxes, Items.STONE), STORED, "stone in all after unpacking");
            b.same(stored(b, c, Items.GOLD_INGOT) + boxed(boxes, Items.GOLD_INGOT), 50, "gold in all after unpacking");
            b.same(boxes.size(), 0, "packages the storage would not take");
            h.succeed();
        });
    }

    private static UUID link(GameTestHelper h) {
        h.setBlock(AT, block("packager").setValue(BlockStateProperties.FACING, Direction.SOUTH));
        h.setBlock(AT.above(), block("stock_link").setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        return h.getBlockEntity(AT.above()).saveWithoutMetadata().getUUID("Freq");
    }

    /** An order of more than one package holds, from a storage of thousands of kinds, more than a pipe is shown. */
    private static void bigOrder(GameTestHelper h) {
        Bench b = new Bench(h);
        UUID frequency = link(h);
        Computer c = access(b, AT, Direction.NORTH);
        // Of different items, because Create compares a stack with all others of the same item.
        List<Item> all = BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR && i != Items.STONE && i.canFitInsideContainerItems()).limit(4_000).toList();
        int kinds = all.size();
        h.runAfterDelay(10, () -> {
            for (Item item : all) b.same(b.network(c).insert(null, 0, b.key(new ItemStack(item)), 1, true), 1, "stored of " + item);
            put(b, c, Items.STONE, 3_000);
        });
        List<ItemStack> boxes = new ArrayList<>();
        h.runAfterDelay(60, () -> {
            long began = System.nanoTime();
            var stock = LogisticsManager.getSummaryOfNetwork(frequency, true);
            long read = System.nanoTime();
            b.same(stock.getCountOf(new ItemStack(Items.STONE)), 3_000, "stone shown by the Stock Link");
            b.same(stock.getTotalCount(), 3_000 + kinds, "things shown by the Stock Link");
            b.check(LogisticsManager.broadcastPackageRequest(frequency, LogisticallyLinkedBehaviour.RequestType.PLAYER,
                    PackageOrderWithCrafts.simple(List.of(new BigItemStack(new ItemStack(Items.STONE), 2_000))), null, "Test"), "the order was refused");
            LogUtils.getLogger().info("Create big order among {} kinds: {} ms to read the stock, {} ms to pack", kinds, (read - began) / 1_000_000, (System.nanoTime() - read) / 1_000_000);
            b.same(stored(b, c, Items.STONE), 1_000, "stone left in storage");
        });
        IItemHandler packager = SophisticatedStorageTests.handler(h, AT);
        for (int t = 62; t < 280; t++) h.runAfterDelay(t, () -> {
            ItemStack box = packager.extractItem(0, 1, false);
            if (!box.isEmpty()) boxes.add(box);
        });
        h.runAfterDelay(285, () -> {
            b.same(boxed(boxes, Items.STONE), 2_000, "stone in " + boxes.size() + " packages");
            h.succeed();
        });
    }

    /** All of an order comes out of storage that is one barrel with one slot, which gives a stack at a time. */
    private static void bigSlot(GameTestHelper h) {
        Bench b = new Bench(h);
        UUID frequency = link(h);
        BlockPos barrel = new BlockPos(12, 1, 10);
        SophisticatedStorageTests.place(h, barrel, new ResourceLocation("sophisticatedstorage:limited_netherite_barrel_1"));
        BlockPos hub = new BlockPos(5, 1, 14);
        Computer c = b.computer(COMPUTER, "ssd");
        b.machine("switch_8", hub, Direction.NORTH);
        BlockPos bank = new BlockPos(1, 1, 14);
        b.machine("battery_bank", bank, Direction.NORTH);
        b.energy(bank);
        b.fine(b.cable(CableType.POWER, -1, bank, Direction.EAST, hub, Direction.WEST));
        h.onEachTick(() -> b.energy(COMPUTER));
        b.fine(b.cable(COMPUTER, Direction.SOUTH, hub, Direction.NORTH));
        b.fine(b.cable(hub, Direction.SOUTH, AT, Direction.NORTH));
        b.fine(b.cable(hub, Direction.EAST, barrel, Direction.WEST));
        CardsTests.fit(b, CardsTests.plate(b, AT, Direction.NORTH), CardsTests.card("item_card", CardsTests.mode(Mode.ACCESS)));
        SophisticatedStorageTests.fill(b, SophisticatedStorageTests.handler(h, barrel), Items.STONE, 6_000);
        CardsTests.fit(b, CardsTests.plate(b, barrel, Direction.WEST), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        h.runAfterDelay(60, () -> {
            b.same(LogisticsManager.getSummaryOfNetwork(frequency, true).getCountOf(new ItemStack(Items.STONE)), 6_000, "stone shown by the Stock Link");
            b.check(LogisticsManager.broadcastPackageRequest(frequency, LogisticallyLinkedBehaviour.RequestType.PLAYER,
                    PackageOrderWithCrafts.simple(List.of(new BigItemStack(new ItemStack(Items.STONE), 5_000))), null, "Test"), "the order was refused");
            b.same(SophisticatedStorageTests.held(SophisticatedStorageTests.handler(h, barrel), Items.STONE), 1_000, "stone left in the barrel");
            b.same(stored(b, c, Items.STONE), 1_000, "stone left in storage");
            h.succeed();
        });
    }

    /** What a plate handed out for a chest, one stack to a slot, must not serve the Packager that takes its place, nor the other way round. */
    private static void swapped(GameTestHelper h) {
        Bench b = new Bench(h);
        h.setBlock(AT, Blocks.CHEST);
        Computer c = access(b, AT, Direction.NORTH);
        PortPlate plate = CardsTests.plate(b, AT, Direction.NORTH);
        Supplier<ItemStack> first = () -> plate.cable.getCapability(ForgeCapabilities.ITEM_HANDLER, plate.direction()).orElseThrow(IllegalStateException::new).getStackInSlot(0);
        h.runAfterDelay(20, () -> {
            put(b, c, Items.STONE, STORED);
            b.same(first.get().getCount(), 64, "stone shown to a chest");
            h.setBlock(AT, block("packager").setValue(BlockStateProperties.FACING, Direction.SOUTH));
            b.same(first.get().getCount(), STORED, "stone shown to the Packager in its place");
            h.setBlock(AT, Blocks.CHEST);
            b.same(first.get().getCount(), 64, "stone shown to a chest again");
            h.succeed();
        });
    }

    /** With room for a stack and a half, a package of two stacks is refused and one of a stack goes in. */
    private static void fullStorage(GameTestHelper h) {
        Bench b = new Bench(h);
        h.setBlock(AT, block("packager").setValue(BlockStateProperties.FACING, Direction.SOUTH));
        Computer c = access(b, AT, Direction.NORTH);
        IItemHandler packager = SophisticatedStorageTests.handler(h, AT);
        ResKey stone = b.key("minecraft:stone");
        long[] full = {0};
        h.runAfterDelay(20, () -> {
            full[0] = b.network(c).insert(null, 0, stone, Integer.MAX_VALUE, true);
            b.same(b.network(c).extract(null, 0, stone, 96, true), 96, "stone taken out again");
            ItemStack two = PackageItem.containing(List.of(new ItemStack(Items.STONE, 64), new ItemStack(Items.STONE, 64)));
            b.check(!packager.insertItem(0, two, false).isEmpty(), "a package went in without room for it");
            b.same(stored(b, c, Items.STONE), full[0] - 96, "stone after the package was refused");
            b.check(packager.insertItem(0, PackageItem.containing(List.of(new ItemStack(Items.STONE, 64))), false).isEmpty(), "a package with room for it was refused");
        });
        h.runAfterDelay(60, () -> {
            b.same(stored(b, c, Items.STONE), full[0] - 32, "stone after the package went in");
            h.succeed();
        });
    }

    /** Packages made elsewhere, from a quarter of a stack to nine stacks, which a Packager takes only as a whole. */
    private static void unpack(GameTestHelper h, CableType cable) {
        Bench b = new Bench(h);
        h.setBlock(AT, block("packager").setValue(BlockStateProperties.FACING, Direction.SOUTH));
        Computer c = access(b, AT, Direction.NORTH, cable);
        IItemHandler packager = SophisticatedStorageTests.handler(h, AT);
        int[] sizes = {16, 64, 128, 576};
        long[] taken = {0};
        for (int i = 0; i < sizes.length; i++) {
            int size = sizes[i];
            boolean[] in = {false};
            for (int t = 20 + i * 50; t < 65 + i * 50; t += 5) h.runAfterDelay(t, () -> {
                if (in[0]) return;
                List<ItemStack> full = new ArrayList<>();
                for (int left = size; left > 0; left -= 64) full.add(new ItemStack(Items.STONE, Math.min(64, left)));
                in[0] = packager.insertItem(0, PackageItem.containing(full), false).isEmpty();
                if (in[0]) taken[0] += size;
            });
            h.runAfterDelay(68 + i * 50, () -> {
                LogUtils.getLogger().info("Create package of {} into storage over {}: {}", size, cable, in[0] ? "taken" : "refused");
                b.check(in[0], "the package of " + size + " was refused");
                b.same(stored(b, c, Items.STONE), taken[0], "stone stored of the packages that were taken");
            });
        }
        h.runAfterDelay(240, h::succeed);
    }
}

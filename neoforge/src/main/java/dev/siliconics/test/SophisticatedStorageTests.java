package dev.siliconics.test;

import com.mojang.logging.LogUtils;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.Network;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Our cards on the chests, barrels and controller of Sophisticated Storage, whose slots may hold far more than a stack. */
public final class SophisticatedStorageTests {
    private static final BlockPos COMPUTER = new BlockPos(5, 1, 10), STORE = new BlockPos(5, 1, 17);

    private SophisticatedStorageTests() {}

    public static void register() {
        store("sophisticatedstorage:chest", 1_000);
        store("sophisticatedstorage:netherite_barrel", 5_000);
        store("sophisticatedstorage:limited_netherite_barrel_1", 5_000);
        store("sophisticatedstorage:shulker_box", 1_000);
        SharedGameTests.add("sophisticatedControllerStore", 200, SophisticatedStorageTests::controller);
        SharedGameTests.add("sophisticatedImportExport", 300, SophisticatedStorageTests::importExport);
        SharedGameTests.add("sophisticatedControllerFirst", 400, h -> countedOnce(h, true));
        SharedGameTests.add("sophisticatedStorageFirst", 400, h -> countedOnce(h, false));
    }

    /** A Store card on this block, which holds {@code amount} of stone to begin with. */
    static void store(String block, int amount) {
        Identifier id = Identifier.parse(block);
        SharedGameTests.add("storeCardOn_" + id.getNamespace() + "_" + id.getPath(), 220, h -> store(h, id, amount));
    }

    static void place(GameTestHelper h, BlockPos pos, Identifier block) {
        var state = BuiltInRegistries.BLOCK.getOptional(block).orElseThrow().defaultBlockState();
        h.setBlock(pos, state);
        // As a player would place it: a controller looks for the blocks beside it then.
        state.getBlock().setPlacedBy(h.getLevel(), h.absolutePos(pos), state, null, new ItemStack(state.getBlock()));
    }

    static ResourceHandler<ItemResource> handler(GameTestHelper h, BlockPos pos) {
        ResourceHandler<ItemResource> out = h.getLevel().getCapability(Capabilities.Item.BLOCK, h.absolutePos(pos), Direction.NORTH);
        h.assertTrue(out != null, "the block offers no items");
        return out;
    }

    static long held(ResourceHandler<ItemResource> in, Item item) {
        long n = 0;
        for (int i = 0; i < in.size(); i++) if (in.getResource(i).is(item)) n += in.getAmountAsLong(i);
        return n;
    }

    static void fill(Bench b, ResourceHandler<ItemResource> into, Item item, int amount) {
        if (amount == 0) return;
        try (Transaction tx = Transaction.openRoot()) {
            b.same(into.insert(ItemResource.of(item), amount, tx), amount, "put in to begin with");
            tx.commit();
        }
    }

    private static void store(GameTestHelper h, Identifier block, int amount) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "ssd");
        place(h, STORE, block);
        b.fine(b.cable(COMPUTER, Direction.SOUTH, STORE, Direction.NORTH));
        PortPlate plate = CardsTests.plate(b, STORE, Direction.NORTH);
        ResKey stone = b.key("minecraft:stone"), gold = b.key("minecraft:gold_ingot");
        h.runAfterDelay(5, () -> {
            fill(b, handler(h, STORE), Items.STONE, amount);
            // Before the drive, so that what is put into the network goes to the block.
            CardsTests.fit(b, plate, CardsTests.card("item_card", CardsTests.mode(Mode.STORE).withPriority(9)));
        });
        h.runAfterDelay(30, () -> {
            Network n = b.network(c);
            b.same(n.count(stone), amount, "stone shown");
            b.same(n.extract(null, 0, stone, 300, true), 300, "stone taken through the network");
            b.same(held(handler(h, STORE), Items.STONE), amount - 300, "stone left in the block");
            b.same(n.insert(null, 0, stone, 200, true), 200, "stone put in through the network");
            b.same(held(handler(h, STORE), Items.STONE), amount - 100, "stone in the block after putting");
            b.same(n.count(stone), amount - 100, "stone shown after both");
            fill(b, handler(h, STORE), Items.GOLD_INGOT, block.getPath().startsWith("limited") ? 0 : 3);
            // By hand, which the network has to find out by itself.
            int left = 500;
            ResourceHandler<ItemResource> in = handler(h, STORE);
            try (Transaction tx = Transaction.openRoot()) {
                // A stack at a time, as a hopper or a player takes them.
                for (int slot = 0; slot < in.size() && left > 0; slot++) {
                    for (int out = 1; out > 0 && left > 0; left -= out) out = in.extract(slot, ItemResource.of(Items.STONE), Math.min(64, left), tx);
                }
                tx.commit();
            }
            b.same(left, 0, "stone not taken by hand");
        });
        h.runAfterDelay(120, () -> {
            Network n = b.network(c);
            b.same(n.count(stone), amount - 600, "stone shown after a change by hand");
            b.same(n.count(gold), block.getPath().startsWith("limited") ? 0 : 3, "gold shown after a change by hand");
            b.same(held(handler(h, STORE), Items.STONE), amount - 600, "stone in the block at the end");
            h.setBlock(STORE, Blocks.AIR);
        });
        h.runAfterDelay(160, () -> {
            b.same(b.network(c).count(stone), 0, "stone shown after the block was broken");
            h.succeed();
        });
    }

    /** Two barrels behind one controller: a card on the controller sees and uses both, once. */
    private static void controller(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "ssd");
        BlockPos one = STORE.east(), two = STORE.west();
        for (BlockPos p : List.of(one, two)) place(h, p, Identifier.parse("sophisticatedstorage:barrel"));
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        h.runAfterDelay(5, () -> {
            fill(b, handler(h, one), Items.STONE, 700);
            fill(b, handler(h, two), Items.DIRT, 900);
            place(h, STORE, Identifier.parse("sophisticatedstorage:controller"));
            b.fine(b.cable(COMPUTER, Direction.SOUTH, STORE, Direction.NORTH));
            CardsTests.fit(b, CardsTests.plate(b, STORE, Direction.NORTH), CardsTests.card("item_card", CardsTests.mode(Mode.STORE).withPriority(9)));
        });
        h.runAfterDelay(60, () -> {
            Network n = b.network(c);
            b.same(n.count(stone), 700, "stone in the first barrel");
            b.same(n.count(dirt), 900, "dirt in the second barrel");
            b.same(n.extract(null, 0, stone, 100, true), 100, "stone taken");
            b.same(n.insert(null, 0, dirt, 200, true), 200, "dirt put in");
            b.same(held(handler(h, one), Items.STONE) + held(handler(h, two), Items.STONE), 600, "stone in both barrels");
            b.same(held(handler(h, one), Items.DIRT) + held(handler(h, two), Items.DIRT), 1_100, "dirt in both barrels");
        });
        h.runAfterDelay(140, () -> {
            b.same(b.network(c).count(stone), 600, "stone at the end");
            b.same(b.network(c).count(dirt), 1_100, "dirt at the end");
            h.succeed();
        });
    }

    /**
     * A card on a controller, one on a barrel that it leads to and one on a barrel that it does not: each thing is counted once,
     * whichever card went in first, and the barrel counts by its own card once the controller or its card is gone.
     */
    private static void countedOnce(GameTestHelper h, boolean controllerFirst) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "ssd");
        BlockPos hub = new BlockPos(5, 1, 13), one = STORE.east(), two = STORE.west(), lone = STORE.east(5);
        b.machine("switch_8", hub, Direction.NORTH);
        b.energy(hub);
        b.fine(b.cable(COMPUTER, Direction.SOUTH, hub, Direction.NORTH));
        for (BlockPos p : List.of(one, two, lone)) place(h, p, Identifier.parse("sophisticatedstorage:barrel"));
        place(h, STORE, Identifier.parse("sophisticatedstorage:controller"));
        b.fine(b.cable(hub, Direction.SOUTH, STORE, Direction.NORTH));
        b.fine(b.cable(hub, Direction.EAST, one, Direction.NORTH));
        b.fine(b.cable(hub, Direction.WEST, lone, Direction.NORTH));
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        Runnable controllerCard = () -> CardsTests.fit(b, CardsTests.plate(b, STORE, Direction.NORTH), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        Runnable barrelCards = () -> {
            for (BlockPos p : List.of(one, lone)) CardsTests.fit(b, CardsTests.plate(b, p, Direction.NORTH), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        };
        h.runAfterDelay(5, () -> {
            fill(b, handler(h, one), Items.STONE, 700);
            fill(b, handler(h, two), Items.DIRT, 900);
            fill(b, handler(h, lone), Items.STONE, 300);
            (controllerFirst ? controllerCard : barrelCards).run();
        });
        h.runAfterDelay(50, controllerFirst ? barrelCards : controllerCard);
        h.runAfterDelay(140, () -> {
            Network n = b.network(c);
            b.same(n.count(stone), 1_000, "stone shown");
            b.same(n.count(dirt), 900, "dirt shown");
            b.same(n.extract(null, 0, stone, 800, true), 800, "stone taken");
            b.same(n.insert(null, 0, dirt, 200, true), 200, "dirt put in");
            b.same(held(handler(h, one), Items.STONE) + held(handler(h, two), Items.STONE) + held(handler(h, lone), Items.STONE), 200, "stone left in the barrels");
            b.same(held(handler(h, one), Items.DIRT) + held(handler(h, two), Items.DIRT) + held(handler(h, lone), Items.DIRT), 1_100, "dirt in the barrels");
        });
        h.runAfterDelay(220, () -> {
            b.same(b.network(c).count(stone), 200, "stone shown after moving");
            b.same(b.network(c).count(dirt), 1_100, "dirt shown after moving");
            if (controllerFirst) h.setBlock(STORE, Blocks.AIR);
            else CardsTests.plate(b, STORE, Direction.NORTH).takeLast();
        });
        h.runAfterDelay(320, () -> {
            Network n = b.network(c);
            b.same(n.count(stone), held(handler(h, one), Items.STONE) + held(handler(h, lone), Items.STONE), "stone by the barrels' own cards");
            b.same(n.count(dirt), held(handler(h, one), Items.DIRT) + held(handler(h, lone), Items.DIRT), "dirt by the barrels' own cards");
            h.succeed();
        });
    }

    private static void importExport(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "ssd");
        place(h, STORE, Identifier.parse("sophisticatedstorage:limited_netherite_barrel_1"));
        b.fine(b.cable(COMPUTER, Direction.SOUTH, STORE, Direction.NORTH));
        PortPlate plate = CardsTests.plate(b, STORE, Direction.NORTH);
        ResKey stone = b.key("minecraft:stone");
        String[] fast = {"stack_module", "stack_module", "stack_module", "stack_module"};
        h.runAfterDelay(5, () -> {
            b.same(b.network(c).insert(null, 0, stone, 1_000, true), 1_000, "stone stored");
            CardsTests.fit(b, plate, CardsTests.card("item_card", CardsTests.mode(Mode.EXPORT).withFilter(List.of(stone)), fast));
        });
        h.runAfterDelay(130, () -> {
            long there = held(handler(h, STORE), Items.STONE);
            LogUtils.getLogger().info("Sophisticated export: {} in the barrel, {} in one slot", there, handler(h, STORE).getAmountAsLong(0));
            b.same(there, 1_000, "stone exported");
            b.same(b.network(c).count(stone), 0, "stone left in the network");
            plate.takeLast();
            CardsTests.fit(b, plate, CardsTests.card("item_card", CardsTests.mode(Mode.IMPORT), fast));
        });
        h.runAfterDelay(260, () -> {
            b.same(held(handler(h, STORE), Items.STONE), 0, "stone left in the barrel");
            b.same(b.network(c).count(stone), 1_000, "stone imported");
            h.succeed();
        });
    }
}

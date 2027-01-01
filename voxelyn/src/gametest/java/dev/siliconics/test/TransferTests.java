package dev.siliconics.test;

import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import dev.siliconics.energy.Energy;
import dev.siliconics.wifi.PortableTerminalItem;
import dev.siliconics.wifi.Wifi;
import java.util.Collections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.voxelyn.api.transfer.EnergyStorage;
import net.voxelyn.api.transfer.ItemKey;
import net.voxelyn.api.transfer.ItemStorage;
import net.voxelyn.api.transfer.Transaction;
import net.voxelyn.api.transfer.TransferLookups;

/** What this mod's things offer, as another mod's machines meet it. */
final class TransferTests {
    private TransferTests() {}

    static void register() {
        SharedGameTests.add("portableChargesInAnyCharger", 20, TransferTests::portableChargesInAnyCharger);
        SharedGameTests.add("energyGoesBack", 20, TransferTests::energyGoesBack);
        SharedGameTests.add("networkJoinsTransactions", 100, TransferTests::networkJoinsTransactions);
    }

    private static void portableChargesInAnyCharger(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack portable = new ItemStack(Wifi.PORTABLE.get());
        EnergyStorage store = TransferLookups.ITEM_ENERGY_STORAGE.find(portable);
        b.check(store != null, "the portable terminal offers no energy store");
        b.same(store.insert(Wifi.capacity() + 500, false), Wifi.capacity(), "taken from the charger");
        b.same(store.extract(100, false), 0, "given away");
        b.same(PortableTerminalItem.energy(portable), Wifi.capacity(), "charge in the terminal");
        h.succeed();
    }

    /** What a transaction moved is back when it is given up, in a bank as well. */
    private static void energyGoesBack(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(5, 1, 5);
        h.setBlock(at, Energy.BANK.get().defaultBlockState());
        EnergyStorage bank = TransferLookups.ENERGY_STORAGE.find(h.getLevel(), h.absolutePos(at), Direction.UP);
        b.check(bank != null && Transaction.canJoin(bank), "a battery bank cannot join a transaction");
        bank.insert(100, false);
        long before = bank.stored();
        try (Transaction t = Transaction.open()) { b.check(t.insert(bank, 500) > 0, "nothing went in"); }
        b.same(bank.stored(), before, "energy after giving up");
        try (Transaction t = Transaction.open()) { t.insert(bank, 500); t.commit(); }
        b.check(bank.stored() > before, "a finished transaction was undone");
        h.succeed();
    }

    private static final BlockPos COMPUTER = new BlockPos(5, 1, 10), CHEST = new BlockPos(5, 1, 17);

    /** What a transaction moves in and out of a network is held until it is final, and seen by nobody as still there. */
    private static void networkJoinsTransactions(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "ssd");
        h.setBlock(CHEST, Blocks.CHEST);
        b.fine(b.cable(COMPUTER, Direction.SOUTH, CHEST, Direction.NORTH));
        PortPlate plate = CardsTests.plate(b, CHEST, Direction.NORTH);
        CardsTests.fit(b, plate, CardsTests.card("item_card", CardsTests.mode(Mode.ACCESS), Collections.nCopies(4, "stack_module").toArray(String[]::new)));
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        ItemKey stones = ItemKey.of(Items.STONE), earth = ItemKey.of(Items.DIRT);
        // The card moves 16 things in a tick, so all of this stays below that.
        h.runAfterDelay(5, () -> b.same(b.network(c).insert(null, 0, stone, 8, true), 8, "stored at the start"));
        h.runAfterDelay(30, () -> {
            ItemStorage net = storage(h, plate);
            b.check(net != null && Transaction.canJoin(net), "a network cannot join a transaction");
            b.same(net.amount(stones), 8, "stone on offer");

            try (Transaction t = Transaction.open()) {
                b.same(t.extract(net, stones, 5), 5, "taken");
                b.same(t.insert(net, earth, 2), 2, "put in");
                b.same(net.amount(stones), 3, "left on offer meanwhile");
                b.same(storage(h, plate).extract(stones, 8, true), 3, "promised to another meanwhile");
            }
            b.same(b.network(c).count(stone), 8, "stone after giving up");
            b.same(b.network(c).count(dirt), 0, "dirt after giving up");
            b.same(net.extract(stones, 8, true), 8, "stone free again after giving up");

            try (Transaction t = Transaction.open()) {
                t.extract(net, stones, 1);
                try (Transaction inner = t.nested()) { inner.extract(net, stones, 2); }
                try (Transaction inner = t.nested()) {
                    inner.insert(net, earth, 2);
                    inner.commit();
                }
                t.commit();
            }
            b.same(b.network(c).count(stone), 7, "stone after the transaction");
            b.same(b.network(c).count(dirt), 2, "dirt after the transaction");

            b.same(net.insert(earth, 1, false), 1, "put in without a transaction");
            b.same(b.network(c).count(dirt), 3, "dirt put in at once");
            // Only asked, and then no transaction follows.
            Transaction.canJoin(net);
            b.same(net.extract(stones, 1, false), 1, "taken without a transaction");
        });
        h.runAfterDelay(32, () -> {
            b.same(b.network(c).count(stone), 6, "stone in the end");
            b.same(storage(h, plate).extract(stones, 8, true), 6, "stone on offer in the end");
            h.succeed();
        });
    }
    private static ItemStorage storage(GameTestHelper h, PortPlate plate) { return TransferLookups.ITEM_STORAGE.find(h.getLevel(), plate.cable.getBlockPos(), plate.direction()); }
}

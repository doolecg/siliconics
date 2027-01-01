package dev.siliconics.test;

import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import java.util.Collections;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** What a machine of a Fabric mod meets. Only with Fabric API installed: {@code gradlew runGameTest -PextraMods=...}. */
final class FabricTests {
    private FabricTests() {}

    private static final BlockPos COMPUTER = new BlockPos(5, 1, 10), CHEST = new BlockPos(5, 1, 17);

    static void register() { SharedGameTests.add("fabricModsUseNetworks", 100, FabricTests::fabricModsUseNetworks); }

    private static void fabricModsUseNetworks(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(COMPUTER, "ssd");
        h.setBlock(CHEST, Blocks.CHEST);
        b.fine(b.cable(COMPUTER, Direction.SOUTH, CHEST, Direction.NORTH));
        PortPlate plate = CardsTests.plate(b, CHEST, Direction.NORTH);
        CardsTests.fit(b, plate, CardsTests.card("item_card", CardsTests.mode(Mode.ACCESS), Collections.nCopies(4, "stack_module").toArray(String[]::new)));
        ResKey stone = b.key("minecraft:stone"), dirt = b.key("minecraft:dirt");
        h.runAfterDelay(5, () -> b.same(b.network(c).insert(null, 0, stone, 8, true), 8, "stored at the start"));
        h.runAfterDelay(30, () -> {
            Storage<ItemVariant> net = ItemStorage.SIDED.find(h.getLevel(), plate.cable.getBlockPos(), plate.direction());
            b.check(net != null, "a Fabric mod finds no storage");
            try (Transaction t = Transaction.openOuter()) {
                b.same(net.extract(ItemVariant.of(Items.STONE), 5, t), 5, "taken");
                b.same(net.insert(ItemVariant.of(Items.DIRT), 2, t), 2, "put in");
            }
            b.same(b.network(c).count(stone), 8, "stone after giving up");
            b.same(b.network(c).count(dirt), 0, "dirt after giving up");
            try (Transaction t = Transaction.openOuter()) {
                b.same(net.extract(ItemVariant.of(Items.STONE), 5, t), 5, "taken for good");
                b.same(net.insert(ItemVariant.of(Items.DIRT), 2, t), 2, "put in for good");
                t.commit();
            }
        });
        h.runAfterDelay(32, () -> {
            b.same(b.network(c).count(stone), 3, "stone in the end");
            b.same(b.network(c).count(dirt), 2, "dirt in the end");
            h.succeed();
        });
    }
}

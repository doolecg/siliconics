package dev.siliconics.test;

import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/**
 * Card tests that need the loader: a protection mod that listens to its events, and blocks that hold energy. The game and this
 * mod have none that give energy away, so barrels are given a store while tests run.
 */
public final class LoaderCardsTests {
    private static final Set<BlockPos> PROTECTED = new HashSet<>();
    private static final Set<UUID> ASKED = new HashSet<>();
    private static final Map<BlockPos, SimpleEnergyHandler> BARRELS = new HashMap<>();

    private LoaderCardsTests() {}

    public static void register(IEventBus bus) {
        SharedGameTests.add("worldCardRespectsProtection", 200, LoaderCardsTests::worldCardRespectsProtection);
        SharedGameTests.add("cableStopsAtClaims", 100, LoaderCardsTests::cableStopsAtClaims);
        SharedGameTests.add("powerCardMovesEnergy", 600, LoaderCardsTests::powerCardMovesEnergy);
        SharedGameTests.add("powerCableFeedsBlockThroughPlate", 200, LoaderCardsTests::powerCableFeedsBlockThroughPlate);
        SharedGameTests.add("pipesPushEnergyIntoPlate", 200, LoaderCardsTests::pipesPushEnergyIntoPlate);
        SharedGameTests.add("platePromisesEnergyOnce", 200, LoaderCardsTests::platePromisesEnergyOnce);
        bus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlock(Capabilities.Energy.BLOCK,
                (level, pos, state, be, side) -> BARRELS.get(pos), Blocks.BARREL));
        NeoForge.EVENT_BUS.addListener((BreakBlockEvent e) -> {
            if (e.getPlayer() instanceof FakePlayer p && PROTECTED.contains(e.getPos())) { ASKED.add(p.getUUID()); e.setCanceled(true); }
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.EntityPlaceEvent e) -> {
            if (e.getEntity() instanceof Player p && PROTECTED.contains(e.getPos())) { ASKED.add(p.getUUID()); e.setCanceled(true); }
        });
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    private static SimpleEnergyHandler barrel(GameTestHelper h, BlockPos pos, int capacity, int stored) {
        SimpleEnergyHandler store = new SimpleEnergyHandler(capacity);
        store.set(stored);
        BARRELS.put(h.absolutePos(pos), store);
        h.setBlock(pos, Blocks.BARREL.defaultBlockState());
        h.getLevel().invalidateCapabilities(h.absolutePos(pos));
        return store;
    }

    private static PortPlate plate(Bench b, BlockPos block, Direction side) {
        CableEntity c = b.bundle(block.relative(side));
        b.check(c != null && c.part(side.getOpposite()) instanceof PortPlate, "no plate on " + block);
        return (PortPlate) c.part(side.getOpposite());
    }

    private static void fit(Bench b, PortPlate plate, String name, CardSettings settings) {
        var card = Bench.stack(name, 1);
        CardItem.set(card, settings);
        b.check(plate.fit(card), "the card did not go in");
    }

    private static void worldCardRespectsProtection(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.setBlock(B, Blocks.STONE.defaultBlockState());
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        PortPlate plate = plate(b, B, Direction.NORTH);
        ResKey stone = b.key("minecraft:stone"), cobble = b.key("minecraft:cobblestone");
        BlockPos at = h.absolutePos(B);
        PROTECTED.add(at);
        fit(b, plate, "world_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        h.runAfterDelay(40, () -> {
            h.assertBlockPresent(Blocks.STONE, B);
            b.check(ASKED.contains(b.player.getUUID()), "the break was not checked as the owner");
            PROTECTED.remove(at);
        });
        h.runAfterDelay(90, () -> {
            h.assertBlockPresent(Blocks.AIR, B);
            b.same(b.network(c).count(cobble), 1, "cobblestone broken into storage");
            h.setBlock(B, Blocks.BEDROCK.defaultBlockState());
        });
        h.runAfterDelay(140, () -> {
            h.assertBlockPresent(Blocks.BEDROCK, B);
            h.setBlock(B, Blocks.AIR.defaultBlockState());
            PROTECTED.add(at);
            plate.takeLast();
            fit(b, plate, "world_card", CardSettings.DEFAULT.withMode(Mode.EXPORT).withFilter(List.of(stone)));
            b.network(c).insert(null, 0, stone, 1, true);
        });
        h.runAfterDelay(170, () -> {
            h.assertBlockPresent(Blocks.AIR, B);
            b.same(b.network(c).count(stone), 1, "stone kept while placing is refused");
            PROTECTED.remove(at);
        });
        h.succeedWhen(() -> {
            b.check(!PROTECTED.contains(at) && h.getTick() > 170, "not yet");
            h.assertBlockPresent(Blocks.STONE, B);
            b.same(b.network(c).count(stone), 0, "stone left after placing");
        });
    }

    /** Protection is asked for each block of a run and not only for the ends that were clicked. Refused, nothing is left behind. */
    private static void cableStopsAtClaims(GameTestHelper h) {
        Bench b = new Bench(h);
        barrel(h, A, 100_000, 0);
        barrel(h, B, 100_000, 0);
        BlockPos middle = A.south(3), at = h.absolutePos(middle);
        PROTECTED.add(at);
        try {
            String why = b.cable(A, Direction.SOUTH, B, Direction.NORTH);
            b.check("siliconics.lay.protected".equals(why), "a cable went through a claim: " + why);
            b.check(ASKED.contains(b.player.getUUID()), "the cable was not checked as the player");
            for (BlockPos p = A.south(); !p.equals(B); p = p.south()) b.check(b.bundle(p) == null, "cable left at " + p);
        } finally { PROTECTED.remove(at); }
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.check(b.bundle(middle) != null, "no cable where it is allowed");
        h.succeed();
    }

    private static void powerCardMovesEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        SimpleEnergyHandler from = barrel(h, A, 100_000, 5_000), to = barrel(h, B, 100_000, 0);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        fit(b, plate(b, A, Direction.SOUTH), "power_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        fit(b, plate(b, B, Direction.NORTH), "power_card", CardSettings.DEFAULT.withMode(Mode.EXPORT));
        h.succeedWhen(() -> {
            b.same(to.getAmountAsLong(), 5_000, "FE arrived");
            b.same(from.getAmountAsLong(), 0, "FE left");
        });
    }

    /** What a pipe meets at a plate. Each call makes a new handler, as for two pipes that know nothing of each other. */
    private static @Nullable EnergyHandler face(PortPlate plate) {
        return plate.cable.getLevel().getCapability(Capabilities.Energy.BLOCK, plate.cable.getBlockPos(), plate.direction());
    }

    private static int push(EnergyHandler into, int amount, boolean commit) {
        try (Transaction tx = Transaction.openRoot()) {
            int n = into.insert(amount, tx);
            if (commit) tx.commit();
            return n;
        }
    }

    /** What a pipe pushes into a plate goes on over a data cable to an export card. Without an import card the plate takes nothing. */
    private static void pipesPushEnergyIntoPlate(GameTestHelper h) {
        Bench b = new Bench(h);
        h.setBlock(A, Blocks.CHEST);
        SimpleEnergyHandler to = barrel(h, B, 1_000_000, 0);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        PortPlate plate = plate(b, A, Direction.SOUTH);
        b.check(face(plate) == null, "a plate without a card offers FE");
        fit(b, plate, "power_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        fit(b, plate(b, B, Direction.NORTH), "power_card", CardSettings.DEFAULT.withMode(Mode.EXPORT));
        b.check(face(plate) != null, "a plate with an import card takes no FE");
        long[] given = {0};
        for (int t = 2; t < 100; t++) h.runAfterDelay(t, () -> {
            int can = push(face(plate), 1_000_000, false), took = push(face(plate), 1_000_000, true);
            b.same(took, can, "FE taken and promised");
            try (Transaction tx = Transaction.openRoot()) { b.same(face(plate).extract(1_000, tx), 0, "FE drawn back out of the plate"); }
            given[0] += took;
        });
        h.runAfterDelay(160, () -> {
            // Without a computer cards work at a tenth of their speed.
            b.check(given[0] >= 1_600 * 8, "only " + given[0] + " FE went in");
            b.same(to.getAmountAsLong(), given[0], "FE arrived of what was pushed");
            plate.takeLast();
            b.check(face(plate) == null, "the plate still takes FE without its card");
            h.succeed();
        });
    }

    /** Two pushes in one transaction share the room of the plate, and one that is called off leaves nothing behind. */
    private static void platePromisesEnergyOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        h.setBlock(A, Blocks.CHEST);
        SimpleEnergyHandler to = barrel(h, B, 1_000_000, 0);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        PortPlate plate = plate(b, A, Direction.SOUTH);
        fit(b, plate, "power_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        long[] pushed = {0};
        h.runAfterDelay(5, () -> {
            EnergyHandler one = face(plate), two = face(plate);
            int room = (int) one.getCapacityAsLong(), part = room * 3 / 4;
            b.check(part > 0 && part < room, "no room to test with: " + room);
            for (boolean commit : new boolean[] {false, true}) {
                try (Transaction tx = Transaction.openRoot()) {
                    b.same(one.insert(part, tx), part, "FE of the first push");
                    try (Transaction inner = Transaction.open(tx)) { b.same(two.insert(room, inner), room - part, "FE of a push that is called off"); }
                    b.same(two.getAmountAsLong(), part, "FE after the inner push was called off");
                    b.same(two.insert(room, tx), room - part, "FE of the second push");
                    b.same(one.insert(room, tx), 0, "FE of a third push");
                    b.same(plate.energy().stored(), 0, "FE in the plate before the end");
                    if (commit) tx.commit();
                }
                b.same(plate.energy().stored(), commit ? room : 0, "FE in the plate after the end");
                b.same(one.getAmountAsLong(), commit ? room : 0, "FE that a pipe sees after the end");
            }
            b.same(push(two, room, true), 0, "FE into a full plate");
            pushed[0] = room;
            fit(b, plate(b, B, Direction.NORTH), "power_card", CardSettings.DEFAULT.withMode(Mode.EXPORT));
        });
        h.runAfterDelay(150, () -> {
            b.same(to.getAmountAsLong(), pushed[0], "FE arrived");
            b.same(plate.energy().stored(), 0, "FE left in the plate");
            h.succeed();
        });
    }

    private static void powerCableFeedsBlockThroughPlate(GameTestHelper h) {
        Bench b = new Bench(h);
        SimpleEnergyHandler from = barrel(h, A, 100_000, 3_000), to = barrel(h, B, 100_000, 0);
        b.fine(b.cable(CableType.POWER, -1, A, Direction.SOUTH, B, Direction.NORTH));
        // The import card makes the first barrel a source on the power cable. The second plate has no card at all.
        fit(b, plate(b, A, Direction.SOUTH), "power_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        h.succeedWhen(() -> {
            b.same(to.getAmountAsLong(), 3_000, "FE arrived");
            b.same(from.getAmountAsLong(), 0, "FE left");
        });
    }
}

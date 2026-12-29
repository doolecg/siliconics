package dev.siliconics.test;

import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Card tests that need the loader: a protection mod that listens to its events, and blocks that hold energy. The game and this
 * mod have none that give energy away, so a block of the tests does.
 */
final class LoaderCardsTests {
    private static final Set<BlockPos> PROTECTED = new HashSet<>();
    private static final Set<UUID> ASKED = new HashSet<>();

    private LoaderCardsTests() {}

    static void register() {
        SharedGameTests.add("worldCardRespectsProtection", 200, LoaderCardsTests::worldCardRespectsProtection);
        SharedGameTests.add("cableStopsAtClaims", 100, LoaderCardsTests::cableStopsAtClaims);
        SharedGameTests.add("powerCardMovesEnergy", 600, LoaderCardsTests::powerCardMovesEnergy);
        SharedGameTests.add("powerCableFeedsBlockThroughPlate", 200, LoaderCardsTests::powerCableFeedsBlockThroughPlate);
        MinecraftForge.EVENT_BUS.register(LoaderCardsTests.class);
    }
    @SubscribeEvent public static void broken(BlockEvent.BreakEvent e) {
        if (e.getPlayer() instanceof FakePlayer p && PROTECTED.contains(e.getPos())) { ASKED.add(p.getUniqueID()); e.setCanceled(true); }
    }
    @SubscribeEvent public static void placed(BlockEvent.EntityPlaceEvent e) {
        if (e.getEntity() instanceof EntityPlayer p && PROTECTED.contains(e.getPos())) { ASKED.add(p.getUniqueID()); e.setCanceled(true); }
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    private static EnergyStorage barrel(GameTestHelper h, BlockPos pos, int capacity, int stored) {
        EnergyStorage store = new EnergyStorage(capacity, capacity, capacity, stored);
        h.setBlock(pos, TestTank.BLOCK);
        TestTank.power(h, pos, store);
        return store;
    }

    private static PortPlate plate(Bench b, BlockPos block, EnumFacing side) {
        CableEntity c = b.bundle(block.offset(side));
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
        h.setBlock(B, Blocks.STONE);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        PortPlate plate = plate(b, B, EnumFacing.NORTH);
        ResKey stone = b.key("minecraft:stone"), cobble = b.key("minecraft:cobblestone");
        BlockPos at = h.absolutePos(B);
        PROTECTED.add(at);
        fit(b, plate, "world_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        h.runAfterDelay(40, () -> {
            h.assertBlockPresent(Blocks.STONE, B);
            b.check(ASKED.contains(b.player.getUniqueID()), "the break was not checked as the owner");
            PROTECTED.remove(at);
        });
        h.runAfterDelay(90, () -> {
            h.assertBlockPresent(Blocks.AIR, B);
            b.same(b.network(c).count(cobble), 1, "cobblestone broken into storage");
            h.setBlock(B, Blocks.BEDROCK);
        });
        h.runAfterDelay(140, () -> {
            h.assertBlockPresent(Blocks.BEDROCK, B);
            h.setBlock(B, Blocks.AIR);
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
            String why = b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH);
            b.check("siliconics.lay.protected".equals(why), "a cable went through a claim: " + why);
            b.check(ASKED.contains(b.player.getUniqueID()), "the cable was not checked as the player");
            for (BlockPos p = A.south(); !p.equals(B); p = p.south()) b.check(b.bundle(p) == null, "cable left at " + p);
        } finally { PROTECTED.remove(at); }
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        b.check(b.bundle(middle) != null, "no cable where it is allowed");
        h.succeed();
    }

    private static void powerCardMovesEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        EnergyStorage from = barrel(h, A, 100_000, 5_000), to = barrel(h, B, 100_000, 0);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        fit(b, plate(b, A, EnumFacing.SOUTH), "power_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        fit(b, plate(b, B, EnumFacing.NORTH), "power_card", CardSettings.DEFAULT.withMode(Mode.EXPORT));
        h.succeedWhen(() -> {
            b.same(to.getEnergyStored(), 5_000, "FE arrived");
            b.same(from.getEnergyStored(), 0, "FE left");
        });
    }

    private static void powerCableFeedsBlockThroughPlate(GameTestHelper h) {
        Bench b = new Bench(h);
        EnergyStorage from = barrel(h, A, 100_000, 3_000), to = barrel(h, B, 100_000, 0);
        b.fine(b.cable(CableType.POWER, -1, A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        // The import card makes the first barrel a source on the power cable. The second plate has no card at all.
        fit(b, plate(b, A, EnumFacing.SOUTH), "power_card", CardSettings.DEFAULT.withMode(Mode.IMPORT));
        h.succeedWhen(() -> {
            b.same(to.getEnergyStored(), 3_000, "FE arrived");
            b.same(from.getEnergyStored(), 0, "FE left");
        });
    }
}

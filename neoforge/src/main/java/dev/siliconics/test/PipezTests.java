package dev.siliconics.test;

import com.mojang.logging.LogUtils;
import de.maxhenkel.pipez.blocks.PipeBlock;
import dev.siliconics.platform.Faces;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;

/** FE that a pipe of Pipez takes out of one of our blocks and pushes into others. */
public final class PipezTests {
    private static final BlockPos FROM = new BlockPos(5, 1, 10);

    private PipezTests() {}

    public static void register() {
        SharedGameTests.add("pipezPowersOurBlocks", 160, PipezTests::power);
        SharedGameTests.add("pipezPowersCableThroughPlate", 240, PipezTests::plate);
    }

    /** A pipe that ends at a plate with an import card, and a power cable from there to a machine. */
    private static void plate(GameTestHelper h) {
        Bench b = new Bench(h);
        PipeBlock pipe = (PipeBlock) BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("pipez:energy_pipe")).orElseThrow();
        BlockPos end = FROM.east(3), machine = end.south(7);
        b.machine("battery_bank", FROM, Direction.NORTH);
        b.energy(FROM, 1_000_000);
        b.machine("lithography", machine, Direction.NORTH);
        for (int i = 1; i <= 3; i++) h.setBlock(FROM.east(i), pipe);
        b.fine(b.cable(dev.siliconics.core.CableType.POWER, -1, end, Direction.SOUTH, machine, Direction.NORTH));
        CardsTests.fit(b, CardsTests.plate(b, end, Direction.SOUTH), CardsTests.card("power_card", CardsTests.mode(dev.siliconics.automation.Mode.IMPORT)));
        for (int i = 1; i <= 3; i++) h.getLevel().neighborChanged(h.absolutePos(FROM.east(i)), pipe, h.absolutePos(FROM.east(i)));
        pipe.setExtracting(h.getLevel(), h.absolutePos(FROM.east()), Direction.WEST, true);
        h.runAfterDelay(200, () -> {
            LogUtils.getLogger().info("Pipez: the machine behind the plate holds {} FE, the bank {}", fe(b, machine), fe(b, FROM));
            b.check(fe(b, machine) > 0, "no FE came through the plate");
            h.succeed();
        });
    }

    private static long fe(Bench b, BlockPos pos) { return ((Faces.Energy) b.h.getLevel().getBlockEntity(b.h.absolutePos(pos))).energyAt(Direction.NORTH).stored(); }

    private static void power(GameTestHelper h) {
        Bench b = new Bench(h);
        PipeBlock pipe = (PipeBlock) BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("pipez:energy_pipe")).orElseThrow();
        b.machine("battery_bank", FROM, Direction.NORTH);
        b.energy(FROM, 1_000_000);
        List<String> names = List.of("lithography", "power_injector", "nas_8", "capacitor");
        for (int i = 0; i < names.size(); i++) b.machine(names.get(i), FROM.east(2 + i * 2).south(), Direction.NORTH);
        int length = names.size() * 2;
        for (int i = 1; i <= length; i++) h.setBlock(FROM.east(i), pipe);
        for (int i = 1; i <= length; i++) h.getLevel().neighborChanged(h.absolutePos(FROM.east(i)), pipe, h.absolutePos(FROM.east(i)));
        pipe.setExtracting(h.getLevel(), h.absolutePos(FROM.east()), Direction.WEST, true);
        h.runAfterDelay(140, () -> {
            for (int i = 0; i < names.size(); i++) {
                long got = fe(b, FROM.east(2 + i * 2).south());
                LogUtils.getLogger().info("Pipez: {} holds {} FE", names.get(i), got);
                b.check(got > 0, "no FE reached the " + names.get(i));
            }
            b.check(fe(b, FROM) < 1_000_000, "the bank gave nothing");
            h.succeed();
        });
    }
}

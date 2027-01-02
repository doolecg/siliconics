package dev.siliconics.test;

import dev.siliconics.core.CableType;
import dev.siliconics.energy.Energy;
import dev.siliconics.energy.EnergyStore;
import dev.siliconics.making.Generator;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Battery banks, capacitors and the heavy cable between them. */
final class EnergyTests {
    private EnergyTests() {}

    static void register() {
        SharedGameTests.add("storesFillFromSpareOnly", 200, EnergyTests::storesFillFromSpareOnly);
        SharedGameTests.add("storesDoNotPassEnergyRound", 200, EnergyTests::storesDoNotPassEnergyRound);
        SharedGameTests.add("touchingBanksShare", 200, EnergyTests::touchingBanksShare);
        SharedGameTests.add("bankGivesNoFasterThanItsRate", 100, EnergyTests::bankGivesNoFasterThanItsRate);
        SharedGameTests.add("storeKeepsChargeAsItem", 100, EnergyTests::storeKeepsChargeAsItem);
        SharedGameTests.add("heavyCableOnlyWhereItFits", 100, EnergyTests::heavyCableOnlyWhereItFits);
        SharedGameTests.add("storesHumWhileEnergyMoves", 200, EnergyTests::storesHumWhileEnergyMoves);
        SharedGameTests.quiet("powerIsPlannedOnlyWhenItChanges", 400, EnergyTests::powerIsPlannedOnlyWhenItChanges);
    }

    private static final BlockPos A = new BlockPos(4, 2, 4), B = new BlockPos(8, 2, 4), C = new BlockPos(12, 2, 4);

    private static EnergyStore store(Bench b, String kind, BlockPos at) { return (EnergyStore) b.machine(kind, at, Direction.NORTH); }

    /** Planning for every base twice a second was half of what the mod cost a server at rest. */
    private static void powerIsPlannedOnlyWhenItChanges(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos[] switches = {A.south(6), B.south(6)};
        store(b, "battery_bank", A).energy().insert(1_000_000, true);
        store(b, "battery_bank", B).energy().insert(1_000_000, true);
        for (int i = 0; i < 2; i++) {
            b.machine("switch_24", switches[i], Direction.NORTH);
            b.fine(b.cable(CableType.POWER, -1, i == 0 ? A : B, Direction.SOUTH, switches[i], Direction.NORTH));
        }
        NetDevice one = ((DeviceHost) h.getLevel().getBlockEntity(h.absolutePos(switches[0]))).deviceAt(Direction.NORTH, 0.5), two = ((DeviceHost) h.getLevel().getBlockEntity(h.absolutePos(switches[1]))).deviceAt(Direction.NORTH, 0.5);
        PowerGrid power = b.networks().power();
        int[] before = new int[2];
        h.runAfterDelay(40, () -> { before[0] = power.plans(one); before[1] = power.plans(two); });
        h.runAfterDelay(240, () -> {
            b.check(one.power() > 0.99 && two.power() > 0.99, "a switch has no power: " + one.power() + ", " + two.power());
            b.check(power.plans(one) - before[0] <= 4, "power at rest was planned " + (power.plans(one) - before[0]) + " times in 200 ticks");
            // Empty now, so the switch goes dark and the bank wants energy.
            ((EnergyStore) h.getLevel().getBlockEntity(h.absolutePos(A))).energy().extract(Long.MAX_VALUE / 4, true);
        });
        h.runAfterDelay(300, () -> {
            b.check(one.power() < 0.01, "the switch still has power from an empty bank: " + one.power());
            b.check(two.power() > 0.99, "the other switch lost its power too: " + two.power());
            h.succeed();
        });
    }

    private static void storesHumWhileEnergyMoves(GameTestHelper h) {
        Bench b = new Bench(h);
        var stores = java.util.List.of(store(b, "battery_bank", A), store(b, "capacitor", C));
        boolean[] feeding = {true};
        h.onEachTick(() -> { if (feeding[0]) stores.forEach(s -> s.energyAt(null).insert(1_000, true)); });
        h.runAfterDelay(70, () -> {
            for (EnergyStore s : stores) b.check(Bench.hums((Audible) s).equals(java.util.List.of(s instanceof dev.siliconics.energy.CapacitorEntity ? Sounds.CAPACITOR_LOOP : Sounds.POWER_LOOP)), "no hum while energy goes in: " + s);
            feeding[0] = false;
            h.runAfterDelay(90, () -> {
                for (EnergyStore s : stores) b.check(Bench.hums((Audible) s).isEmpty(), "it hums with nothing moving: " + s);
                h.succeed();
            });
        });
    }

    private static void storesFillFromSpareOnly(GameTestHelper h) {
        Bench b = new Bench(h);
        Generator source = (Generator) b.machine("generator", A, Direction.NORTH);
        EnergyStore bank = store(b, "battery_bank", B);
        var pc = b.computer(C);
        b.fine(b.cable(CableType.POWER, -1, A, Direction.SOUTH, B, Direction.SOUTH));
        b.fine(b.cable(CableType.POWER, -1, B, Direction.NORTH, C, Direction.NORTH));
        b.energy(A);
        h.runAfterDelay(40, () -> {
            b.check(bank.energy().stored() > 0, "the bank took nothing from a full generator");
            b.check(pc.power() > 0.99, "the computer is short of power while the bank fills: " + pc.power());
            // With nothing coming in any more, the bank keeps the computer going.
            source.energyAt(null).extract(Long.MAX_VALUE / 4, true);
            bank.energy().insert(1_000_000, true);
            b.drain(pc);
            long before = bank.energy().stored();
            h.runAfterDelay(60, () -> {
                b.check(pc.power() > 0.99, "the bank does not feed the computer: " + pc.power());
                b.check(bank.energy().stored() < before, "the bank gave nothing");
                h.succeed();
            });
        });
    }

    private static void storesDoNotPassEnergyRound(GameTestHelper h) {
        Bench b = new Bench(h);
        EnergyStore one = store(b, "battery_bank", A), two = store(b, "capacitor", C);
        b.fine(b.cable(CableType.HEAVY, -1, A, Direction.EAST, C, Direction.WEST));
        one.energy().insert(5_000_000, true);
        h.runAfterDelay(100, () -> {
            b.same(one.energy().stored(), 5_000_000, "energy in the bank, with no source but another store");
            b.same(two.energy().stored(), 0, "energy that moved to the capacitor");
            h.succeed();
        });
    }

    private static void touchingBanksShare(GameTestHelper h) {
        Bench b = new Bench(h);
        EnergyStore one = store(b, "battery_bank", A), two = store(b, "battery_bank", A.above());
        var pc = b.computer(C);
        b.fine(b.cable(CableType.POWER, -1, A, Direction.EAST, C, Direction.WEST));
        two.energy().insert(1_000_000, true);
        b.drain(pc);
        h.runAfterDelay(60, () -> {
            b.check(pc.power() > 0.99, "the upper bank does not reach the cable on the lower one: " + pc.power());
            b.check(two.energy().stored() < 1_000_000, "the banks gave nothing");
            b.same(one.energy().stored(), two.energy().stored(), "energy seen from the lower bank");
            h.succeed();
        });
    }

    private static void bankGivesNoFasterThanItsRate(GameTestHelper h) {
        Bench b = new Bench(h);
        EnergyStore bank = store(b, "battery_bank", A), burst = store(b, "capacitor", B);
        bank.energy().insert(3_000_000, true);
        burst.energy().insert(3_000_000, true);
        b.same(bank.energyAt(null).extract(1_000_000, true), Energy.BANK_RATE.get(), "FE from a bank in one tick");
        b.same(bank.energyAt(null).extract(1_000_000, true), 0, "FE more in the same tick");
        b.same(burst.energyAt(null).extract(1_000_000, true), 1_000_000, "FE from a capacitor in one tick");
        h.succeed();
    }

    private static void storeKeepsChargeAsItem(GameTestHelper h) {
        Bench b = new Bench(h);
        EnergyStore bank = store(b, "battery_bank", A);
        bank.energy().insert(Energy.BANK_FE.get() / 2, true);
        BlockPos at = h.absolutePos(A);
        ItemStack drop = Block.getDrops(h.getBlockState(A), h.getLevel(), at, bank, b.player, ItemStack.EMPTY).getFirst();
        b.same(drop.getOrDefault(Energy.CHARGE.get(), 0L), Energy.BANK_FE.get() / 2, "charge in the item");
        EnergyStore next = store(b, "battery_bank", B);
        next.applyComponentsFromItemStack(drop);
        b.same(next.energy().stored(), Energy.BANK_FE.get() / 2, "charge once placed again");
        h.succeed();
    }

    private static void heavyCableOnlyWhereItFits(GameTestHelper h) {
        Bench b = new Bench(h);
        store(b, "battery_bank", A);
        store(b, "capacitor", B);
        b.computer(C);
        b.fine(b.cable(CableType.HEAVY, -1, A, Direction.EAST, B, Direction.WEST));
        String refused = b.cable(CableType.HEAVY, -1, B, Direction.EAST, C, Direction.WEST);
        b.check(refused != null && refused.startsWith("siliconics.lay.no_heavy_port"), "heavy cable into a computer: " + refused);
        h.succeed();
    }
}

package dev.siliconics.test;

import dev.siliconics.pocket.Pocket;
import dev.siliconics.pocket.WorldBay;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.Qpus;
import dev.siliconics.sound.Sounds;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;

/** Qubits that a quantum computer lends to pads, sensors and terminals. */
final class LendingTests {
    private LendingTests() {}

    static void register() {
        SharedGameTests.add("loanLeavesOneQubit", 200, LendingTests::loanLeavesOneQubit);
        SharedGameTests.add("loanEndsByItself", 300, LendingTests::loanEndsByItself);
        SharedGameTests.add("worldComesBeforeLoans", 400, LendingTests::worldComesBeforeLoans);
        SharedGameTests.add("lentQubitsCountAsWork", 600, h -> faultWith(h, 255, 115));
        SharedGameTests.add("idleComputerIsNotDamaged", 600, h -> faultWith(h, 0, 128));
        SharedGameTests.add("notStartedLendsNothing", 200, LendingTests::notStartedLendsNothing);
        SharedGameTests.add("lentQubitsAreHeard", 300, LendingTests::lentQubitsAreHeard);
    }

    static boolean lend(Cryostat c, Object holder, int qubits) { return c.lend(holder, Component.literal("test"), qubits); }

    private static void loanLeavesOneQubit(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.computer(b);
        h.runAfterDelay(PocketTests.START, () -> {
            b.check(!lend(c, "a", 256), "it lent its last qubit");
            b.check(lend(c, "a", 255), "it lent nothing");
            h.runAfterDelay(2, () -> {
                b.same(c.qubits(), 1, "qubits left");
                h.succeed();
            });
        });
    }

    /** A running computer hums, and one that lends qubits is heard to calculate as well. */
    private static void lentQubitsAreHeard(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.computer(b);
        h.runAfterDelay(PocketTests.START, () -> {
            b.check(Bench.hums(c).contains(Sounds.QUANTUM_LOOP), "a running computer does not hum: " + Bench.hums(c));
            b.check(!Bench.hums(c).contains(Sounds.QUBIT_LOOP), "an idle computer calculates");
            b.check(lend(c, "a", 100), "it lent nothing");
            h.runAfterDelay(25, () -> {
                b.check(Bench.hums(c).contains(Sounds.QUBIT_LOOP), "it lends without a sound: " + Bench.hums(c));
                // The loan runs out after two seconds, and the computer looks once a second.
                h.runAfterDelay(50, () -> {
                    b.check(!Bench.hums(c).contains(Sounds.QUBIT_LOOP), "it calculates after the loan");
                    h.succeed();
                });
            });
        });
    }

    private static void loanEndsByItself(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.computer(b);
        h.runAfterDelay(PocketTests.START, () -> {
            b.check(lend(c, "a", 100), "it lent nothing");
            h.runAfterDelay(30, () -> {
                b.check(lend(c, "a", 100), "it did not renew the loan");
                h.runAfterDelay(30, () -> b.same(c.qubits(), 156, "qubits while the loan is renewed"));
                h.runAfterDelay(45, () -> {
                    b.same(c.qubits(), 256, "qubits after the loan");
                    h.succeed();
                });
            });
        });
    }

    private static void worldComesBeforeLoans(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.served(b);
        WorldLoader l = PocketTests.loader(b, "world_disk");
        PocketTests.port(b, PocketTests.PAD, Direction.DOWN);
        h.onEachTick(() -> lend(c, "a", 253));
        h.runAfterDelay(PocketTests.START, () -> {
            Pocket p = PocketTests.stored(b, l);
            h.runAfterDelay(5, () -> {
                b.check(c.lendsTo("a"), "it lent nothing");
                b.check(p.qubits() > 2, "the world is too small for this test");
                b.check(l.send(b.player), "the loader kept the disk: " + l.said());
                h.runAfterDelay(45, () -> {
                    b.check(c.worlds().status(0) == WorldBay.Status.RUNNING, "the world does not run: " + c.worlds().status(0));
                    b.check(!c.lendsTo("a"), "the loan did not end");
                    b.same(c.qubits(), 256 - p.qubits(), "qubits left");
                    h.succeed();
                });
            });
        });
    }

    /** Its own store lasts 200 ticks without the capacitor. */
    private static void faultWith(GameTestHelper h, int lent, int left) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.computer(b);
        h.onEachTick(() -> {
            if (lent > 0) lend(c, "a", lent);
            if (h.getTick() > PocketTests.START) PocketTests.capacitor(b).energy().extract(Long.MAX_VALUE / 4, true);
        });
        h.runAfterDelay(PocketTests.START, () -> b.check(c.started(), "the computer did not start"));
        h.runAfterDelay(PocketTests.START + 230, () -> {
            b.check(!c.started(), "it still runs");
            b.same(Qpus.qubits(h.getLevel().registryAccess(), c.getItem(Cryostat.QPU)), left, "qubits of the QPU");
            h.succeed();
        });
    }

    private static void notStartedLendsNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.computer(b);
        PocketTests.capacitor(b).energy().extract(Long.MAX_VALUE / 4, true);
        h.runAfterDelay(PocketTests.START, () -> {
            b.check(!c.started() && !lend(c, "a", 1), "it lends without having started");
            h.succeed();
        });
    }
}

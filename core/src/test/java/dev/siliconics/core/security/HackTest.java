package dev.siliconics.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HackTest {
    private static final HackSettings ON = HackSettings.DEFAULT.withEnabled(true);
    private static final long SECOND = 20;

    private static Hack begin(Hack.Goal goal, int tier) {
        return Hack.start(goal, tier, 0, true, 0, ON).orElseThrow();
    }

    private static Hack active(Hack.Goal goal) { return begin(goal, 0).update(30 * SECOND, true, true, ON); }

    @Test void offByDefault() {
        assertTrue(Hack.start(Hack.Goal.VIEW, 0, 0, true, 0, HackSettings.DEFAULT).isEmpty());
        assertTrue(begin(Hack.Goal.VIEW, 0).update(1, true, true, HackSettings.DEFAULT).ended());
    }
    @Test void takesThirtySeconds() {
        Hack hack = begin(Hack.Goal.VIEW, 0);
        assertFalse(hack.update(30 * SECOND - 1, true, true, ON).canView());
        assertTrue(hack.update(30 * SECOND, true, true, ON).canView());
    }
    @Test void firewallAddsTime() {
        Hack hack = begin(Hack.Goal.VIEW, 2);
        assertFalse(hack.update(90 * SECOND - 1, true, true, ON).canView());
        assertTrue(hack.update(90 * SECOND, true, true, ON).canView());
    }
    @Test void cuttingTheLinkEndsItAtOnce() {
        assertTrue(begin(Hack.Goal.VIEW, 0).update(1, false, true, ON).ended());
        Hack cut = active(Hack.Goal.VIEW).update(31 * SECOND, false, true, ON);
        assertTrue(cut.ended());
        assertFalse(cut.canView());
        assertTrue(cut.update(32 * SECOND, true, true, ON).ended());
    }
    @Test void theftRateCapped() {
        Hack hack = active(Hack.Goal.TAKE);
        hack = hack.take(30 * SECOND, ON).orElseThrow();
        assertTrue(hack.take(40 * SECOND - 1, ON).isEmpty());
        assertTrue(hack.take(40 * SECOND, ON).isPresent());
    }
    @Test void onlyATakeHackTakes() {
        assertTrue(active(Hack.Goal.VIEW).take(60 * SECOND, ON).isEmpty());
        assertTrue(begin(Hack.Goal.TAKE, 0).take(60 * SECOND, ON).isEmpty());
    }
    @Test void slowHalvesSpeedForAMinuteThenWaitsTen() {
        Hack hack = active(Hack.Goal.SLOW);
        assertEquals(.5, hack.speedFactor(ON));
        Hack nearly = hack.update(90 * SECOND - 1, true, true, ON);
        assertEquals(.5, nearly.speedFactor(ON));
        Hack done = nearly.update(90 * SECOND, true, true, ON);
        assertTrue(done.ended());
        assertEquals(1, done.speedFactor(ON));
        long ready = done.readyAgainAt(ON);
        assertEquals(690 * SECOND, ready);
        assertTrue(Hack.start(Hack.Goal.SLOW, 0, ready - 1, true, ready, ON).isEmpty());
        assertTrue(Hack.start(Hack.Goal.SLOW, 0, ready, true, ready, ON).isPresent());
        assertTrue(Hack.start(Hack.Goal.VIEW, 0, ready - 1, true, ready, ON).isPresent());
    }
    @Test void slowCutShortStillHasTheWait() {
        Hack cut = active(Hack.Goal.SLOW).update(40 * SECOND, false, true, ON);
        assertEquals(640 * SECOND, cut.readyAgainAt(ON));
    }
    @Test void slowThatNeverConnectedHasNoWait() {
        assertEquals(0, begin(Hack.Goal.SLOW, 0).update(1, false, true, ON).readyAgainAt(ON));
    }
    @Test void offlineOwnerSafe() {
        assertTrue(Hack.start(Hack.Goal.TAKE, 0, 0, false, 0, ON).isEmpty());
        assertTrue(active(Hack.Goal.TAKE).update(31 * SECOND, true, false, ON).ended());
        HackSettings anyTime = new HackSettings(true, 30, 30, 10, 60, 600, 0.5, false);
        assertTrue(Hack.start(Hack.Goal.TAKE, 0, 0, false, 0, anyTime).isPresent());
    }
}

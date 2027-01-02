package dev.siliconics.core.craft;

import static dev.siliconics.core.craft.Books.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JobTest {
    private static Job job(Books books, String want, long amount, Object... stock) {
        Plan plan = Planner.plan(key(want), amount, stock(stock), books.book());
        assertTrue(plan.canStart(), plan.missing().toString());
        return new Job(plan, plan.used());
    }

    private static Books planks() {
        Books b = new Books();
        b.craft("planks", "planks", 4, in(1, "log"));
        return b;
    }

    /** Planks, then glass from a furnace, then a window from both. */
    private static Books windows() {
        Books b = planks();
        b.machine("glass", "furnace", "glass", 1, in(1, "sand"));
        b.craft("window", "window", 1, in(1, "planks"), in(2, "glass"));
        return b;
    }

    private static void run(Job job, TestHost host, double ops) {
        for (int tick = 0; tick < 10_000 && !job.isDone(); tick++) {
            host.advance(job, ops, 1);
            host.tickMachines();
        }
        assertTrue(job.isDone(), "job never finished");
    }

    private static Map<ResKey, Long> total(Job job, TestHost host) {
        Map<ResKey, Long> total = new HashMap<>(host.stored);
        job.held().forEach((k, v) -> total.merge(k, v, Long::sum));
        return TestHost.clean(total);
    }

    @Test void finishedJobReturnsResultsAndLeftovers() {
        Job job = job(planks(), "planks", 6, "log", 5);
        TestHost host = new TestHost();
        run(job, host, 20);
        assertEquals(map("planks", 8), host.stored);
        assertEquals(1.0, job.progress());
    }

    @Test void slowComputerStillFinishes() {
        Job job = job(planks(), "planks", 8, "log", 2);
        TestHost host = new TestHost();
        for (int tick = 0; tick < 20; tick++) host.advance(job, 1, 1);
        assertEquals(0.5, job.progress(), "twenty operations make one craft");
        assertEquals(Job.Reason.SLOW_CPU, job.status(Job.Shortage.CPU).reason());
        assertEquals(Job.Reason.SLOW_RAM, job.status(Job.Shortage.RAM).reason());
        assertEquals(Job.Reason.CRAFTING, job.status(Job.Shortage.NONE).reason());
    }

    @Test void overloadedJobsAllProgress() {
        JobBoard board = new JobBoard();
        TestHost host = new TestHost();
        List<Job> jobs = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            Job job = job(planks(), "planks", 40, "log", 10);
            jobs.add(job);
            board.add(job);
        }
        for (int tick = 0; tick < 500; tick++) board.advance(5, 1, host);
        for (Job job : jobs) assertTrue(job.progress() > 0, "every job moves");
        for (int tick = 0; tick < 1000; tick++) board.advance(5, 1, host);
        assertTrue(board.jobs().isEmpty());
        assertEquals(map("planks", 1000), host.stored);
    }

    @Test void idleShareGoesToJobsThatCanUseIt() {
        JobBoard board = new JobBoard();
        TestHost host = new TestHost();
        host.busy = "furnace";
        Books b = windows();
        board.add(job(b, "glass", 5, "sand", 5));
        Job planks = job(b, "planks", 40, "log", 10);
        board.add(planks);
        for (int tick = 0; tick < 7; tick++) board.advance(40, 1, host);
        assertTrue(planks.isDone(), "a job stuck on a machine must not hold half the processor");
    }

    @Test void gpuBatchesSameRecipe() {
        Job job = job(planks(), "planks", 256, "log", 64);
        TestHost host = new TestHost();
        host.advance(job, 20, 16);
        assertEquals(0.25, job.progress());
        assertEquals(Job.Reason.BATCHING, job.status(Job.Shortage.NONE).reason());
        for (int i = 0; i < 3; i++) host.advance(job, 20, 16);
        assertTrue(job.isDone());
    }

    @Test void busyMachineDoesNotBlockOtherSteps() {
        Job job = job(windows(), "window", 4, "log", 1, "sand", 8);
        TestHost host = new TestHost();
        host.busy = "furnace";
        for (int tick = 0; tick < 10; tick++) host.advance(job, 20, 1);
        assertEquals(4, job.held().get(key("planks")), "planks are cut while the furnace is busy");
        Job.Status status = job.status(Job.Shortage.NONE);
        assertEquals(Job.Reason.WAITING_FOR_MACHINE, status.reason());
        assertEquals("furnace", status.machine());
        host.busy = null;
        run(job, host, 20);
        assertEquals(map("window", 4), host.stored);
    }

    @Test void independentStepsShareASlowProcessor() {
        Books b = new Books();
        b.craft("a", "a", 1, in(1, "x"));
        b.craft("b", "b", 1, in(1, "x"));
        b.craft("ab", "ab", 1, in(50, "a"), in(50, "b"));
        Job job = job(b, "ab", 1, "x", 100);
        TestHost host = new TestHost();
        for (int tick = 0; tick < 4; tick++) host.advance(job, 20, 1);
        assertEquals(2, job.held().get(key("a")));
        assertEquals(2, job.held().get(key("b")));
    }

    /** A later step must not be promised an item that an earlier one is also about to take. */
    @Test void twoStepsNeverSpendTheSameItem() {
        Books b = new Books();
        Recipe x = b.machine("x", "press", "x", 1, in(1, "y"));
        Recipe p = b.craft("p", "p", 1, in(1, "x"));
        Recipe q = b.craft("q", "q", 1, in(1, "x"));
        Recipe r = b.craft("r", "r", 1, in(1, "p"), in(1, "q"));
        Plan plan = new Plan(amount("r", 1), map("x", 1, "y", 1),
                List.of(new Step(x, 1), new Step(p, 1), new Step(q, 1), new Step(r, 1)), map(), map("r", 1), 4, 68, false);
        Job job = new Job(plan, plan.used());
        TestHost host = new TestHost();
        host.busy = "press";
        host.advance(job, 1000, 1);
        job.held().forEach((k, v) -> assertTrue(v > 0, k + " was spent twice"));
        assertEquals(1, job.held().getOrDefault(key("p"), 0L) + job.held().getOrDefault(key("q"), 0L));
        host.busy = null;
        run(job, host, 20);
        assertEquals(map("r", 1), host.stored);
    }

    @Test void missingFabricatorIsNamed() {
        Job job = job(planks(), "planks", 8, "log", 2);
        TestHost host = new TestHost();
        host.workers.clear();
        host.advance(job, 100, 1);
        assertEquals(0, job.progress());
        assertEquals(Job.Reason.NO_FABRICATOR, job.status(Job.Shortage.CPU).reason());
    }

    @Test void fullStorageKeepsResults() {
        Job job = job(planks(), "planks", 8, "log", 2);
        TestHost host = new TestHost();
        host.full = true;
        for (int tick = 0; tick < 10; tick++) host.advance(job, 20, 1);
        assertFalse(job.isDone());
        assertEquals(map("planks", 8), job.held());
        assertEquals(Job.Reason.STORAGE_FULL, job.status(Job.Shortage.NONE).reason());
        host.full = false;
        host.advance(job, 0, 1);
        assertTrue(job.isDone());
        assertEquals(map("planks", 8), host.stored);
    }

    @Test void cancelReturnsEverything() {
        Job job = job(windows(), "window", 4, "log", 1, "sand", 8);
        TestHost host = new TestHost();
        for (int tick = 0; tick < 3; tick++) host.advance(job, 20, 1);
        assertFalse(job.due().isEmpty(), "something is in the furnace");
        job.cancel(host);
        assertTrue(job.held().isEmpty());
        assertFalse(job.isDone(), "still waiting for the furnace");
        host.tickMachines();
        host.advance(job, 20, 1);
        assertTrue(job.isDone());
        long sent = host.sent.size();
        assertEquals(sent, host.stored.get(key("glass")));
        assertEquals(8 - sent, host.stored.getOrDefault(key("sand"), 0L));
        assertEquals(4, host.stored.getOrDefault(key("planks"), 0L) + host.stored.getOrDefault(key("log"), 0L) * 4);
    }

    @Test void cancelledJobEndsWhenItsResultsReachStorageByAnotherWay() {
        Job job = job(windows(), "window", 4, "log", 1, "sand", 8);
        TestHost host = new TestHost();
        JobBoard board = new JobBoard();
        board.add(job);
        for (int tick = 0; tick < 3; tick++) host.advance(job, 20, 1);
        ResKey glass = key("glass");
        long due = job.due().get(glass);
        board.stored(glass, due);
        assertEquals(due, job.due().get(glass), "a running job still gets its own");
        job.cancel(host);
        board.stored(glass, due - 1);
        assertEquals(1, job.due().get(glass));
        board.stored(glass, 5);
        board.advance(0, 1, host);
        assertTrue(board.jobs().isEmpty());
    }

    @Test void cancellingAgainWritesOffResultsThatNeverReturn() {
        Job job = job(windows(), "window", 4, "log", 1, "sand", 8);
        TestHost host = new TestHost();
        JobBoard board = new JobBoard();
        board.add(job);
        for (int tick = 0; tick < 3; tick++) host.advance(job, 20, 1);
        ResKey glass = key("glass");
        assertTrue(board.awaits(glass), "the running job waits for the furnace");
        job.cancel(host);
        assertFalse(board.awaits(glass), "a cancelled job does not hold machines up");
        // The furnace is gone, so nothing is handed back.
        host.advance(job, 20, 1);
        assertFalse(job.isDone(), "still owed results");
        job.cancel(host);
        assertTrue(job.due().isEmpty());
        board.advance(0, 1, host);
        assertTrue(job.isDone());
        assertTrue(board.jobs().isEmpty(), "the job is dropped from the board");
    }

    @Test void jobRoundTripKeepsTotals() {
        Plan plan = Planner.plan(key("window"), 8, stock("log", 2, "sand", 16), windows().book());
        Job job = new Job(plan, plan.used());
        TestHost host = new TestHost();
        for (int tick = 0; tick < 200 && !job.isDone(); tick++) {
            host.advance(job, 13, 1);
            double progress = job.progress();
            Map<ResKey, Long> due = job.due();
            Map<ResKey, Long> before = total(job, host);
            job = Job.load(job.save());
            assertEquals(before, total(job, host));
            assertEquals(due, job.due());
            assertEquals(progress, job.progress());
            if (tick % 3 == 0) host.tickMachines();
        }
        assertTrue(job.isDone());
        assertEquals(TestHost.expected(plan), host.stored);
    }

    @Test void jobNeedsTheReservedItems() {
        Plan plan = Planner.plan(key("planks"), 8, stock("log", 2), planks().book());
        assertThrows(IllegalArgumentException.class, () -> new Job(plan, map("log", 1)));
        Plan missing = Planner.plan(key("planks"), 8, stock(), planks().book());
        assertThrows(IllegalArgumentException.class, () -> new Job(missing, map()));
    }

    /** A host whose only workers take this many ticks each. */
    private static TestHost benches(int... ticks) {
        TestHost host = new TestHost();
        host.workers.clear();
        for (int i = 0; i < ticks.length; i++) host.workers.add(new TestHost.Bench(i + 1, ticks[i]));
        return host;
    }

    private static int ticksToFinish(JobBoard board, TestHost host, int width) {
        int ticks = 0;
        for (; ticks < 100_000 && !board.jobs().isEmpty(); ticks++) board.advance(1_000, width, host);
        assertTrue(board.jobs().isEmpty(), "never finished");
        return ticks;
    }

    private static JobBoard board(Job... jobs) {
        JobBoard board = new JobBoard();
        for (Job job : jobs) board.add(job);
        return board;
    }

    @Test void aBatchTakesItsTime() {
        TestHost host = benches(10);
        assertEquals(41, ticksToFinish(board(job(planks(), "planks", 16, "log", 4)), host, 1), "four batches of ten ticks, and one to see the last end");
        assertEquals(map("planks", 16), host.stored);
    }

    @Test void moreWorkersCraftSideBySide() {
        assertEquals(21, ticksToFinish(board(job(planks(), "planks", 32, "log", 8)), benches(10, 10, 10, 10), 1));
        assertEquals(6, ticksToFinish(board(job(planks(), "planks", 32, "log", 8)), benches(5), 8), "a graphics card puts eight into one batch");
    }

    @Test void workersTakeDifferentSteps() {
        Books b = new Books();
        b.craft("a", "a", 1, in(1, "x"));
        b.craft("b", "b", 1, in(1, "x"));
        b.craft("ab", "ab", 1, in(9, "a"), in(9, "b"));
        Job job = job(b, "ab", 1, "x", 18);
        TestHost host = benches(10, 10);
        host.advance(job, 1_000, 1);
        assertEquals(List.of("a", "b"), job.batches().stream().map(x -> x.recipe().id()).sorted().toList());
    }

    @Test void progressMovesDuringABatch() {
        Job job = job(planks(), "planks", 8, "log", 2);
        TestHost host = benches(10);
        for (int tick = 0; tick < 6; tick++) host.advance(job, 20, 1);
        assertEquals(0.25, job.progress(), 1e-9, "half of the first of two");
        assertEquals(0.5, job.batches().getFirst().progress(), 1e-9);
        assertEquals(Job.Reason.CRAFTING, job.status(Job.Shortage.NONE).reason());
    }

    @Test void aLostWorkerGivesItsBatchBack() {
        Job job = job(planks(), "planks", 8, "log", 2);
        TestHost host = benches(10);
        for (int tick = 0; tick < 5; tick++) host.advance(job, 20, 1);
        assertEquals(1, job.batches().size());
        host.workers.clear();
        host.advance(job, 20, 1);
        assertTrue(job.batches().isEmpty());
        assertEquals(map("log", 2), job.held());
        assertEquals(0, job.progress());
        assertEquals(Job.Reason.NO_FABRICATOR, job.status(Job.Shortage.NONE).reason());
        host.workers.add(new TestHost.Bench(7, 10));
        ticksToFinish(board(job), host, 1);
        assertEquals(map("planks", 8), host.stored);
    }

    @Test void cancelTakesBatchesBack() {
        Job job = job(planks(), "planks", 40, "log", 10);
        TestHost host = benches(10, 10, 10);
        for (int tick = 0; tick < 15; tick++) host.advance(job, 1_000, 1);
        assertEquals(3, job.batches().size());
        job.cancel(host);
        assertTrue(job.isDone());
        assertEquals(map("log", 7, "planks", 12), host.stored);
    }

    @Test void savingDuringABatchLosesNothing() {
        Job job = job(planks(), "planks", 40, "log", 10);
        TestHost host = benches(10, 10, 10);
        for (int tick = 0; tick < 15; tick++) host.advance(job, 1_000, 1);
        Job again = Job.load(job.save());
        assertEquals(map("log", 7), again.held(), "a batch in work is saved as not begun");
        ticksToFinish(board(again), host, 1);
        assertEquals(map("planks", 40), host.stored);
    }

    @Test void jobsShareTheWorkers() {
        Job one = job(planks(), "planks", 400, "log", 100), two = job(planks(), "planks", 400, "log", 100);
        JobBoard board = board(one, two);
        TestHost host = benches(10, 10, 10, 10);
        board.advance(1_000, 1, host);
        assertEquals(2, one.batches().size());
        assertEquals(2, two.batches().size());
    }

    @Test void oneWorkerServesJobsInTurn() {
        Job one = job(planks(), "planks", 40, "log", 10), two = job(planks(), "planks", 40, "log", 10);
        JobBoard board = board(one, two);
        TestHost host = benches(10);
        board.advance(1_000, 1, host);
        Job idle = one.batches().isEmpty() ? one : two;
        assertEquals(Job.Reason.FABRICATORS_BUSY, idle.status(Job.Shortage.CPU).reason());
        for (int tick = 0; tick < 100; tick++) board.advance(1_000, 1, host);
        assertEquals(one.progress(), two.progress(), 0.11, "neither waits for the other to end");
    }

    @Test void aSlowJobLeavesWorkersToOthers() {
        Books b = windows();
        Job glass = job(b, "glass", 5, "sand", 5), planks = job(b, "planks", 40, "log", 10);
        TestHost host = benches(10, 10, 10, 10);
        host.busy = "furnace";
        board(glass, planks).advance(1_000, 1, host);
        assertEquals(4, planks.batches().size(), "a job that needs no fabricator keeps none free");
    }

    @Test void anOrderGoesToItsOwnWorkerFirst() {
        Job job = job(planks(), "planks", 4, "log", 1);
        job.home(3);
        TestHost host = benches(10, 10, 10);
        host.advance(job, 20, 1);
        assertEquals(3, job.batches().getFirst().worker().id());
        assertEquals(3, Job.load(job.save()).home());
    }

    @Test void aFasterWorkerCountsAtOnce() {
        Job job = job(planks(), "planks", 4, "log", 1);
        int[] ticks = {10};
        TestHost host = benches();
        host.workers.add(new Worker() {
            @Override public long id() { return 1; }
            @Override public int ticks() { return ticks[0]; }
        });
        for (int tick = 0; tick < 6; tick++) host.advance(job, 20, 1);
        ticks[0] = 2;
        host.advance(job, 20, 1);
        assertTrue(job.isDone(), "half done, then half of two ticks");
    }
}

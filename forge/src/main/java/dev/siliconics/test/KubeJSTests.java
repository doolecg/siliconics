package dev.siliconics.test;

import dev.latvian.mods.kubejs.script.ScriptType;
import dev.siliconics.api.CraftPlan;
import dev.siliconics.api.JobInfo;
import dev.siliconics.api.NetworkAccess;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.computer.Computer;
import dev.siliconics.forge.compat.SiliconicsKubeJS;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;

/** The KubeJS events, read by a listener added as a server script would add it. Registered only with KubeJS present. */
public final class KubeJSTests {
    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    private KubeJSTests() {}

    public static void register() { SharedGameTests.add("kubejsSeesJobs", 200, KubeJSTests::kubejsSeesJobs); }

    private static void kubejsSeesJobs(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        b.machine("fabricator", B, Direction.NORTH);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        Resource log = Resource.item("minecraft:oak_log"), planks = Resource.item("minecraft:oak_planks");
        List<SiliconicsKubeJS.Job> started = new CopyOnWriteArrayList<>(), finished = new CopyOnWriteArrayList<>();
        long[] network = new long[1];
        long[] job = new long[1];
        // KubeJS cannot take one listener away, so these stay for the rest of the run and count only this network.
        SiliconicsKubeJS.JOB_STARTED.listenJava(ScriptType.SERVER, null, e -> {
            if (((SiliconicsKubeJS.Job) e).getNetwork() == network[0]) started.add((SiliconicsKubeJS.Job) e);
            return null;
        });
        SiliconicsKubeJS.JOB_FINISHED.listenJava(ScriptType.SERVER, null, e -> {
            if (((SiliconicsKubeJS.Job) e).getNetwork() == network[0]) finished.add((SiliconicsKubeJS.Job) e);
            return null;
        });
        h.runAfterDelay(5, () -> {
            b.check(RecipeFiles.install(c.network(), h.getLevel().registryAccess(), CardsTests.stick(b, "minecraft:oak_planks", 4, true, "", List.of(), "minecraft:oak_log", 1)), "the recipe was not installed");
            NetworkAccess net = SiliconicsApi.find(h.getLevel(), c.pos(), b.player).orElseThrow();
            network[0] = net.networkId();
            b.same(net.insert(log, 1, false), 1, "logs put in");
            CraftPlan plan = net.plan(planks, 4).join().orElseThrow();
            b.check(plan.canStart(), "the plan cannot start, missing " + plan.missing());
            JobInfo info = net.start(plan).orElseThrow();
            job[0] = info.id();
            b.check(started.stream().anyMatch(e -> e.getJob().id() == info.id()), "the script saw no job start");
        });
        h.succeedWhen(() -> b.check(finished.stream().anyMatch(e -> e.getJob().id() == job[0] && !e.getJob().cancelled()), "the script saw no job finish"));
    }
}

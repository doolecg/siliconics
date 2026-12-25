package dev.siliconics.test;

import dev.siliconics.api.CraftPlan;
import dev.siliconics.api.JobInfo;
import dev.siliconics.api.NetworkAccess;
import dev.siliconics.api.Permission;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.api.SiliconicsEvents;
import dev.siliconics.api.Stored;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.security.Right;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The public API, used as another mod would use it. Rights are set up through the mod, since the API cannot grant them. */
final class ApiTests {
    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    private ApiTests() {}

    static void register() {
        SharedGameTests.add("apiMovesItems", 40, ApiTests::apiMovesItems);
        SharedGameTests.add("apiRefusesStranger", 40, ApiTests::apiRefusesStranger);
        SharedGameTests.add("apiJobFinishes", 200, ApiTests::apiJobFinishes);
    }

    private static NetworkAccess find(Bench b, Computer c, ServerPlayer player) {
        Optional<NetworkAccess> found = SiliconicsApi.find(b.h.getLevel(), c.pos(), player);
        b.check(found.isPresent(), "the owner could not find the network");
        return found.get();
    }

    private static void apiMovesItems(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.runAfterDelay(5, () -> {
            NetworkAccess net = find(b, c, b.player);
            b.check(net.online(), "the network is offline");
            Resource stone = Resource.item("minecraft:stone");
            b.check(stone.equals(Resource.of(new ItemStack(Items.STONE, 3), h.getLevel().registryAccess())), "a stack and an id give different resources");
            b.same(net.insert(stone, 10, true), 10, "stone that would go in");
            b.same(net.count(stone), 0, "stone after a simulated insert");
            b.same(net.insert(stone, 10, false), 10, "stone put in");
            b.same(net.count(stone), 10, "stone held");
            b.check(net.stored().contains(new Stored(stone, 10)), "the list lacks the stone: " + net.stored());
            b.same(net.extract(stone, 4, true), 4, "stone that would come out");
            b.same(net.count(stone), 10, "stone after a simulated extract");
            b.same(net.extract(stone, 4, false), 4, "stone taken");
            b.same(net.count(stone), 6, "stone left");
            b.same(net.extract(stone, 100, false), 6, "stone taken when asking for more than there is");
            h.succeed();
        });
    }

    private static void apiRefusesStranger(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        ServerPlayer guest = SecurityTests.join(h);
        h.runAfterDelay(5, () -> {
            Resource stone = Resource.item("minecraft:stone");
            find(b, c, b.player).insert(stone, 5, false);
            b.check(SiliconicsApi.find(h.getLevel(), c.pos(), guest).isEmpty(), "a stranger found the network");
            b.networks().setAccess(c.id(), b.networks().access(c.id()).withPlayer(guest.getUUID(), Set.of(Right.VIEW)));
            NetworkAccess net = find(b, c, guest);
            b.check(net.may(Permission.VIEW) && !net.may(Permission.INSERT) && !net.may(Permission.TAKE) && !net.may(Permission.CRAFT), "wrong rights for one who may only look");
            b.same(net.count(stone), 5, "stone a viewer sees");
            b.same(net.insert(stone, 5, false), 0, "stone put in without the right");
            b.same(net.extract(stone, 5, false), 0, "stone taken without the right");
            b.check(net.plan(stone, 1).join().isEmpty(), "a plan was made without the right to craft");
            b.same(find(b, c, b.player).count(stone), 5, "stone after the refused moves");
            h.succeed();
        });
    }

    private static void apiJobFinishes(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        b.machine("fabricator", B, Direction.NORTH);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        Resource log = Resource.item("minecraft:oak_log"), planks = Resource.item("minecraft:oak_planks");
        List<SiliconicsEvents.JobStarted> started = new CopyOnWriteArrayList<>();
        List<SiliconicsEvents.JobFinished> finished = new CopyOnWriteArrayList<>();
        long[] network = new long[1];
        long[] job = new long[1];
        // Other tests run beside this one, so only this network's events count.
        Consumer<SiliconicsEvents.JobStarted> onStart = e -> { if (e.network() == network[0]) started.add(e); };
        Consumer<SiliconicsEvents.JobFinished> onFinish = e -> { if (e.network() == network[0]) finished.add(e); };
        SiliconicsEvents.JOB_STARTED.listen(onStart);
        SiliconicsEvents.JOB_FINISHED.listen(onFinish);
        h.runAfterDelay(5, () -> {
            RecipeFiles.install(b.network(c), h.getLevel().registryAccess(), CardsTests.stick(b, "minecraft:oak_planks", 4, true, "", List.of(), "minecraft:oak_log", 1));
            NetworkAccess net = find(b, c, b.player);
            network[0] = net.networkId();
            b.check(net.craftable().contains(planks), "planks are not craftable: " + net.craftable());
            b.same(net.insert(log, 1, false), 1, "logs put in");
            CraftPlan plan = net.plan(planks, 4).join().orElseThrow();
            b.check(plan.canStart(), "the plan cannot start, missing " + plan.missing());
            b.same(plan.used().getOrDefault(log, 0L), 1, "logs the plan uses");
            JobInfo info = net.start(plan).orElseThrow();
            job[0] = info.id();
            b.check(net.job(info.id()).isPresent(), "the job is not listed");
            b.check(started.stream().anyMatch(e -> e.job().id() == info.id()), "no event when the job started");
        });
        h.succeedWhen(() -> {
            NetworkAccess net = find(b, c, b.player);
            b.check(finished.stream().anyMatch(e -> e.job().id() == job[0] && !e.job().cancelled()), "no event when the job finished");
            b.same(net.count(planks), 4, "planks made");
            b.check(net.jobs().isEmpty(), "the job is still listed");
            SiliconicsEvents.JOB_STARTED.stopListening(onStart);
            SiliconicsEvents.JOB_FINISHED.stopListening(onFinish);
        });
    }
}

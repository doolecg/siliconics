package dev.siliconics.test;

import dev.siliconics.core.Seq;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.practice.Stations;
import java.util.List;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/** Builds the street of example stations at its place in the world, far from where the tests stand, and looks whether the bays do what their labels say. */
final class StationsTests {
    private StationsTests() {}

    static void register() { SharedGameTests.alone("exampleStationsRun", 1_600, StationsTests::exampleStationsRun); }

    private static void exampleStationsRun(GameTestHelper h) {
        Bench b = new Bench(h);
        Stations street = new Stations(b.player);
        List<String> early = Stations.STAGES.subList(0, Stations.STAGES.indexOf("fill"));
        var sequence = h.startSequence();
        sequence.thenExecute(() -> {
            street.stage("ground");
            // The game would take its time to load what the first stage asked for.
            for (long chunk : h.getLevel().getForcedChunks()) h.getLevel().getChunk(net.minecraft.world.level.ChunkPos.getX(chunk), net.minecraft.world.level.ChunkPos.getZ(chunk));
        });
        for (String stage : early.subList(1, early.size())) sequence.thenExecuteAfter(2, () -> street.stage(stage));
        sequence.thenExecuteAfter(120, () -> street.stage("fill"));
        for (String stage : List.of("stock", "wall", "show")) sequence.thenExecuteAfter(40, () -> street.stage(stage));
        sequence.thenIdle(300).thenWaitUntil(() -> b.check(street.lit(), "it is dark over the field")).thenExecute(() -> street.stage("load"));
        sequence.thenExecuteAfter(400, street::askForBread);
        sequence.thenExecuteAfter(100, () -> {
            street.stage("check");
            ResKey water = Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY);
            b.check(street.chest("ore", 11).countItem(net.minecraft.world.item.Items.IRON_INGOT) > 0, "the ore line made nothing");
            b.check(street.stored("jobs", b.key("minecraft:iron_ingot")) > 0, "the furnace job made nothing");
            b.check(street.stored("farm", b.key("minecraft:sugar_cane")) >= 5, "the farm picked " + street.stored("farm", b.key("minecraft:sugar_cane")));
            b.check(street.stored("water", water) >= 10_000, "the spring gave " + street.stored("water", water));
            b.check(street.stored("matter", b.key("minecraft:cobblestone")) > 900, "no cobblestone came in");
            b.same(street.stored("repair", b.key("minecraft:iron_ingot")), 2_000, "iron on the array with a failed drive");
            b.same(street.stored("nether", b.key("minecraft:netherite_scrap")), 12, "scrap in the chest in the Nether");
            b.same(street.stored("storage", b.key("minecraft:diamond")), 640, "diamonds behind the storage wall");
            b.same(street.chest("channels", 8).countItem(net.minecraft.world.item.Items.COBBLESTONE), 14 * 64, "stone that came on blue");
            b.same(street.chest("channels", 10).countItem(net.minecraft.world.item.Items.SAND), 13 * 64, "sand that came on orange");
            for (int chest : new int[] {6, 12}) b.check(street.chest("channels", chest).isEmpty(), "something is in chest " + chest + " of the channels");
            b.check(street.chest("sorting", 8).countItem(net.minecraft.world.item.Items.IRON_INGOT) == 40, "the iron did not go into its barrel");
            for (net.minecraft.world.item.Item wood : List.of(net.minecraft.world.item.Items.OAK_LOG, net.minecraft.world.item.Items.SPRUCE_LOG, net.minecraft.world.item.Items.STICK))
                b.check(street.chest("sorting", 10).countItem(wood) > 0, wood + " did not go into the barrel for wood");
            b.same(street.stored("sorting", b.key("minecraft:string")), 17, "string that no barrel wants");
            b.same(street.chest("messages", 13).countItem(net.minecraft.world.item.Items.BREAD), 16, "bread that was asked for by message");
            b.check(Seq.last(street.letters()).equals("16 bread are in the chest"), "the mails: " + street.letters());
            b.check(street.chest("endless", 8).countItem(net.minecraft.world.item.Items.COBBLESTONE) > 1_000, "the chest does not fill with cobblestone");
            b.check(street.stored("endless", water) == dev.siliconics.core.storage.Drive.ENDLESS, "the water runs out");
            b.check(street.stored("endless", b.key("minecraft:stone")) > 0, "the furnace made no stone");
            b.check(street.powerAndTunnel().equals(List.of("RUNNING", "OPEN", "OPEN")), "the reactor and both ends of the tunnel: " + street.powerAndTunnel());
            String work = String.join(" ", street.atWork());
            b.check(work.matches("(GROWING|RIPE) READY DONE"), "the field, the jump pad and the sensor: " + work);
            street.stage("done");
            // The street makes plants grow fast, which other tests must not see.
            street.run("gamerule randomTickSpeed 3");
            h.getLevel().getEntitiesOfClass(Display.TextDisplay.class, new AABB(-110, -64, -90, 180, 0, 60)).forEach(net.minecraft.world.entity.Entity::discard);
            h.succeed();
        });
    }
}

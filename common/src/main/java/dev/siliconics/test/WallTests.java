package dev.siliconics.test;

import dev.siliconics.automation.CableCover;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.clean.BlockRole;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.platform.Platform;
import dev.siliconics.quantum.CleanRooms;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;

/** The steel frame in a wall that cables go through, and the block it is made to look like. */
final class WallTests {
    private WallTests() {}

    static void register() {
        SharedGameTests.add("wallFrameTakesTheLookOfABlock", 40, WallTests::wallFrameTakesTheLookOfABlock);
        SharedGameTests.add("wallFrameRefusesOtherBlocks", 40, WallTests::wallFrameRefusesOtherBlocks);
        SharedGameTests.add("cablesGoThroughAWallFrame", 60, WallTests::cablesGoThroughAWallFrame);
        SharedGameTests.add("wallFrameGoesRoundCables", 40, WallTests::wallFrameGoesRoundCables);
        SharedGameTests.add("wallFrameComesOffInTwoSteps", 40, WallTests::wallFrameComesOffInTwoSteps);
        SharedGameTests.add("wallFrameSurvivesARestart", 40, WallTests::wallFrameSurvivesARestart);
        SharedGameTests.add("lookOfAMissingModIsNotLost", 40, WallTests::lookOfAMissingModIsNotLost);
        SharedGameTests.add("wallFrameCountsAsCleanWall", 40, WallTests::wallFrameCountsAsCleanWall);
        SharedGameTests.add("wallFrameKeepsLightOut", 40, WallTests::wallFrameKeepsLightOut);
        if (Platform.GET.modLoaded("copycats")) SharedGameTests.add("wallKeepsCopycatMaterial", 40, WallTests::copycatCover);
        if (Platform.GET.modLoaded("framedblocks")) SharedGameTests.add("wallKeepsFramedCamo", 40, h -> dataCover(h,
                "{id:'framedblocks:framed_cube',count:1,components:{'framedblocks:camo_list':[{type:'framedblocks:block',state:{Name:'minecraft:oak_leaves'}}]}}",
                "minecraft:oak_leaves"));
        if (Platform.GET.modLoaded("enderio")) SharedGameTests.add("wallKeepsEnderIOPaint", 40, h -> dataCover(h,
                "{id:'enderio:painted_glowstone',count:1,components:{'enderio:block_paint':{paint:'minecraft:bricks'}}}",
                "minecraft:bricks"));
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), WALL = new BlockPos(5, 1, 13);

    private static BlockHitResult hit(Bench b, BlockPos at, Direction face) { return new BlockHitResult(Vec3.atCenterOf(b.h.absolutePos(at)), face, b.h.absolutePos(at), false); }

    /** Uses what is in the hand on a block in the order of the game: the item first, then the block, then the item again. */
    private static void use(Bench b, BlockPos at, Direction face) {
        ItemStack held = b.player.getMainHandItem();
        UseOnContext context = new UseOnContext(b.player, InteractionHand.MAIN_HAND, hit(b, at, face));
        if (held.getItem() instanceof CableCover cover && cover.onItemUseFirst(held, context) != InteractionResult.PASS) return;
        b.player.gameMode.useItemOn(b.player, b.h.getLevel(), held, InteractionHand.MAIN_HAND, hit(b, at, face));
    }
    private static void hold(Bench b, ItemStack stack) { b.player.setItemInHand(InteractionHand.MAIN_HAND, stack); }

    /** A player in survival with frames in the hand, who places one on the floor. */
    private static CableEntity frame(Bench b, BlockPos at) {
        b.h.setBlock(at.below(), Blocks.STONE);
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.setPos(Vec3.atCenterOf(b.h.absolutePos(at.offset(2, 1, 0))));
        hold(b, Bench.stack("cable_cover", 2));
        use(b, at.below(), Direction.UP);
        CableEntity c = b.bundle(at);
        b.check(c != null && c.framed() && c.cover() == null, "no bare frame was placed");
        b.same(b.player.getMainHandItem().getCount(), 1, "frames left");
        return c;
    }
    private static int dropped(Bench b, BlockPos at, Predicate<ItemStack> what) {
        return b.h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(b.h.absolutePos(at)).inflate(2)).stream().map(ItemEntity::getItem).filter(what).mapToInt(ItemStack::getCount).sum();
    }
    private static boolean isFrame(ItemStack s) { return s.is(CableEntity.coverItem.get().getItem()); }

    private static void wallFrameTakesTheLookOfABlock(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        b.check(c.shape().equals(Shapes.block()), "a frame is no full block");
        hold(b, new ItemStack(Items.STONE, 3));
        use(b, WALL, Direction.EAST);
        b.check(c.cover() != null && c.cover().is(Blocks.STONE), "it does not look like stone");
        b.same(b.player.getMainHandItem().getCount(), 2, "stone left");
        // Another block replaces the first one, which comes back.
        hold(b, new ItemStack(Items.OAK_PLANKS, 1));
        use(b, WALL, Direction.EAST);
        b.check(c.cover() != null && c.cover().is(Blocks.OAK_PLANKS), "the look did not change");
        b.check(b.player.getInventory().countItem(Items.STONE) == 1 && b.player.getInventory().countItem(Items.OAK_PLANKS) == 0, "the stone did not come back");
        // The block it already looks like is placed beside it, as at any wall.
        hold(b, new ItemStack(Items.OAK_PLANKS, 1));
        use(b, WALL, Direction.EAST);
        b.check(h.getBlockState(WALL.east()).is(Blocks.OAK_PLANKS), "no block can be built onto the wall");
        h.succeed();
    }

    private static void wallFrameRefusesOtherBlocks(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        for (ItemStack s : new ItemStack[] {new ItemStack(Items.OAK_SLAB), new ItemStack(Items.TORCH), new ItemStack(Items.CHEST), new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.STICK), Bench.stack("cable_cover", 1), Bench.stack("nas_4", 1)}) {
            hold(b, s);
            use(b, WALL, Direction.EAST);
            b.check(c.framed() && c.cover() == null, "a frame took " + s);
            h.setBlock(WALL.east(), Blocks.AIR);
        }
        h.succeed();
    }

    private static void cablesGoThroughAWallFrame(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        for (Direction d : new Direction[] {Direction.EAST, Direction.WEST, Direction.UP}) h.setBlock(WALL.relative(d), Blocks.STONE);
        c.cover(Blocks.STONE.defaultBlockState());
        b.player.setGameMode(GameType.CREATIVE);
        Computer one = b.computer(A), two = b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.same(c.strands().size(), 1, "cables in the frame");
        b.check(b.networks().graph().run(c.strands().getFirst().run()) != null, "the cable is not in the network");
        // Four pieces of rim and a dark inside for each of the two sides it comes out of. The stone hides the rest.
        b.same(c.boxes().size(), 10, "boxes of the two rims");
        h.runAfterDelay(5, () -> {
            b.check(b.network(one) == b.network(two), "the two computers are not in one network");
            h.setBlock(A, Blocks.AIR);
            h.runAfterDelay(5, () -> {
                CableEntity left = b.bundle(WALL);
                b.check(left != null && left.framed() && left.cover() != null, "the frame went with its last cable");
                b.check(left.strands().isEmpty() && left.boxes().isEmpty(), "there is still a cable or a rim in the wall");
                h.succeed();
            });
        });
    }

    /** Puts the player just above a block of the cable, looking down at its middle. */
    private static void lookDown(Bench b, BlockPos relative) {
        Vec3 at = Vec3.atCenterOf(b.h.absolutePos(relative));
        b.player.setPos(at.x, at.y + 1, at.z);
        b.player.setXRot(90);
        b.player.setYHeadRot(0);
        b.player.setYRot(0);
    }
    private static CableEntity laid(Bench b) {
        b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        return b.bundle(WALL);
    }

    private static void wallFrameGoesRoundCables(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = laid(b);
        b.check(!c.boxes().isEmpty() && !c.shape().equals(Shapes.block()), "no bundle to hide");
        b.player.setGameMode(GameType.SURVIVAL);
        lookDown(b, WALL);
        hold(b, Bench.stack("cable_cover", 2));
        b.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE, 2));
        use(b, WALL, Direction.UP);
        b.check(c.cover() != null && c.cover().is(Blocks.STONE), "the block in the other hand is not its look");
        b.check(c.shape().equals(Shapes.block()), "the outline is not a full block");
        b.check(c.target(b.player) != null && c.target(b.player).strand() == null, "a cable can be pointed at through the wall");
        b.same(b.player.getOffhandItem().getCount(), 1, "stone left");
        b.same(b.player.getMainHandItem().getCount(), 1, "frames left");
        // A conduit and a frame do not go together.
        BlockPos next = WALL.north();
        b.bundle(next).conduit(true);
        use(b, next, Direction.UP);
        b.check(!b.bundle(next).framed(), "a frame went round a conduit");
        b.told("cover.taken");
        hold(b, new ItemStack(Cables.CONDUIT.get(), 1));
        use(b, WALL, Direction.UP);
        b.check(!c.conduit(), "a conduit went into a frame");
        h.succeed();
    }

    private static void wallFrameComesOffInTwoSteps(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = laid(b);
        c.cover(Blocks.STONE.defaultBlockState());
        b.player.setGameMode(GameType.SURVIVAL);
        lookDown(b, WALL);
        CableBlock.breakPiece(h.getLevel(), c, c.target(b.player), b.player, true);
        b.check(c.framed() && c.cover() == null, "the crimper did not take the look off first");
        b.same(dropped(b, WALL, s -> s.is(Items.STONE)), 1, "stone back");
        b.same(dropped(b, WALL, WallTests::isFrame), 0, "frames back after the first step");
        CableBlock.breakPiece(h.getLevel(), c, c.target(b.player), b.player, true);
        b.check(!c.framed() && c.strands().size() == 1, "the crimper did not take the frame off");
        b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames back");
        // A pickaxe takes both at once and leaves the cable.
        c.cover(Blocks.STONE.defaultBlockState());
        CableBlock.breakPiece(h.getLevel(), c, c.target(b.player), b.player, false);
        b.check(!c.framed() && c.strands().size() == 1, "breaking the wall cut the cable");
        b.same(dropped(b, WALL, s -> s.is(Items.STONE)), 2, "stone back after breaking");
        b.same(dropped(b, WALL, WallTests::isFrame), 2, "frames back after breaking");
        // One without a cable leaves nothing behind.
        BlockPos alone = new BlockPos(20, 1, 13);
        CableEntity empty = frame(b, alone);
        CableBlock.breakPiece(h.getLevel(), empty, empty.target(b.player.getEyePosition(), Vec3.atCenterOf(empty.getBlockPos())), b.player, false);
        b.check(h.getBlockState(alone).isAir(), "an empty frame left its block behind");
        b.same(dropped(b, alone, WallTests::isFrame), 1, "frames back from the empty one");
        h.succeed();
    }

    private static void wallFrameSurvivesARestart(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        var registries = h.getLevel().registryAccess();
        for (boolean covered : new boolean[] {false, true}) {
            if (covered) c.cover(Blocks.OAK_LOG.defaultBlockState());
            var saved = c.saveWithFullMetadata(registries);
            c.loadWithComponents(saved, registries);
            b.check(c.framed() && (c.cover() != null) == covered, "after loading it is " + c.framed() + " " + c.cover());
        }
        h.succeed();
    }

    private static void copycatCover(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        var registries = h.getLevel().registryAccess();
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("copycats:copycat_block"));
        hold(b, new ItemStack(item));
        use(b, WALL, Direction.SOUTH);
        b.check(b.player.getMainHandItem().isEmpty() && c.coverStack().is(item), "the wall did not take the empty copycat");
        hold(b, new ItemStack(Items.GOLD_BLOCK, 2));
        use(b, WALL, Direction.SOUTH);
        b.same(b.player.getMainHandItem().getCount(), 1, "blocks used for the material");
        b.check(c.coverStack().is(item), "the material replaced the copycat");
        var saved = c.saveWithFullMetadata(registries);
        var data = saved.getCompound("cover_data");
        b.check(data.getCompound("entity").getCompound("Material").getString("Name").equals("minecraft:gold_block"), "the copycat lost its material");
        var packet = (net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket) c.getUpdatePacket();
        b.check(packet.getTag().getCompound("cover_data").equals(data), "the update lost the copycat data");
        c.loadWithComponents(saved, registries);
        c.uncover(true, true);
        b.same(dropped(b, WALL, s -> s.is(item)), 1, "empty copycats dropped");
        b.same(dropped(b, WALL, s -> s.is(Items.GOLD_BLOCK)), 1, "material blocks dropped");
        b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames dropped");
        h.succeed();
    }

    private static void dataCover(GameTestHelper h, String item, String material) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        var registries = h.getLevel().registryAccess();
        try {
            var input = TagValueInput.create(ProblemReporter.DISCARDING, registries, net.minecraft.nbt.TagParser.parseTag("{item:" + item + "}"));
            ItemStack expected = input.read("item", ItemStack.CODEC).orElseThrow();
            hold(b, expected.copy());
            use(b, WALL, Direction.SOUTH);
            b.check(b.player.getMainHandItem().isEmpty(), "the cover item was not used");
            b.check(ItemStack.isSameItemSameComponents(expected, c.coverStack()), "the cover lost its item components");
            var saved = c.saveWithFullMetadata(registries);
            var data = saved.getCompound("cover_data");
            b.check(data.getCompound("entity").toString().contains(material), "the block entity lost its look");
            var packet = (net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket) c.getUpdatePacket();
            b.check(packet.getTag().getCompound("cover_data").equals(data), "the update lost the cover data");
            c.loadWithComponents(saved, registries);
            b.check(ItemStack.isSameItemSameComponents(expected, c.coverStack()), "loading lost the look");
            var missing = saved.copy();
            missing.getCompound("cover").putString("Name", "removedmod:block");
            c.loadWithComponents(missing, registries);
            b.check(c.cover() == null && c.framed(), "a missing cover left no frame");
            var again = c.saveWithFullMetadata(registries);
            b.check(again.getCompound("cover_data").equals(data), "saving without the mod lost the cover data");
            again.put("cover", saved.getCompound("cover"));
            c.loadWithComponents(again, registries);
            hold(b, new ItemStack(Items.STONE));
            use(b, WALL, Direction.SOUTH);
            b.check(b.player.getInventory().contains(expected), "changing the cover did not return its look");
            hold(b, expected.copy());
            use(b, WALL, Direction.SOUTH);
            c.uncover(true, true);
            b.same(dropped(b, WALL, s -> ItemStack.isSameItemSameComponents(expected, s)), 1, "covers dropped with their look");
            b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames dropped");
            h.succeed();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) { throw new IllegalStateException(e); }
    }

    private static void lookOfAMissingModIsNotLost(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = laid(b);
        var registries = h.getLevel().registryAccess();
        c.cover(Blocks.STONE.defaultBlockState());
        net.minecraft.nbt.CompoundTag lost;
        try {
            lost = net.minecraft.nbt.TagParser.parseTag(c.saveWithFullMetadata(registries).toString().replace("minecraft:stone", "removedmod:stone"));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) { throw new IllegalStateException(e); }
        Runnable load = () -> c.loadWithComponents(lost, registries);
        load.run();
        b.check(c.cover() == null && c.framed(), "a look that does not exist, or no frame");
        b.check(c.saveWithFullMetadata(registries).toString().contains("removedmod:stone"), "saving forgot the look");
        b.check(!c.getUpdateTag(registries).toString().contains("removedmod:stone"), "players are sent a block they cannot read");
        c.cover(Blocks.DIRT.defaultBlockState());
        b.check(!c.saveWithFullMetadata(registries).toString().contains("removedmod:stone"), "the old look is still saved");
        load.run();
        h.getLevel().removeBlock(c.getBlockPos(), false);
        b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames back after breaking the cable");
        h.succeed();
    }

    private static void wallFrameCountsAsCleanWall(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        BlockPos at = h.absolutePos(WALL);
        b.check(CleanRooms.role(h.getLevel(), at) != BlockRole.WALL, "a bare frame keeps dust out");
        hold(b, Bench.stack("clean_wall", 1));
        use(b, WALL, Direction.EAST);
        b.check(c.cover() != null && CleanRooms.role(h.getLevel(), at) == BlockRole.WALL, "a frame that looks like a clean wall is " + CleanRooms.role(h.getLevel(), at));
        h.succeed();
    }

    private static void wallFrameKeepsLightOut(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        b.check(h.getBlockState(WALL).getValue(CableBlock.SOLID), "a bare frame lets light through");
        c.cover(Blocks.GLASS.defaultBlockState());
        b.check(!h.getBlockState(WALL).getValue(CableBlock.SOLID), "glass keeps light out");
        c.cover(Blocks.STONE.defaultBlockState());
        b.check(h.getBlockState(WALL).getValue(CableBlock.SOLID), "stone lets light through");
        b.same(h.getBlockState(WALL).getLightBlock(h.getLevel(), h.absolutePos(WALL)), 15, "how much light it takes");
        h.succeed();
    }
}

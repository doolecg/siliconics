package dev.siliconics.test;

import dev.siliconics.automation.CableCover;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.clean.BlockRole;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BuiltInRegistries;
import net.minecraft.nbt.NBTException;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.mc.Tiles;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.platform.Platform;
import dev.siliconics.quantum.CleanRooms;
import java.util.function.Predicate;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;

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
        SharedGameTests.add("outlineFollowsTheShape", 40, WallTests::outlineFollowsTheShape);
        if (Platform.GET.modLoaded("copycats")) SharedGameTests.add("wallKeepsCopycatMaterial", 40, WallTests::copycatCover);
        if (Platform.GET.modLoaded("framedblocks")) SharedGameTests.add("wallKeepsFramedCamo", 40, h -> dataCover(h,
                "{id:'framedblocks:framed_cube',count:1,components:{'framedblocks:camo_list':[{type:'framedblocks:block',state:{Name:'minecraft:oak_leaves'}}]}}",
                "minecraft:oak_leaves"));
        if (Platform.GET.modLoaded("enderio")) SharedGameTests.add("wallKeepsEnderIOPaint", 40, h -> dataCover(h,
                "{id:'enderio:painted_glowstone',count:1,components:{'enderio:block_paint':{paint:'minecraft:bricks'}}}",
                "minecraft:bricks"));
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), WALL = new BlockPos(5, 1, 13);

    private static BlockHitResult hit(Bench b, BlockPos at, EnumFacing face) { return new BlockHitResult(Positions.atCenterOf(b.h.absolutePos(at)), face, b.h.absolutePos(at), false); }

    /** Uses what is in the hand on a block in the order of the game: the item first, then the block, then the item again. */
    private static void use(Bench b, BlockPos at, EnumFacing face) {
        ItemStack held = b.player.getHeldItemMainhand();
        UseOnContext context = new UseOnContext(b.player.world, b.player, EnumHand.MAIN_HAND, b.player.getHeldItemMainhand(), hit(b, at, face));
        if (held.getItem() instanceof CableCover cover && cover.onItemUseFirst(held, context) != EnumActionResult.PASS) return;
        Players.useItemOn(b.player.interactionManager, b.player, b.h.getLevel(), held, EnumHand.MAIN_HAND, hit(b, at, face));
    }
    private static void hold(Bench b, ItemStack stack) { b.player.setHeldItem(EnumHand.MAIN_HAND, stack); }

    /** A player in survival with frames in the hand, who places one on the floor. */
    private static CableEntity frame(Bench b, BlockPos at) {
        b.h.setBlock(at.down(), Blocks.STONE);
        b.player.setGameType(GameType.SURVIVAL);
        Acts.move(b.player, Positions.atCenterOf(b.h.absolutePos(at.add(2, 1, 0))));
        hold(b, Bench.stack("cable_cover", 2));
        use(b, at.down(), EnumFacing.UP);
        CableEntity c = b.bundle(at);
        b.check(c != null && c.framed() && c.cover() == null, "no bare frame was placed");
        b.same(b.player.getHeldItemMainhand().getCount(), 1, "frames left");
        return c;
    }
    private static int dropped(Bench b, BlockPos at, Predicate<ItemStack> what) {
        return Levels.getEntitiesOfClass(b.h.getLevel(), EntityItem.class, new AxisAlignedBB(b.h.absolutePos(at)).grow(2)).stream().map(EntityItem::getItem).filter(what).mapToInt(ItemStack::getCount).sum();
    }
    private static boolean isFrame(ItemStack s) { return Stacks.is(s, CableEntity.coverItem.get().getItem()); }

    /** The lines round a shape: none inside it, and none on a frame but those of the block. */
    private static void outlineFollowsTheShape(GameTestHelper h) {
        Bench b = new Bench(h);
        b.same(Shapes.block().edges().size(), 12, "lines of a block");
        b.same(Shapes.or(Shapes.create(0, 0, 0, 1, 0.5, 1), Shapes.create(0, 0.5, 0, 1, 1, 1)).edges().size(), 12, "lines of a block in two halves");
        b.same(Shapes.or(Shapes.create(0, 0, 0, 1, 0.5, 1), Shapes.create(0, 0.5, 0, 0.5, 1, 1)).edges().size(), 18, "lines of a stair");
        b.same(Shapes.empty().edges().size(), 0, "lines of nothing");
        CableEntity c = frame(b, WALL);
        b.same(((dev.siliconics.mc.BaseBlock) c.getBlockType()).outlineFor(h.getLevel().getBlockState(c.getPos()), h.getLevel(), c.getPos(), b.player).edges().size(), 12, "lines of a frame");
        h.succeed();
    }

    private static void wallFrameTakesTheLookOfABlock(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        b.check(c.shape().equals(Shapes.block()), "a frame is no full block");
        hold(b, Stacks.of(Items.STONE, 3));
        use(b, WALL, EnumFacing.EAST);
        b.check(c.cover() != null && States.is(c.cover(), Blocks.STONE), "it does not look like stone");
        b.same(b.player.getHeldItemMainhand().getCount(), 2, "stone left");
        // Another block replaces the first one, which comes back.
        hold(b, Stacks.of(Items.OAK_PLANKS, 1));
        use(b, WALL, EnumFacing.EAST);
        b.check(c.cover() != null && States.is(c.cover(), Blocks.OAK_PLANKS), "the look did not change");
        b.check(Containers.countItem(b.player.inventory, Items.STONE) == 1 && Containers.countItem(b.player.inventory, Items.OAK_PLANKS) == 0, "the stone did not come back");
        // The block it already looks like is placed beside it, as at any wall.
        hold(b, Stacks.of(Items.OAK_PLANKS, 1));
        use(b, WALL, EnumFacing.EAST);
        b.check(States.is(h.getBlockState(WALL.east()), Blocks.OAK_PLANKS), "no block can be built onto the wall");
        h.succeed();
    }

    private static void wallFrameRefusesOtherBlocks(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        for (ItemStack s : new ItemStack[] {Stacks.of(Items.OAK_SLAB), Stacks.of(Items.TORCH), Stacks.of(Items.CHEST), Stacks.of(Items.WATER_BUCKET), Stacks.of(Items.STICK), Bench.stack("cable_cover", 1), Bench.stack("nas_4", 1)}) {
            hold(b, s);
            use(b, WALL, EnumFacing.EAST);
            b.check(c.framed() && c.cover() == null, "a frame took " + s);
            h.setBlock(WALL.east(), Blocks.AIR);
        }
        h.succeed();
    }

    private static void cablesGoThroughAWallFrame(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        for (EnumFacing d : new EnumFacing[] {EnumFacing.EAST, EnumFacing.WEST, EnumFacing.UP}) h.setBlock(WALL.offset(d), Blocks.STONE);
        c.cover(Blocks.STONE.getDefaultState());
        b.player.setGameType(GameType.CREATIVE);
        Computer one = b.computer(A), two = b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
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
        Vec3d at = Positions.atCenterOf(b.h.absolutePos(relative));
        Acts.move(b.player, at.x, at.y + 1, at.z);
        b.player.rotationPitch = (90);
        b.player.rotationYawHead = (0);
        Entities.setYRot(b.player, 0);
    }
    private static CableEntity laid(Bench b) {
        b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        return b.bundle(WALL);
    }

    private static void wallFrameGoesRoundCables(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = laid(b);
        b.check(!c.boxes().isEmpty() && !c.shape().equals(Shapes.block()), "no bundle to hide");
        b.player.setGameType(GameType.SURVIVAL);
        lookDown(b, WALL);
        hold(b, Bench.stack("cable_cover", 2));
        b.player.setHeldItem(EnumHand.OFF_HAND, Stacks.of(Items.STONE, 2));
        use(b, WALL, EnumFacing.UP);
        b.check(c.cover() != null && States.is(c.cover(), Blocks.STONE), "the block in the other hand is not its look");
        b.check(c.shape().equals(Shapes.block()), "the outline is not a full block");
        b.check(c.target(b.player) != null && c.target(b.player).strand() == null, "a cable can be pointed at through the wall");
        b.same(b.player.getHeldItemOffhand().getCount(), 1, "stone left");
        b.same(b.player.getHeldItemMainhand().getCount(), 1, "frames left");
        // A conduit and a frame do not go together.
        BlockPos next = WALL.north();
        b.bundle(next).conduit(true);
        use(b, next, EnumFacing.UP);
        b.check(!b.bundle(next).framed(), "a frame went round a conduit");
        b.told("cover.taken");
        hold(b, Stacks.of(Cables.CONDUIT.get(), 1));
        use(b, WALL, EnumFacing.UP);
        b.check(!c.conduit(), "a conduit went into a frame");
        h.succeed();
    }

    private static void wallFrameComesOffInTwoSteps(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = laid(b);
        c.cover(Blocks.STONE.getDefaultState());
        b.player.setGameType(GameType.SURVIVAL);
        lookDown(b, WALL);
        CableBlock.breakPiece(h.getLevel(), c, c.target(b.player), b.player, true);
        b.check(c.framed() && c.cover() == null, "the crimper did not take the look off first");
        b.same(dropped(b, WALL, s -> Stacks.is(s, Items.STONE)), 1, "stone back");
        b.same(dropped(b, WALL, WallTests::isFrame), 0, "frames back after the first step");
        CableBlock.breakPiece(h.getLevel(), c, c.target(b.player), b.player, true);
        b.check(!c.framed() && c.strands().size() == 1, "the crimper did not take the frame off");
        b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames back");
        // A pickaxe takes both at once and leaves the cable.
        c.cover(Blocks.STONE.getDefaultState());
        CableBlock.breakPiece(h.getLevel(), c, c.target(b.player), b.player, false);
        b.check(!c.framed() && c.strands().size() == 1, "breaking the wall cut the cable");
        b.same(dropped(b, WALL, s -> Stacks.is(s, Items.STONE)), 2, "stone back after breaking");
        b.same(dropped(b, WALL, WallTests::isFrame), 2, "frames back after breaking");
        // One without a cable leaves nothing behind.
        BlockPos alone = new BlockPos(20, 1, 13);
        CableEntity empty = frame(b, alone);
        CableBlock.breakPiece(h.getLevel(), empty, empty.target(Entities.getEyePosition(b.player), Positions.atCenterOf(empty.getPos())), b.player, false);
        b.check(States.isAir(h.getBlockState(alone)), "an empty frame left its block behind");
        b.same(dropped(b, alone, WallTests::isFrame), 1, "frames back from the empty one");
        h.succeed();
    }

    private static void wallFrameSurvivesARestart(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        var registries = Levels.registryAccess(h.getLevel());
        for (boolean covered : new boolean[] {false, true}) {
            if (covered) c.cover(Blocks.OAK_LOG.getDefaultState());
            var saved = Tiles.saveWithFullMetadata(c, registries);
            Tiles.loadWithComponents(c, saved, registries);
            b.check(c.framed() && (c.cover() != null) == covered, "after loading it is " + c.framed() + " " + c.cover());
        }
        h.succeed();
    }

    private static void copycatCover(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        var registries = Levels.registryAccess(h.getLevel());
        var item = BuiltInRegistries.ITEM.get(Ids.parse("copycats:copycat_block"));
        hold(b, Stacks.of(item));
        use(b, WALL, EnumFacing.SOUTH);
        b.check(b.player.getHeldItemMainhand().isEmpty() && Stacks.is(c.coverStack(), item), "the wall did not take the empty copycat");
        hold(b, Stacks.of(Items.GOLD_BLOCK, 2));
        use(b, WALL, EnumFacing.SOUTH);
        b.same(b.player.getHeldItemMainhand().getCount(), 1, "blocks used for the material");
        b.check(Stacks.is(c.coverStack(), item), "the material replaced the copycat");
        var saved = Tiles.saveWithFullMetadata(c, registries);
        var data = saved.getCompoundTag("cover_data");
        b.check(data.getCompoundTag("entity").getCompoundTag("Material").getString("Name").equals("minecraft:gold_block"), "the copycat lost its material");
        var packet = (SPacketUpdateTileEntity) c.getUpdatePacket();
        b.check(packet.getNbtCompound().getCompoundTag("cover_data").equals(data), "the update lost the copycat data");
        Tiles.loadWithComponents(c, saved, registries);
        c.uncover(true, true);
        b.same(dropped(b, WALL, s -> Stacks.is(s, item)), 1, "empty copycats dropped");
        b.same(dropped(b, WALL, s -> Stacks.is(s, Items.GOLD_BLOCK)), 1, "material blocks dropped");
        b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames dropped");
        h.succeed();
    }

    private static void dataCover(GameTestHelper h, String item, String material) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        var registries = Levels.registryAccess(h.getLevel());
        try {
            var input = TagValueInput.create(ProblemReporter.DISCARDING, registries, Stacks.parseTag("{item:" + item + "}"));
            ItemStack expected = input.read("item", GameCodecs.STACK).orElseThrow();
            hold(b, expected.copy());
            use(b, WALL, EnumFacing.SOUTH);
            b.check(b.player.getHeldItemMainhand().isEmpty(), "the cover item was not used");
            b.check(Stacks.isSameItemSameComponents(expected, c.coverStack()), "the cover lost its item components");
            var saved = Tiles.saveWithFullMetadata(c, registries);
            var data = saved.getCompoundTag("cover_data");
            b.check(data.getCompoundTag("entity").toString().contains(material), "the block entity lost its look");
            var packet = (SPacketUpdateTileEntity) c.getUpdatePacket();
            b.check(packet.getNbtCompound().getCompoundTag("cover_data").equals(data), "the update lost the cover data");
            Tiles.loadWithComponents(c, saved, registries);
            b.check(Stacks.isSameItemSameComponents(expected, c.coverStack()), "loading lost the look");
            var missing = saved.copy();
            missing.getCompoundTag("cover").setString("Name", "removedmod:block");
            Tiles.loadWithComponents(c, missing, registries);
            b.check(c.cover() == null && c.framed(), "a missing cover left no frame");
            var again = Tiles.saveWithFullMetadata(c, registries);
            b.check(again.getCompoundTag("cover_data").equals(data), "saving without the mod lost the cover data");
            again.setTag("cover", saved.getCompoundTag("cover"));
            Tiles.loadWithComponents(c, again, registries);
            hold(b, Stacks.of(Items.STONE));
            use(b, WALL, EnumFacing.SOUTH);
            b.check(Players.contains(b.player.inventory, s -> ItemStack.areItemStacksEqual(s, expected)), "changing the cover did not return its look");
            hold(b, expected.copy());
            use(b, WALL, EnumFacing.SOUTH);
            c.uncover(true, true);
            b.same(dropped(b, WALL, s -> Stacks.isSameItemSameComponents(expected, s)), 1, "covers dropped with their look");
            b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames dropped");
            h.succeed();
        } catch (NBTException e) { throw new IllegalStateException(e); }
    }

    private static void lookOfAMissingModIsNotLost(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = laid(b);
        var registries = Levels.registryAccess(h.getLevel());
        c.cover(Blocks.STONE.getDefaultState());
        NBTTagCompound lost;
        try {
            lost = Stacks.parseTag(Tiles.saveWithFullMetadata(c, registries).toString().replace("minecraft:stone", "removedmod:stone"));
        } catch (NBTException e) { throw new IllegalStateException(e); }
        Runnable load = () -> Tiles.loadWithComponents(c, lost, registries);
        load.run();
        b.check(c.cover() == null && c.framed(), "a look that does not exist, or no frame");
        b.check(Tiles.saveWithFullMetadata(c, registries).toString().contains("removedmod:stone"), "saving forgot the look");
        b.check(!c.getUpdateTag(registries).toString().contains("removedmod:stone"), "players are sent a block they cannot read");
        c.cover(Blocks.DIRT.getDefaultState());
        b.check(!Tiles.saveWithFullMetadata(c, registries).toString().contains("removedmod:stone"), "the old look is still saved");
        load.run();
        Levels.removeBlock(h.getLevel(), c.getPos(), false);
        b.same(dropped(b, WALL, WallTests::isFrame), 1, "frames back after breaking the cable");
        h.succeed();
    }

    private static void wallFrameCountsAsCleanWall(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        BlockPos at = h.absolutePos(WALL);
        b.check(CleanRooms.role(h.getLevel(), at) != BlockRole.WALL, "a bare frame keeps dust out");
        hold(b, Bench.stack("clean_wall", 1));
        use(b, WALL, EnumFacing.EAST);
        b.check(c.cover() != null && CleanRooms.role(h.getLevel(), at) == BlockRole.WALL, "a frame that looks like a clean wall is " + CleanRooms.role(h.getLevel(), at));
        h.succeed();
    }

    private static void wallFrameKeepsLightOut(GameTestHelper h) {
        Bench b = new Bench(h);
        CableEntity c = frame(b, WALL);
        b.check(h.getBlockState(WALL).getValue(CableBlock.SOLID), "a bare frame lets light through");
        c.cover(Blocks.GLASS.getDefaultState());
        b.check(!h.getBlockState(WALL).getValue(CableBlock.SOLID), "glass keeps light out");
        c.cover(Blocks.STONE.getDefaultState());
        b.check(h.getBlockState(WALL).getValue(CableBlock.SOLID), "stone lets light through");
        b.same(h.getBlockState(WALL).getLightOpacity(h.getLevel(), h.absolutePos(WALL)), 255, "how much light it takes");
        h.succeed();
    }
}

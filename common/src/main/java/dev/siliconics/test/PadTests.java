package dev.siliconics.test;

import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.pocket.PadGrowth;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldLoader.Status;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.quantum.Cryostat;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Pads that grow plants, send players elsewhere and make mobs. */
final class PadTests {
    private PadTests() {}

    static void register() {
        SharedGameTests.add("growthFollowsTheRule", 20, PadTests::growthFollowsTheRule);
        SharedGameTests.add("growPadGrowsWheat", 1_400, PadTests::growPadGrowsWheat);
        SharedGameTests.add("growPadGivesQubitsBack", 300, PadTests::growPadGivesQubitsBack);
        SharedGameTests.add("growPadLeavesTheRest", 400, PadTests::growPadLeavesTheRest);
        SharedGameTests.add("growPadGrowsATree", 1_400, PadTests::growPadGrowsATree);
        SharedGameTests.add("growPadWaitsForEnergy", 300, PadTests::growPadWaitsForEnergy);
        SharedGameTests.add("jumpMovesAPlayer", 300, PadTests::jumpMovesAPlayer);
        SharedGameTests.add("jumpNeedsGlass", 400, PadTests::jumpNeedsGlass);
        SharedGameTests.add("jumpDoesNotBounce", 600, PadTests::jumpDoesNotBounce);
        SharedGameTests.add("jumpIsCancelledByLeaving", 300, PadTests::jumpIsCancelledByLeaving);
        SharedGameTests.add("jumpFindsAFreePlace", 400, PadTests::jumpFindsAFreePlace);
        SharedGameTests.add("jumpBringsTheMount", 300, PadTests::jumpBringsTheMount);
        SharedGameTests.add("jumpNeedsTheRight", 500, PadTests::jumpNeedsTheRight);
        SharedGameTests.add("jumpAvoidsWorkingPads", 400, PadTests::jumpAvoidsWorkingPads);
        SharedGameTests.add("jumpStaysOutOfWorlds", 300, PadTests::jumpStaysOutOfWorlds);
        SharedGameTests.add("jumpWaitsForTheFarChunk", 600, PadTests::jumpWaitsForTheFarChunk);
        SharedGameTests.add("jumpReachesTheNether", 400, PadTests::jumpReachesTheNether);
        SharedGameTests.add("mobDiskIsSetOnAMob", 40, PadTests::mobDiskIsSetOnAMob);
        SharedGameTests.add("mobPadMakesMobs", 300, PadTests::mobPadMakesMobs);
        SharedGameTests.add("mobPadStopsAtItsLimit", 600, PadTests::mobPadStopsAtItsLimit);
        SharedGameTests.add("mobLimitSurvivesASave", 700, PadTests::mobLimitSurvivesASave);
        SharedGameTests.add("mobPadRespectsPeaceful", 300, PadTests::mobPadRespectsPeaceful);
        SharedGameTests.add("mobPadNeedsRoom", 300, PadTests::mobPadNeedsRoom);
        SharedGameTests.add("modulesHelpPads", 300, PadTests::modulesHelpPads);
    }

    private static final BlockPos PAD = PocketTests.PAD;
    /** By now the computer runs and the loader has looked at its pad. */
    private static final int READY = PocketTests.START + 25;

    private static ItemStack disk(String name, int qubits) {
        ItemStack disk = Bench.stack(name, 1);
        if (qubits > 0) disk.set(Pockets.PAD_QUBITS.get(), qubits);
        return disk;
    }
    private static WorldLoader loader(Bench b, ItemStack disk) {
        WorldLoader l = PocketTests.loader(b, "world_disk");
        if (disk.is(Pockets.JUMP_DISK.get())) glaze(b, PAD, PocketTests.WIDE, PocketTests.DEEP);
        l.setItem(0, disk);
        return l;
    }
    private static void modules(WorldLoader l, String module) { for (int i = 0; i < 4; i++) l.upgrades().setItem(i, Bench.stack(module, 1)); }
    private static void status(Bench b, WorldLoader l, Status wanted) { b.check(l.status() == wanted, "the loader says " + l.status() + " " + l.said() + " and not " + wanted); }

    // ------------------------------------------------------------------ plants
    private static void growthFollowsTheRule(GameTestHelper h) {
        h.assertTrue(Math.abs(PadGrowth.turns(128, 3) - .234) < .0005, "128 qubits give " + PadGrowth.turns(128, 3) + " turns");
        h.assertTrue(PadGrowth.turns(128, 0) == 0, "plants grow although the game rule stops them");
        h.succeed();
    }

    /** Wet farmland on the whole pad, with wheat of this age in two places that are not beside each other. */
    private static List<BlockPos> field(Bench b, int age) {
        for (int x = 0; x < PocketTests.WIDE; x++) for (int z = 0; z < PocketTests.DEEP; z++) b.h.setBlock(PAD.offset(x, 0, z), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        b.h.setBlock(PAD.offset(2, 0, 1), Blocks.WATER);
        List<BlockPos> plants = List.of(PAD.offset(1, 1, 1), PAD.offset(3, 1, 1));
        for (BlockPos at : plants) b.h.setBlock(at, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, age));
        b.h.setBlock(PAD.offset(2, 1, 1), Blocks.GLOWSTONE);
        return plants;
    }

    private static void growPadGrowsWheat(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.served(b);
        List<BlockPos> plants = field(b, 0);
        modules(loader(b, disk("growth_disk", 128)), "speed_module");
        boolean[] held = {false};
        h.onEachTick(() -> held[0] |= c.qubits() == 128);
        h.succeedWhen(() -> {
            for (BlockPos at : plants) {
                h.assertBlockPresent(Blocks.WHEAT, at);
                b.same(h.getBlockState(at).getValue(CropBlock.AGE), CropBlock.MAX_AGE, "age of the wheat");
            }
            b.check(held[0], "it grew without qubits");
        });
    }

    private static void growPadGivesQubitsBack(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.served(b);
        List<BlockPos> plants = field(b, 0);
        WorldLoader l = loader(b, disk("growth_disk", 0));
        h.runAfterDelay(READY, () -> {
            status(b, l, Status.GROWING);
            b.same(c.qubits(), 240, "free qubits while it grows");
            for (BlockPos at : plants) h.setBlock(at, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE));
            h.runAfterDelay(21, () -> {
                status(b, l, Status.RIPE);
                long before = l.energy().stored();
                h.runAfterDelay(45, () -> {
                    b.same(c.qubits(), 256, "free qubits once all is ripe");
                    b.same(l.energy().stored(), before, "energy of the loader");
                    h.succeed();
                });
            });
        });
    }

    private static void growPadLeavesTheRest(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        WorldLoader l = loader(b, disk("growth_disk", 128));
        h.setBlock(PAD, Blocks.BUDDING_AMETHYST);
        h.setBlock(PAD.offset(2, 0, 2), Blocks.IRON_BLOCK);
        long before = l.energy().stored();
        h.runAfterDelay(READY + 200, () -> {
            status(b, l, Status.NO_PLANTS);
            b.check(h.getBlockState(PAD).is(Blocks.BUDDING_AMETHYST) && h.getBlockState(PAD.offset(2, 0, 2)).is(Blocks.IRON_BLOCK), "the blocks have changed");
            b.same(l.energy().stored(), before, "energy of the loader");
            h.succeed();
        });
    }

    private static void growPadGrowsATree(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        modules(loader(b, disk("growth_disk", 128)), "speed_module");
        BlockPos at = PAD.offset(2, 1, 2);
        h.setBlock(at.below(), Blocks.DIRT);
        h.setBlock(at, Blocks.OAK_SAPLING);
        // Plants need light, and it may be night by the time this test runs.
        h.setBlock(at.west(), Blocks.GLOWSTONE);
        h.succeedWhen(() -> b.check(h.getBlockState(at).is(BlockTags.LOGS), "no tree has grown"));
    }

    private static void growPadWaitsForEnergy(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        List<BlockPos> plants = field(b, 0);
        WorldLoader l = loader(b, disk("growth_disk", 128));
        l.energy().extract(Long.MAX_VALUE / 4, true);
        h.runAfterDelay(READY + 60, () -> {
            status(b, l, Status.CHARGING);
            // The game itself may have given one turn, but not more in so short a time.
            for (BlockPos at : plants) b.check(h.getBlockState(at).getValue(CropBlock.AGE) <= 1, "it grew without energy");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ jumps
    private static final BlockPos FAR_PAD = new BlockPos(18, 3, 20), FAR_LOADER = new BlockPos(17, 2, 20);
    private static final int FAR_WIDE = 3;

    /** Jump glass round a pad, where nothing else stands. */
    private static void glaze(Bench b, BlockPos pad, int wide, int deep) {
        for (BlockPos at : BlockPos.betweenClosed(pad.offset(-1, -1, -1), pad.offset(wide, -1, deep))) if (b.h.getBlockState(at).isAir()) b.h.setBlock(at, Pockets.JUMP_GLASS.get());
    }
    private static long lit(Bench b, BlockPos pad, int wide, int deep) {
        return BlockPos.betweenClosedStream(pad.offset(-1, -1, -1), pad.offset(wide, -1, deep)).map(b.h::getBlockState).filter(s -> s.is(Pockets.JUMP_GLASS.get()) && s.getValue(BlockStateProperties.LIT)).count();
    }
    /** A pad of 3 × 3 plates and its loader, on no network. */
    private static WorldLoader far(Bench b, BlockPos pad, BlockPos loader) {
        for (int x = 0; x < FAR_WIDE; x++) for (int z = 0; z < FAR_WIDE; z++) b.h.setBlock(pad.offset(x, -1, z), Pockets.PLATE.get());
        WorldLoader l = (WorldLoader) b.machine("world_loader", loader, Direction.WEST);
        b.energy(loader);
        glaze(b, pad, FAR_WIDE, FAR_WIDE);
        return l;
    }
    private static ItemStack to(Bench b, BlockPos loader) {
        ItemStack disk = Bench.stack("jump_disk", 1);
        disk.set(Pockets.JUMP.get(), GlobalPos.of(b.h.getLevel().dimension(), b.h.absolutePos(loader)));
        return disk;
    }
    private static final Vec3 IN = new Vec3(1.4, 0, 1.6);
    private static Vec3 on(Bench b, BlockPos pad) { return Vec3.atLowerCornerOf(b.h.absolutePos(pad)).add(IN); }
    private static boolean at(Entity who, Vec3 place) { return who.position().distanceTo(place) < .01; }
    /** Longer than a wait and the gap between two looks at the pad. */
    private static final int WAIT = 55;

    private static void jumpMovesAPlayer(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.served(b);
        far(b, FAR_PAD, FAR_LOADER);
        WorldLoader l = loader(b, to(b, FAR_LOADER));
        h.runAfterDelay(READY, () -> {
            status(b, l, Status.READY);
            long before = l.energy().stored();
            b.player.setPos(on(b, PAD));
            h.runAfterDelay(30, () -> {
                b.told("jump.wait");
                b.check(at(b.player, on(b, PAD)), "the player jumped too soon");
            });
            h.runAfterDelay(WAIT, () -> {
                b.check(at(b.player, on(b, FAR_PAD)), "the player is at " + b.player.position() + " and the loader says " + l.said());
                b.same(before - l.energy().stored(), Pockets.JUMP_FE.get(), "FE for the jump");
                b.same(c.qubits(), 240, "free qubits");
                h.succeed();
            });
        });
    }

    private static void jumpNeedsGlass(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        far(b, FAR_PAD, FAR_LOADER);
        WorldLoader l = loader(b, to(b, FAR_LOADER));
        // The loader takes one place of the ring.
        int all = 2 * (PocketTests.WIDE + PocketTests.DEEP) + 3;
        BlockPos corner = PAD.offset(PocketTests.WIDE, -1, PocketTests.DEEP);
        h.setBlock(corner, Blocks.GLASS);
        long[] most = {0};
        boolean[] part = {false};
        h.onEachTick(() -> {
            long n = lit(b, PAD, PocketTests.WIDE, PocketTests.DEEP);
            if (n > 0 && n < all && at(b.player, on(b, PAD))) part[0] = true;
            most[0] = Math.max(most[0], n);
        });
        // All steps are set at the start, because the game does not bear several new ones from within a step.
        h.runAfterDelay(READY, () -> {
            status(b, l, Status.PAD);
            b.check(l.said().equals("jump_no_glass"), "the loader says " + l.said());
            b.player.setPos(on(b, PAD));
        });
        int whole = READY + WAIT;
        h.runAfterDelay(whole, () -> {
            b.check(at(b.player, on(b, PAD)), "the player jumped without a whole ring");
            b.same(most[0], 0L, "lit pieces of a ring with a gap");
            h.setBlock(corner, Pockets.JUMP_GLASS.get());
        });
        h.runAfterDelay(whole + WAIT + 25, () -> {
            b.check(at(b.player, on(b, FAR_PAD)), "the player did not jump: " + l.said());
            b.check(part[0], "the ring did not light up piece by piece");
            b.same(most[0], (long) all, "lit pieces of the ring");
        });
        h.runAfterDelay(whole + WAIT + 60, () -> {
            b.same(lit(b, PAD, PocketTests.WIDE, PocketTests.DEEP) + lit(b, FAR_PAD, FAR_WIDE, FAR_WIDE), 0L, "pieces that stayed lit");
            h.succeed();
        });
    }

    private static void jumpDoesNotBounce(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        WorldLoader far = far(b, FAR_PAD, FAR_LOADER), l = loader(b, to(b, FAR_LOADER));
        far.setItem(0, to(b, PocketTests.LOADER));
        // A second way out of the clean room, to join the far loader to the same network.
        BlockPos port = PocketTests.CORE.east(), wall = port.east(2);
        b.machine("quantum_port", port, Direction.NORTH);
        b.machine("wall_socket", wall, Direction.EAST);
        b.fine(b.cable(port, Direction.EAST, wall, Direction.WEST));
        b.fine(b.cable(wall, Direction.EAST, FAR_LOADER, Direction.WEST));
        h.runAfterDelay(READY, () -> {
            status(b, l, Status.READY);
            status(b, far, Status.READY);
            b.player.setPos(on(b, PAD));
            h.runAfterDelay(200, () -> {
                b.check(at(b.player, on(b, FAR_PAD)), "the player did not stay on the second pad");
                b.player.setPos(on(b, FAR_PAD).add(0, 0, 8));
                h.runAfterDelay(10, () -> b.player.setPos(on(b, FAR_PAD)));
                h.runAfterDelay(10 + WAIT, () -> {
                    b.check(at(b.player, on(b, PAD)), "the player did not go back");
                    h.succeed();
                });
            });
        });
    }

    private static void jumpIsCancelledByLeaving(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        far(b, FAR_PAD, FAR_LOADER);
        WorldLoader l = loader(b, to(b, FAR_LOADER));
        h.runAfterDelay(READY, () -> {
            long before = l.energy().stored();
            Vec3 beside = on(b, PAD).add(0, 0, 8);
            b.player.setPos(on(b, PAD));
            h.runAfterDelay(30, () -> b.player.setPos(beside));
            h.runAfterDelay(100, () -> {
                b.check(at(b.player, beside), "the player jumped after stepping off");
                b.same(l.energy().stored(), before, "energy of the loader");
                h.succeed();
            });
        });
    }

    private static void jumpFindsAFreePlace(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        far(b, FAR_PAD, FAR_LOADER);
        WorldLoader l = loader(b, to(b, FAR_LOADER));
        for (int x = 0; x < FAR_WIDE; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < FAR_WIDE; z++) h.setBlock(FAR_PAD.offset(x, y, z), Blocks.STONE);
        h.runAfterDelay(READY, () -> {
            long before = l.energy().stored();
            b.player.setPos(on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.check(at(b.player, on(b, PAD)), "the player jumped into stone");
                b.told("loader.jump_no_room");
                b.check(l.said().equals("jump_no_room"), "the loader says " + l.said());
                b.same(l.energy().stored(), before, "energy of the loader");
                for (int x = 0; x < FAR_WIDE; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < FAR_WIDE; z++) if (y > 0 || x != 1 || z != 1) h.setBlock(FAR_PAD.offset(x, y, z), Blocks.AIR);
                h.runAfterDelay(30, () -> {
                    BlockPos in = b.player.blockPosition().subtract(h.absolutePos(FAR_PAD));
                    b.check(in.getY() == 0 && in.distManhattan(new BlockPos(1, 0, 1)) == 1, "the player is at " + in + " of the far pad");
                    h.succeed();
                });
            });
        });
    }

    private static void jumpBringsTheMount(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        far(b, FAR_PAD, FAR_LOADER);
        WorldLoader l = loader(b, to(b, FAR_LOADER));
        var horse = h.spawn(EntityType.HORSE, PAD.offset(1, 0, 1));
        horse.setNoAi(true);
        h.runAfterDelay(READY, () -> {
            long before = l.energy().stored();
            b.player.setPos(horse.position());
            b.check(b.player.startRiding(horse, true), "the player cannot ride");
            h.runAfterDelay(WAIT, () -> {
                b.check(b.player.getVehicle() == horse, "the player no longer rides");
                b.check(horse.blockPosition().equals(h.absolutePos(FAR_PAD.offset(1, 0, 1))), "the horse is at " + horse.position() + " and the loader says " + l.said());
                b.same(before - l.energy().stored(), Pockets.JUMP_FE.get(), "FE for the jump");
                h.succeed();
            });
        });
    }

    private static void rights(Bench b, WorldLoader l, Bench who, Set<Right> rights) {
        l.devices(d -> b.networks().setAccess(d.id(), Access.ownedBy(b.player.getUUID()).withPlayer(who.player.getUUID(), rights)));
    }
    private static void jumpNeedsTheRight(GameTestHelper h) {
        Bench b = new Bench(h), guest = new Bench(h);
        PocketTests.served(b);
        WorldLoader far = far(b, FAR_PAD, FAR_LOADER), l = loader(b, to(b, FAR_LOADER));
        Set<Right> none = EnumSet.noneOf(Right.class), all = EnumSet.allOf(Right.class);
        h.runAfterDelay(READY, () -> {
            rights(b, l, guest, none);
            rights(b, far, guest, all);
            guest.player.setPos(on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.check(at(guest.player, on(b, PAD)), "the player jumped without a right at the near end");
                guest.told("loader.jump_no_right");
                rights(b, l, guest, all);
                rights(b, far, guest, none);
                h.runAfterDelay(WAIT, () -> {
                    b.check(at(guest.player, on(b, PAD)), "the player jumped without a right at the far end");
                    guest.told("loader.jump_no_right");
                    ItemStack disk = Bench.stack("jump_disk", 1);
                    guest.player.setItemInHand(InteractionHand.MAIN_HAND, disk);
                    PocketTests.useOn(guest, FAR_LOADER);
                    guest.told("refused.manage");
                    b.check(!disk.has(Pockets.JUMP.get()), "the disk was set without the right to manage");
                    rights(b, far, guest, EnumSet.of(Right.VIEW));
                    h.runAfterDelay(25, () -> {
                        b.check(at(guest.player, on(b, FAR_PAD)), "the player did not jump with the right to look");
                        rights(b, far, guest, all);
                        PocketTests.useOn(guest, FAR_LOADER);
                        guest.told("jump_disk.set");
                        b.check(guest.player.containerMenu == guest.player.inventoryMenu, "the loader opened");
                        b.check(GlobalPos.of(h.getLevel().dimension(), h.absolutePos(FAR_LOADER)).equals(disk.get(Pockets.JUMP.get())), "the disk leads to " + disk.get(Pockets.JUMP.get()));
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void jumpAvoidsWorkingPads(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        WorldLoader far = far(b, FAR_PAD, FAR_LOADER), l = loader(b, to(b, FAR_LOADER));
        far.setItem(0, Bench.stack("fluid_disk", 1));
        h.runAfterDelay(READY, () -> {
            b.player.setPos(on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.told("loader.jump_far_busy");
                far.setItem(0, ItemStack.EMPTY);
                far.toggle();
                h.runAfterDelay(25, () -> {
                    b.told("loader.jump_far_off");
                    b.check(at(b.player, on(b, PAD)), "the player jumped");
                    far.toggle();
                    h.runAfterDelay(25, () -> {
                        b.check(at(b.player, on(b, FAR_PAD)), "the player did not jump once the far pad was free: " + l.said());
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void jumpStaysOutOfWorlds(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        ServerLevel pockets = Pockets.level(h.getLevel().getServer());
        // In a plot that no other test uses.
        BlockPos at = new BlockPos(3_000 * 512 + 8, 65, 8);
        pockets.getChunk(at);
        pockets.setBlockAndUpdate(at, Pockets.LOADER.block().get().defaultBlockState());
        WorldLoader inside = (WorldLoader) pockets.getBlockEntity(at);
        ItemStack disk = Bench.stack("jump_disk", 1);
        ((HandTool) disk.getItem()).onItemUseFirst(disk, new UseOnContext(pockets, b.player, InteractionHand.MAIN_HAND, disk, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)) {});
        b.told("loader.jump_in_world");
        b.check(!disk.has(Pockets.JUMP.get()), "a disk was set on a loader in a stored world");
        inside.setItem(0, to(b, FAR_LOADER));
        h.onEachTick(() -> inside.serverTick(pockets));
        ItemStack in = Bench.stack("jump_disk", 1);
        in.set(Pockets.JUMP.get(), GlobalPos.of(Pockets.LEVEL, at));
        loader(b, in);
        h.runAfterDelay(READY, () -> {
            status(b, inside, Status.PAD);
            b.check(inside.said().equals("jump_in_world"), "the loader in the world says " + inside.said());
            b.player.setPos(on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.told("loader.jump_in_world");
                b.check(at(b.player, on(b, PAD)), "the player jumped into a stored world");
                pockets.getChunk(at);
                pockets.removeBlock(at, false);
                h.succeed();
            });
        });
    }

    private static void jumpWaitsForTheFarChunk(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        BlockPos pad = FAR_PAD.offset(2_000, 0, 0), loader = FAR_LOADER.offset(2_000, 0, 0), place = h.absolutePos(loader);
        far(b, pad, loader);
        loader(b, to(b, loader));
        h.runAfterDelay(READY + 100, () -> {
            var chunks = h.getLevel().getChunkSource();
            int x = SectionPos.blockToSectionCoord(place.getX()), z = SectionPos.blockToSectionCoord(place.getZ());
            b.check(chunks.getChunkNow(x, z) == null, "the far land is still loaded, so this shows nothing");
            b.player.setPos(on(b, PAD));
            h.runAfterDelay(200, () -> {
                b.check(at(b.player, on(b, pad)), "the player is at " + b.player.position());
                b.check(chunks.getChunkNow(x, z) != null, "the player arrived in land that is not there");
                h.succeed();
            });
        });
    }

    private static void jumpReachesTheNether(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
        BlockPos low = new BlockPos(1_000, 100, 1_000), loader = low.offset(-1, -1, 0);
        nether.getChunk(low);
        for (BlockPos at : BlockPos.betweenClosed(low.offset(-2, 0, -1), low.offset(3, 3, 3))) nether.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        for (int x = 0; x < FAR_WIDE; x++) for (int z = 0; z < FAR_WIDE; z++) nether.setBlockAndUpdate(low.offset(x, -1, z), Pockets.PLATE.get().defaultBlockState());
        nether.setBlockAndUpdate(loader, Pockets.LOADER.block().get().defaultBlockState());
        ItemStack disk = Bench.stack("jump_disk", 1);
        disk.set(Pockets.JUMP.get(), GlobalPos.of(Level.NETHER, loader));
        WorldLoader l = loader(b, disk);
        var horse = h.spawn(EntityType.HORSE, PAD.offset(1, 0, 1));
        horse.setNoAi(true);
        h.runAfterDelay(READY, () -> {
            b.player.setPos(horse.position());
            b.check(b.player.startRiding(horse, true), "the player cannot ride");
            h.runAfterDelay(WAIT + 40, () -> {
                b.check(b.player.level() == nether, "the player is still at home: " + l.said());
                b.check(b.player.getVehicle() != null, "the horse stayed behind");
                b.check(b.player.getVehicle().blockPosition().equals(low.offset(1, 0, 1)), "the horse is at " + b.player.getVehicle().position());
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ mobs
    private static ItemStack mob(EntityType<?> kind, int qubits) {
        ItemStack disk = disk("mob_disk", qubits);
        disk.set(Pockets.MOB.get(), EntityType.getKey(kind));
        return disk;
    }
    /** Mobs that came during this test. Older ones have walked over from another. */
    private static int count(GameTestHelper h, EntityType<?> kind) { return h.getLevel().getEntities(kind, TestCalls.bounds(h).inflate(2), e -> e.isAlive() && e.tickCount <= h.getTick()).size(); }

    private static void mobDiskIsSetOnAMob(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack disk = Bench.stack("mob_disk", 1);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, disk);
        for (EntityType<? extends Mob> kind : List.of(EntityType.COW, EntityType.HORSE, EntityType.VILLAGER)) {
            ResourceLocation before = disk.get(Pockets.MOB.get());
            boolean may = kind != EntityType.VILLAGER;
            Mob one = h.spawn(kind, new BlockPos(16, 2, 28));
            b.player.interactOn(one, InteractionHand.MAIN_HAND);
            b.told(may ? "mob_disk.set" : "mob_disk.refused");
            b.check((may ? EntityType.getKey(kind) : before).equals(disk.get(Pockets.MOB.get())), "the disk is set to " + disk.get(Pockets.MOB.get()));
            b.check(!b.player.isPassenger(), "the player got on the horse");
            b.check(b.player.containerMenu == b.player.inventoryMenu, "a screen opened");
            one.discard();
        }
        h.succeed();
    }

    private static void mobPadMakesMobs(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.served(b);
        WorldLoader l = loader(b, mob(EntityType.ZOMBIE, 32));
        long before = l.energy().stored();
        h.runAfterDelay(READY, () -> {
            b.same(count(h, EntityType.ZOMBIE), 2, "zombies");
            b.same(before - l.energy().stored(), 80_000, "FE for them");
            b.same(c.qubits(), 224, "free qubits");
            h.succeed();
        });
    }

    /** Long enough for four rounds with speed modules. */
    private static final int FULL = READY + 200;
    /** Later versions wall a test in with barriers. 1.20.1 does not, so cows would walk off the platform and out of the count. */
    private static void pen(GameTestHelper h) {
        for (int i = 0; i < 32; i++) for (int y = 1; y <= 2; y++) {
            for (BlockPos at : List.of(new BlockPos(i, y, 0), new BlockPos(i, y, 31), new BlockPos(0, y, i), new BlockPos(31, y, i))) h.setBlock(at, Blocks.BARRIER);
        }
    }
    private static WorldLoader herd(Bench b) {
        pen(b.h);
        PocketTests.served(b);
        WorldLoader l = loader(b, mob(EntityType.COW, 128));
        modules(l, "speed_module");
        return l;
    }

    private static void mobPadStopsAtItsLimit(GameTestHelper h) {
        Bench b = new Bench(h);
        WorldLoader l = herd(b);
        h.runAfterDelay(FULL, () -> {
            b.same(count(h, EntityType.COW), 32, "cows");
            status(b, l, Status.CROWDED);
            h.getLevel().getEntities(EntityType.COW, TestCalls.bounds(h), Entity::isAlive).get(0).kill();
            h.runAfterDelay(65, () -> {
                b.same(count(h, EntityType.COW), 32, "cows after one was killed");
                h.succeed();
            });
        });
    }

    private static void mobLimitSurvivesASave(GameTestHelper h) {
        Bench b = new Bench(h);
        WorldLoader l = herd(b);
        h.runAfterDelay(FULL, () -> {
            ServerLevel level = h.getLevel();
            BlockPos at = l.getBlockPos();
            var saved = l.saveWithFullMetadata();
            level.setBlockEntity(BlockEntity.loadStatic(at, level.getBlockState(at), saved));
            h.runAfterDelay(200, () -> {
                WorldLoader again = (WorldLoader) level.getBlockEntity(at);
                b.check(again != l, "the loader was not loaded again");
                status(b, again, Status.CROWDED);
                b.same(count(h, EntityType.COW), 32, "cows after the loader was loaded again");
                h.succeed();
            });
        });
    }

    private static void mobPadRespectsPeaceful(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        WorldLoader l = loader(b, ItemStack.EMPTY);
        long before = l.energy().stored();
        Status[] zombie = {Status.IDLE}, cow = {Status.IDLE};
        // Other tests share the difficulty, so it is set back in the same tick. The loader looks only once in 20 ticks.
        h.onEachTick(() -> {
            if (h.getTick() < READY || h.getTick() >= READY + 40) return;
            var server = h.getLevel().getServer();
            Difficulty was = h.getLevel().getDifficulty();
            Status[] into = h.getTick() < READY + 20 ? zombie : cow;
            server.setDifficulty(Difficulty.PEACEFUL, true);
            l.setItem(0, mob(into == zombie ? EntityType.ZOMBIE : EntityType.COW, 16));
            l.serverTick(h.getLevel());
            if (l.status() != Status.IDLE) into[0] = l.status();
            l.setItem(0, ItemStack.EMPTY);
            l.serverTick(h.getLevel());
            server.setDifficulty(was, true);
            if (into == zombie) b.same(l.energy().stored(), before, "energy after zombies on Peaceful");
        });
        h.runAfterDelay(READY + 45, () -> {
            b.check(zombie[0] == Status.PEACEFUL, "with zombies it says " + zombie[0]);
            b.same(count(h, EntityType.ZOMBIE), 0, "zombies on Peaceful");
            b.check(cow[0] == Status.COOLING, "with cows it says " + cow[0]);
            b.same(count(h, EntityType.COW), 1, "cows on Peaceful");
            h.succeed();
        });
    }

    private static void mobPadNeedsRoom(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        WorldLoader l = loader(b, mob(EntityType.IRON_GOLEM, 16));
        long before = l.energy().stored();
        for (int x = 0; x < PocketTests.WIDE; x++) for (int z = 0; z < PocketTests.DEEP; z++) h.setBlock(PAD.offset(x, 2, z), Blocks.STONE);
        h.runAfterDelay(READY, () -> {
            status(b, l, Status.NO_ROOM);
            b.same(l.energy().stored(), before, "energy of the loader");
            h.succeed();
        });
    }

    /** Efficiency modules take part of every price away. */
    private static void modulesHelpPads(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        far(b, FAR_PAD, FAR_LOADER);
        WorldLoader l = loader(b, mob(EntityType.COW, 16));
        modules(l, "efficiency_module");
        long full = l.energy().stored();
        h.runAfterDelay(READY, () -> {
            b.same(full - l.energy().stored(), l.upgrades().cost(20_000), "FE for a cow");
            glaze(b, PAD, PocketTests.WIDE, PocketTests.DEEP);
            l.setItem(0, to(b, FAR_LOADER));
            long before = l.energy().stored();
            h.runAfterDelay(21, () -> b.player.setPos(on(b, PAD)));
            h.runAfterDelay(21 + WAIT, () -> {
                b.check(at(b.player, on(b, FAR_PAD)), "the player did not jump: " + l.said());
                b.same(before - l.energy().stored(), l.upgrades().cost(Pockets.JUMP_FE.get()), "FE for a jump");
                h.succeed();
            });
        });
    }
}

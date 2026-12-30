package dev.siliconics.test;

import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.EntityType;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tiles;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.pocket.PadGrowth;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.pocket.WorldLoader.Status;
import dev.siliconics.quantum.Cryostat;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockFarmland;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;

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
        SharedGameTests.add("jumpWaitsForTheFarChunk", 1_000, PadTests::jumpWaitsForTheFarChunk);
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
        if (qubits > 0) Stacks.set(disk, Pockets.PAD_QUBITS.get(), qubits);
        return disk;
    }
    private static WorldLoader loader(Bench b, ItemStack disk) {
        WorldLoader l = PocketTests.loader(b, "world_disk");
        if (Stacks.is(disk, Pockets.JUMP_DISK.get())) glaze(b, PAD, PocketTests.WIDE, PocketTests.DEEP);
        l.setInventorySlotContents(0, disk);
        return l;
    }
    private static void modules(WorldLoader l, String module) { for (int i = 0; i < 4; i++) l.upgrades().setInventorySlotContents(i, Bench.stack(module, 1)); }
    private static void status(Bench b, WorldLoader l, Status wanted) { b.check(l.status() == wanted, "the loader says " + l.status() + " " + l.said() + " and not " + wanted); }

    // ------------------------------------------------------------------ plants
    private static void growthFollowsTheRule(GameTestHelper h) {
        h.assertTrue(Math.abs(PadGrowth.turns(128, 3) - .234) < .0005, "128 qubits give " + PadGrowth.turns(128, 3) + " turns");
        h.assertTrue(PadGrowth.turns(128, 0) == 0, "plants grow although the game rule stops them");
        h.succeed();
    }

    /** Wet farmland on the whole pad, with wheat of this age in two places that are not beside each other. */
    private static List<BlockPos> field(Bench b, int age) {
        for (int x = 0; x < PocketTests.WIDE; x++) for (int z = 0; z < PocketTests.DEEP; z++) b.h.setBlock(PAD.add(x, 0, z), Blocks.FARMLAND.getDefaultState().withProperty(BlockFarmland.MOISTURE, 7));
        b.h.setBlock(PAD.add(2, 0, 1), Blocks.WATER);
        List<BlockPos> plants = List.of(PAD.add(1, 1, 1), PAD.add(3, 1, 1));
        for (BlockPos at : plants) b.h.setBlock(at, Blocks.WHEAT.getDefaultState().withProperty(BlockCrops.AGE, age));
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
            for (BlockPos at : plants) b.same(h.getBlockState(at).getValue(BlockCrops.AGE), 7, "age of the wheat");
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
            for (BlockPos at : plants) h.setBlock(at, Blocks.WHEAT.getDefaultState().withProperty(BlockCrops.AGE, 7));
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
        h.setBlock(PAD.add(2, 0, 2), Blocks.IRON_BLOCK);
        long before = l.energy().stored();
        h.runAfterDelay(READY + 200, () -> {
            status(b, l, Status.NO_PLANTS);
            b.check(States.is(h.getBlockState(PAD), Blocks.BUDDING_AMETHYST) && States.is(h.getBlockState(PAD.add(2, 0, 2)), Blocks.IRON_BLOCK), "the blocks have changed");
            b.same(l.energy().stored(), before, "energy of the loader");
            h.succeed();
        });
    }

    private static void growPadGrowsATree(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        modules(loader(b, disk("growth_disk", 128)), "speed_module");
        BlockPos at = PAD.add(2, 1, 2);
        h.setBlock(at.down(), Blocks.DIRT);
        h.setBlock(at, Blocks.OAK_SAPLING);
        h.succeedWhen(() -> b.check(h.getBlockState(at).getBlock() instanceof BlockLog, "no tree has grown"));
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
            for (BlockPos at : plants) b.check(h.getBlockState(at).getValue(BlockCrops.AGE) <= 1, "it grew without energy");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ jumps
    private static final BlockPos FAR_PAD = new BlockPos(18, 3, 20), FAR_LOADER = new BlockPos(17, 2, 20);
    private static final int FAR_WIDE = 3;

    /** Jump glass round a pad, where nothing else stands. */
    private static void glaze(Bench b, BlockPos pad, int wide, int deep) {
        for (BlockPos at : BlockPos.getAllInBox(pad.add(-1, -1, -1), pad.add(wide, -1, deep))) if (States.isAir(b.h.getBlockState(at))) b.h.setBlock(at, Pockets.JUMP_GLASS.get());
    }
    private static long lit(Bench b, BlockPos pad, int wide, int deep) {
        long n = 0;
        for (BlockPos at : BlockPos.getAllInBox(pad.add(-1, -1, -1), pad.add(wide, -1, deep))) {
            IBlockState s = b.h.getBlockState(at);
            if (States.is(s, Pockets.JUMP_GLASS.get()) && s.getValue(BlockStateProperties.LIT)) n++;
        }
        return n;
    }
    /** A pad of 3 × 3 plates and its loader, on no network. */
    private static WorldLoader far(Bench b, BlockPos pad, BlockPos loader) {
        for (int x = 0; x < FAR_WIDE; x++) for (int z = 0; z < FAR_WIDE; z++) b.h.setBlock(pad.add(x, -1, z), Pockets.PLATE.get());
        WorldLoader l = (WorldLoader) b.machine("world_loader", loader, EnumFacing.WEST);
        b.energy(loader);
        glaze(b, pad, FAR_WIDE, FAR_WIDE);
        return l;
    }
    private static ItemStack to(Bench b, BlockPos loader) {
        ItemStack disk = Bench.stack("jump_disk", 1);
        Stacks.set(disk, Pockets.JUMP.get(), GlobalPos.of(Levels.dimension(b.h.getLevel()), b.h.absolutePos(loader)));
        return disk;
    }
    private static final Vec3d IN = new Vec3d(1.4, 0, 1.6);
    private static Vec3d on(Bench b, BlockPos pad) { return Positions.atLowerCornerOf(b.h.absolutePos(pad)).add(IN); }
    private static boolean at(Entity who, Vec3d place) { return Entities.position(who).distanceTo(place) < .01; }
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
            Acts.move(b.player, on(b, PAD));
            h.runAfterDelay(30, () -> {
                b.told("jump.wait");
                b.check(at(b.player, on(b, PAD)), "the player jumped too soon");
            });
            h.runAfterDelay(WAIT, () -> {
                b.check(at(b.player, on(b, FAR_PAD)), "the player is at " + Entities.position(b.player) + " and the loader says " + l.said());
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
        BlockPos corner = PAD.add(PocketTests.WIDE, -1, PocketTests.DEEP);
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
            Acts.move(b.player, on(b, PAD));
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
        far.setInventorySlotContents(0, to(b, PocketTests.LOADER));
        // A second way out of the clean room, to join the far loader to the same network.
        BlockPos port = PocketTests.CORE.east(), wall = port.east(2);
        b.machine("quantum_port", port, EnumFacing.NORTH);
        b.machine("wall_socket", wall, EnumFacing.EAST);
        b.fine(b.cable(port, EnumFacing.EAST, wall, EnumFacing.WEST));
        b.fine(b.cable(wall, EnumFacing.EAST, FAR_LOADER, EnumFacing.WEST));
        h.runAfterDelay(READY, () -> {
            status(b, l, Status.READY);
            status(b, far, Status.READY);
            Acts.move(b.player, on(b, PAD));
            h.runAfterDelay(200, () -> {
                b.check(at(b.player, on(b, FAR_PAD)), "the player did not stay on the second pad");
                Acts.move(b.player, on(b, FAR_PAD).add(0, 0, 8));
                h.runAfterDelay(10, () -> Acts.move(b.player, on(b, FAR_PAD)));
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
            Vec3d beside = on(b, PAD).add(0, 0, 8);
            Acts.move(b.player, on(b, PAD));
            h.runAfterDelay(30, () -> Acts.move(b.player, beside));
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
        for (int x = 0; x < FAR_WIDE; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < FAR_WIDE; z++) h.setBlock(FAR_PAD.add(x, y, z), Blocks.STONE);
        h.runAfterDelay(READY, () -> {
            long before = l.energy().stored();
            Acts.move(b.player, on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.check(at(b.player, on(b, PAD)), "the player jumped into stone");
                b.told("loader.jump_no_room");
                b.check(l.said().equals("jump_no_room"), "the loader says " + l.said());
                b.same(l.energy().stored(), before, "energy of the loader");
                for (int x = 0; x < FAR_WIDE; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < FAR_WIDE; z++) if (y > 0 || x != 1 || z != 1) h.setBlock(FAR_PAD.add(x, y, z), Blocks.AIR);
                h.runAfterDelay(30, () -> {
                    BlockPos in = Entities.blockPosition(b.player).subtract(h.absolutePos(FAR_PAD));
                    b.check(in.getY() == 0 && Math.abs(in.getX() - 1) + Math.abs(in.getZ() - 1) == 1, "the player is at " + in + " of the far pad");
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
        var horse = (EntityHorse) h.spawn(Acts.HORSE, PAD.add(1, 0, 1));
        horse.setNoAI(true);
        h.runAfterDelay(READY, () -> {
            long before = l.energy().stored();
            Acts.move(b.player, Entities.position(horse));
            b.check(b.player.startRiding(horse, true), "the player cannot ride");
            h.runAfterDelay(WAIT, () -> {
                b.check(b.player.getRidingEntity() == horse, "the player no longer rides");
                b.check(Entities.blockPosition(horse).equals(h.absolutePos(FAR_PAD.add(1, 0, 1))), "the horse is at " + Entities.position(horse) + " and the loader says " + l.said());
                b.same(before - l.energy().stored(), Pockets.JUMP_FE.get(), "FE for the jump");
                h.succeed();
            });
        });
    }

    private static void rights(Bench b, WorldLoader l, Bench who, Set<Right> rights) {
        l.devices(d -> b.networks().setAccess(d.id(), Access.ownedBy(b.player.getUniqueID()).withPlayer(who.player.getUniqueID(), rights)));
    }
    private static void jumpNeedsTheRight(GameTestHelper h) {
        Bench b = new Bench(h), guest = new Bench(h);
        PocketTests.served(b);
        WorldLoader far = far(b, FAR_PAD, FAR_LOADER), l = loader(b, to(b, FAR_LOADER));
        Set<Right> none = EnumSet.noneOf(Right.class), all = EnumSet.allOf(Right.class);
        h.runAfterDelay(READY, () -> {
            rights(b, l, guest, none);
            rights(b, far, guest, all);
            Acts.move(guest.player, on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.check(at(guest.player, on(b, PAD)), "the player jumped without a right at the near end");
                guest.told("loader.jump_no_right");
                rights(b, l, guest, all);
                rights(b, far, guest, none);
                h.runAfterDelay(WAIT, () -> {
                    b.check(at(guest.player, on(b, PAD)), "the player jumped without a right at the far end");
                    guest.told("loader.jump_no_right");
                    ItemStack disk = Bench.stack("jump_disk", 1);
                    guest.player.setHeldItem(EnumHand.MAIN_HAND, disk);
                    PocketTests.useOn(guest, FAR_LOADER);
                    guest.told("refused.manage");
                    b.check(!Stacks.has(disk, Pockets.JUMP.get()), "the disk was set without the right to manage");
                    rights(b, far, guest, EnumSet.of(Right.VIEW));
                    h.runAfterDelay(25, () -> {
                        b.check(at(guest.player, on(b, FAR_PAD)), "the player did not jump with the right to look");
                        rights(b, far, guest, all);
                        PocketTests.useOn(guest, FAR_LOADER);
                        guest.told("jump_disk.set");
                        b.check(guest.player.openContainer == guest.player.inventoryContainer, "the loader opened");
                        b.check(GlobalPos.of(Levels.dimension(h.getLevel()), h.absolutePos(FAR_LOADER)).equals(Stacks.get(disk, Pockets.JUMP.get())), "the disk leads to " + Stacks.get(disk, Pockets.JUMP.get()));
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
        far.setInventorySlotContents(0, Bench.stack("fluid_disk", 1));
        h.runAfterDelay(READY, () -> {
            Acts.move(b.player, on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.told("loader.jump_far_busy");
                far.setInventorySlotContents(0, ItemStack.EMPTY);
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
        WorldServer pockets = Pockets.level(h.getLevel().getMinecraftServer());
        // In a plot that no other test uses.
        BlockPos at = new BlockPos(3_000 * 512 + 8, 65, 8);
        pockets.getChunk(at);
        pockets.setBlockState(at, Pockets.LOADER.block().get().getDefaultState());
        WorldLoader inside = (WorldLoader) pockets.getTileEntity(at);
        ItemStack disk = Bench.stack("jump_disk", 1);
        ((HandTool) disk.getItem()).onItemUseFirst(disk, new UseOnContext(pockets, b.player, EnumHand.MAIN_HAND, disk, new BlockHitResult(Positions.atCenterOf(at), EnumFacing.UP, at, false)) {});
        b.told("loader.jump_in_world");
        b.check(!Stacks.has(disk, Pockets.JUMP.get()), "a disk was set on a loader in a stored world");
        inside.setInventorySlotContents(0, to(b, FAR_LOADER));
        h.onEachTick(() -> inside.serverTick(pockets));
        ItemStack in = Bench.stack("jump_disk", 1);
        Stacks.set(in, Pockets.JUMP.get(), GlobalPos.of(Pockets.LEVEL, at));
        loader(b, in);
        h.runAfterDelay(READY, () -> {
            status(b, inside, Status.PAD);
            b.check(inside.said().equals("jump_in_world"), "the loader in the world says " + inside.said());
            Acts.move(b.player, on(b, PAD));
            h.runAfterDelay(WAIT, () -> {
                b.told("loader.jump_in_world");
                b.check(at(b.player, on(b, PAD)), "the player jumped into a stored world");
                pockets.getChunk(at);
                Levels.removeBlock(pockets, at, false);
                h.succeed();
            });
        });
    }

    private static void jumpWaitsForTheFarChunk(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        BlockPos pad = FAR_PAD.add(2_000, 0, 0), loader = FAR_LOADER.add(2_000, 0, 0), place = h.absolutePos(loader);
        far(b, pad, loader);
        loader(b, to(b, loader));
        // The game lets go of land that nobody is near only now and then.
        h.runAfterDelay(READY + 450, () -> {
            int x = Positions.blockToSectionCoord(place.getX()), z = Positions.blockToSectionCoord(place.getZ());
            b.check(Levels.getChunkNow(h.getLevel(), x, z) == null, "the far land is still loaded, so this shows nothing");
            Acts.move(b.player, on(b, PAD));
            h.runAfterDelay(200, () -> {
                b.check(at(b.player, on(b, pad)), "the player is at " + Entities.position(b.player));
                b.check(Levels.getChunkNow(h.getLevel(), x, z) != null, "the player arrived in land that is not there");
                h.succeed();
            });
        });
    }

    private static void jumpReachesTheNether(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        WorldServer nether = Servers.getLevel(h.getLevel().getMinecraftServer(), Levels.NETHER);
        BlockPos low = new BlockPos(1_000, 100, 1_000), loader = low.add(-1, -1, 0);
        nether.getChunk(low);
        for (BlockPos at : BlockPos.getAllInBox(low.add(-2, 0, -1), low.add(3, 3, 3))) nether.setBlockState(at, Blocks.AIR.getDefaultState());
        for (int x = 0; x < FAR_WIDE; x++) for (int z = 0; z < FAR_WIDE; z++) nether.setBlockState(low.add(x, -1, z), Pockets.PLATE.get().getDefaultState());
        nether.setBlockState(loader, Pockets.LOADER.block().get().getDefaultState());
        ItemStack disk = Bench.stack("jump_disk", 1);
        Stacks.set(disk, Pockets.JUMP.get(), GlobalPos.of(Levels.NETHER, loader));
        WorldLoader l = loader(b, disk);
        var horse = (EntityHorse) h.spawn(Acts.HORSE, PAD.add(1, 0, 1));
        horse.setNoAI(true);
        h.runAfterDelay(READY, () -> {
            Acts.move(b.player, Entities.position(horse));
            b.check(b.player.startRiding(horse, true), "the player cannot ride");
            h.runAfterDelay(WAIT + 40, () -> {
                b.check(b.player.dimension == -1, "the player is still at home: " + l.said());
                b.check(b.player.getRidingEntity() != null, "the horse stayed behind");
                b.check(Entities.blockPosition(b.player.getRidingEntity()).equals(low.add(1, 0, 1)), "the horse is at " + Entities.position(b.player.getRidingEntity()));
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ mobs
    private static ItemStack mob(EntityType<?> kind, int qubits) {
        ItemStack disk = disk("mob_disk", qubits);
        Stacks.set(disk, Pockets.MOB.get(), kind.id());
        return disk;
    }
    /** Mobs that came during this test. Older ones have walked over from another. */
    private static int count(GameTestHelper h, EntityType<?> kind) { return (int) Acts.living(h.getLevel(), kind, h.getBounds().grow(14)).stream().filter(e -> e.ticksExisted <= h.getTick()).count(); }

    private static void mobDiskIsSetOnAMob(GameTestHelper h) {
        Bench b = new Bench(h);
        ItemStack disk = Bench.stack("mob_disk", 1);
        b.player.setHeldItem(EnumHand.MAIN_HAND, disk);
        for (EntityType<?> kind : List.of(Acts.COW, Acts.HORSE, Acts.VILLAGER)) {
            ResourceLocation before = Stacks.get(disk, Pockets.MOB.get());
            boolean may = kind != Acts.VILLAGER;
            EntityLiving one = (EntityLiving) h.spawn(kind, new BlockPos(16, 2, 28));
            b.player.interactOn(one, EnumHand.MAIN_HAND);
            b.told(may ? "mob_disk.set" : "mob_disk.refused");
            b.check((may ? kind.id() : before).equals(Stacks.get(disk, Pockets.MOB.get())), "the disk is set to " + Stacks.get(disk, Pockets.MOB.get()));
            b.check(!b.player.isRiding(), "the player got on the horse");
            b.check(b.player.openContainer == b.player.inventoryContainer, "a screen opened");
            one.setDead();
        }
        h.succeed();
    }

    private static void mobPadMakesMobs(GameTestHelper h) {
        Bench b = new Bench(h);
        Cryostat c = PocketTests.served(b);
        WorldLoader l = loader(b, mob(Acts.ZOMBIE, 32));
        long before = l.energy().stored();
        h.runAfterDelay(READY, () -> {
            b.same(count(h, Acts.ZOMBIE), 2, "zombies");
            b.same(before - l.energy().stored(), 80_000, "FE for them");
            b.same(c.qubits(), 224, "free qubits");
            h.succeed();
        });
    }

    /** Long enough for four rounds with speed modules. */
    private static final int FULL = READY + 200;
    private static WorldLoader herd(Bench b) {
        PocketTests.served(b);
        WorldLoader l = loader(b, mob(Acts.COW, 128));
        modules(l, "speed_module");
        return l;
    }

    private static void mobPadStopsAtItsLimit(GameTestHelper h) {
        Bench b = new Bench(h);
        WorldLoader l = herd(b);
        h.runAfterDelay(FULL, () -> {
            b.same(count(h, Acts.COW), 32, "cows");
            status(b, l, Status.CROWDED);
            Acts.living(h.getLevel(), Acts.COW, h.getBounds()).getFirst().onKillCommand();
            h.runAfterDelay(65, () -> {
                b.same(count(h, Acts.COW), 32, "cows after one was killed");
                h.succeed();
            });
        });
    }

    private static void mobLimitSurvivesASave(GameTestHelper h) {
        Bench b = new Bench(h);
        WorldLoader l = herd(b);
        h.runAfterDelay(FULL, () -> {
            WorldServer level = h.getLevel();
            BlockPos at = l.getPos();
            var saved = Tiles.saveWithFullMetadata(l, Levels.registryAccess(level));
            Levels.setBlockEntity(level, Tiles.loadStatic(at, level.getBlockState(at), saved, Levels.registryAccess(level)));
            h.runAfterDelay(200, () -> {
                WorldLoader again = (WorldLoader) level.getTileEntity(at);
                b.check(again != l, "the loader was not loaded again");
                status(b, again, Status.CROWDED);
                b.same(count(h, Acts.COW), 32, "cows after the loader was loaded again");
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
            var server = h.getLevel().getMinecraftServer();
            EnumDifficulty was = h.getLevel().getDifficulty();
            Status[] into = h.getTick() < READY + 20 ? zombie : cow;
            server.setDifficultyForAllWorlds(EnumDifficulty.PEACEFUL);
            l.setInventorySlotContents(0, mob(into == zombie ? Acts.ZOMBIE : Acts.COW, 16));
            l.serverTick(h.getLevel());
            if (l.status() != Status.IDLE) into[0] = l.status();
            l.setInventorySlotContents(0, ItemStack.EMPTY);
            l.serverTick(h.getLevel());
            server.setDifficultyForAllWorlds(was);
            if (into == zombie) b.same(l.energy().stored(), before, "energy after zombies on Peaceful");
        });
        h.runAfterDelay(READY + 45, () -> {
            b.check(zombie[0] == Status.PEACEFUL, "with zombies it says " + zombie[0]);
            b.same(count(h, Acts.ZOMBIE), 0, "zombies on Peaceful");
            b.check(cow[0] == Status.COOLING, "with cows it says " + cow[0]);
            b.same(count(h, Acts.COW), 1, "cows on Peaceful");
            h.succeed();
        });
    }

    private static void mobPadNeedsRoom(GameTestHelper h) {
        Bench b = new Bench(h);
        PocketTests.served(b);
        WorldLoader l = loader(b, mob(Acts.IRON_GOLEM, 16));
        long before = l.energy().stored();
        for (int x = 0; x < PocketTests.WIDE; x++) for (int z = 0; z < PocketTests.DEEP; z++) h.setBlock(PAD.add(x, 2, z), Blocks.STONE);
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
        WorldLoader l = loader(b, mob(Acts.COW, 16));
        modules(l, "efficiency_module");
        long full = l.energy().stored();
        h.runAfterDelay(READY, () -> {
            b.same(full - l.energy().stored(), l.upgrades().cost(20_000), "FE for a cow");
            glaze(b, PAD, PocketTests.WIDE, PocketTests.DEEP);
            l.setInventorySlotContents(0, to(b, FAR_LOADER));
            long before = l.energy().stored();
            h.runAfterDelay(21, () -> Acts.move(b.player, on(b, PAD)));
            h.runAfterDelay(21 + WAIT, () -> {
                b.check(at(b.player, on(b, FAR_PAD)), "the player did not jump: " + l.said());
                b.same(before - l.energy().stored(), l.upgrades().cost(Pockets.JUMP_FE.get()), "FE for a jump");
                h.succeed();
            });
        });
    }
}

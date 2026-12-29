package dev.siliconics.pocket;

import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.DimensionTransition;
import dev.siliconics.mc.DoubleBlockHalf;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tiles;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import org.jspecify.annotations.Nullable;

/**
 * Takes a box of blocks to another place, in another dimension if need be, with their data, the ticks they wait for, and
 * everything that stands between them.
 */
final class Mover {
    private Mover() {}

    /**
     * Nothing drops, spills, or reacts while only half of the blocks have been moved. The game has no flag that skips the
     * removal of a block, so blocks are told they are moved, as by a piston, and lose their block entity before they go.
     */
    private static final int SILENT = 2 | 16 | 32 | 64;

    private record Piece(BlockPos at, IBlockState state, @Nullable NBTTagCompound data) {}
    private record Arrival(Piece piece, BlockPos at, IBlockState previous, @Nullable TileEntity entity) {}
    private record Rider(UUID id, @Nullable UUID vehicle) {}

    private static StructureBoundingBox area(BlockPos low, Vec3i size) { return Positions.bounds(low, low.add(size.getX() - 1, size.getY() - 1, size.getZ() - 1)); }
    static Iterable<BlockPos> box(BlockPos low, Vec3i size) { return BlockPos.getAllInBox(low, low.add(size.getX() - 1, size.getY() - 1, size.getZ() - 1)); }

    /** Blocks in the box that are not air. */
    static int count(WorldServer level, BlockPos low, Vec3i size) {
        int n = 0;
        for (BlockPos p : box(low, size)) if (!States.isAir(level.getBlockState(p))) n++;
        return n;
    }
    /** Everything whose feet are in the box. Riders go with what they ride. */
    static List<Entity> inside(WorldServer level, BlockPos low, Vec3i size) {
        StructureBoundingBox all = area(low, size);
        return Levels.getEntities(level, (Entity) null, Positions.box(all), e -> !e.isRiding() && all.isVecInside(Entities.blockPosition(e)));
    }

    /** @param why the end of a translation key */
    record Problem(String why, BlockPos at) {}

    /** Why these blocks cannot be moved, or null. */
    static @Nullable Problem problem(WorldServer level, BlockPos low, Vec3i size, UUID owner) {
        StructureBoundingBox all = area(low, size);
        for (BlockPos p : box(low, size)) {
            IBlockState s = level.getBlockState(p);
            if (States.isAir(s)) continue;
            if (States.getDestroySpeed(s, level, p) < 0 || States.is(s, Pockets.FIXED)) return new Problem("fixed_block", p.toImmutable());
            BlockPos other = half(p, s);
            if (other != null && !all.isVecInside(other)) return new Problem("sticks_out", p.toImmutable());
            if (!Platform.GET.mayBreak(level, p.toImmutable(), owner)) return new Problem("protected", p.toImmutable());
        }
        return null;
    }
    /** The other half of a block that stands in two places. */
    private static @Nullable BlockPos half(BlockPos p, IBlockState s) {
        if (States.hasProperty(s, BlockStateProperties.DOUBLE_BLOCK_HALF)) return s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? p.up() : p.down();
        if (s.getBlock() instanceof BlockDoor) return s.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.LOWER ? p.up() : p.down();
        if (s.getBlock() instanceof BlockDoublePlant) return s.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.LOWER ? p.up() : p.down();
        if (!(s.getBlock() instanceof BlockBed)) return null;
        EnumFacing head = s.getValue(BlockHorizontal.FACING);
        return p.offset(s.getValue(BlockBed.PART) == BlockBed.EnumPartType.FOOT ? head : head.getOpposite());
    }

    static boolean move(WorldServer from, BlockPos low, Vec3i size, WorldServer to, BlockPos dest) {
        Vec3i by = dest.subtract(low);
        StructureBoundingBox area = area(low, size);
        List<Arrival> arrivals = new ArrayList<>();
        for (BlockPos p : box(low, size)) {
            BlockPos at = p.add(by);
            if (!Levels.isInWorldBounds(to, at)) return false;
            IBlockState previous = to.getBlockState(at);
            if (!States.isAir(previous)) return false;
            IBlockState s = from.getBlockState(p);
            if (States.isAir(s)) continue;
            TileEntity be = from.getTileEntity(p);
            NBTTagCompound data = be == null ? null : Tiles.saveWithFullMetadata(be, Levels.registryAccess(from));
            TileEntity arriving = data == null ? null : Tiles.loadStatic(at, s, data, Levels.registryAccess(to));
            if (data != null && arriving == null) return false;
            arrivals.add(new Arrival(new Piece(p.toImmutable(), s, data), at.toImmutable(), previous, arriving));
        }
        List<Arrival> placed = new ArrayList<>(), cleared = new ArrayList<>();
        List<Entity> things = inside(from, low, size);
        List<Entity> moved = new ArrayList<>();
        List<Rider> travellers = new ArrayList<>();
        Map<UUID, Entity> arrivedEntities = new HashMap<>();
        if (from != to && things.stream().flatMap(Entities::getSelfAndPassengers)
                .map(Entity::getUniqueID).anyMatch(id -> to.getEntityFromUuid(id) != null)) return false;
        boolean complete = false;
        try {
            for (Arrival arrival : arrivals) {
                if (!to.setBlockState(arrival.at(), arrival.piece().state(), SILENT)) return false;
                placed.add(arrival);
                if (arrival.entity() != null) {
                    Levels.setBlockEntity(to, arrival.entity());
                    if (to.getTileEntity(arrival.at()) != arrival.entity()) return false;
                }
            }
            for (Arrival arrival : arrivals) {
                // A container that still had its block entity would drop what it holds, which has already gone with it.
                if (arrival.piece().data() != null) from.removeTileEntity(arrival.piece().at());
                if (!from.setBlockState(arrival.piece().at(), Blocks.AIR.getDefaultState(), SILENT)) return false;
                cleared.add(arrival);
            }
            for (Entity entity : things) {
                int first = travellers.size();
                if (from != to) Entities.getSelfAndPassengers(entity).forEach(passenger -> {
                    Entity vehicle = passenger.getRidingEntity();
                    travellers.add(new Rider(passenger.getUniqueID(), vehicle == null ? null : vehicle.getUniqueID()));
                });
                Entity arrived = teleport(entity, to, by, e -> arrivedEntities.put(e.getUniqueID(), e));
                if (arrived == null) return false;
                moved.add(arrived);
                // A loaded plot can accept entities before its chunks start tracking them.
                for (int i = first; i < travellers.size(); i++) {
                    if (to.getEntityFromUuid(travellers.get(i).id()) == null) return false;
                }
            }
            complete = true;
        } finally {
            if (!complete) {
                for (Arrival arrival : placed) to.setBlockState(arrival.at(), arrival.previous(), SILENT);
                for (Arrival arrival : cleared) restore(from, arrival.piece());
                Vec3i back = low.subtract(dest);
                if (from == to) for (Entity entity : moved) teleport(entity, from, back, DimensionTransition.DO_NOTHING);
                else returnTravellers(from, to, back, travellers, arrivedEntities);
            }
        }

        Levels.getBlockTicks(to).copyAreaFrom(Levels.getBlockTicks(from), area, by);
        Levels.getFluidTicks(to).copyAreaFrom(Levels.getFluidTicks(from), area, by);
        Levels.getBlockTicks(from).clearArea(area);
        Levels.getFluidTicks(from).clearArea(area);
        var target = Positions.moved(area, by.getX(), by.getY(), by.getZ());
        for (Arrival arrival : arrivals) {
            Piece p = arrival.piece();
            settle(from, p.at, area, p.state.getBlock());
            settle(to, arrival.at(), target, p.state.getBlock());
        }
        return true;
    }

    private static void returnTravellers(WorldServer from, WorldServer to, Vec3i back, List<Rider> travellers, Map<UUID, Entity> arrivals) {
        for (Rider rider : travellers) {
            Entity entity = arrivals.get(rider.id());
            if (entity != null && entity.world == to && !entity.isDead) teleport(entity, from, back, DimensionTransition.DO_NOTHING);
        }
        for (Rider rider : travellers) {
            if (rider.vehicle() == null) continue;
            Entity entity = from.getEntityFromUuid(rider.id()), vehicle = from.getEntityFromUuid(rider.vehicle());
            if (entity != null && vehicle != null && entity.getRidingEntity() != vehicle) entity.startRiding(vehicle, true);
        }
    }

    private static @Nullable Entity teleport(Entity entity, WorldServer to, Vec3i by, DimensionTransition.PostDimensionTransition after) {
        Vec3d pos = Entities.position(entity).add(by.getX(), by.getY(), by.getZ());
        return Entities.changeDimension(entity, new DimensionTransition(to, pos, Entities.getDeltaMovement(entity),
                entity.rotationYaw, entity.rotationPitch, after));
    }

    private static void restore(WorldServer level, Piece piece) {
        level.setBlockState(piece.at(), piece.state(), SILENT);
        if (piece.data() == null) return;
        TileEntity entity = Tiles.loadStatic(piece.at(), piece.state(), piece.data(), Levels.registryAccess(level));
        if (entity != null) Levels.setBlockEntity(level, entity);
    }
    /** What stands against the box has to notice what came or went beside it. */
    private static void settle(WorldServer level, BlockPos at, StructureBoundingBox area, Block block) {
        for (EnumFacing d : EnumFacing.values()) {
            BlockPos beside = at.offset(d);
            if (!area.isVecInside(beside)) level.neighborChanged(beside, block, at);
        }
    }
}

package dev.siliconics.pocket;

import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Takes a box of blocks to another place, in another dimension if need be, with their data, the ticks they wait for, and
 * everything that stands between them.
 */
final class Mover {
    private Mover() {}

    /**
     * Nothing drops, spills, or reacts while only half of the blocks have been moved. 1.21.1 has no flag that skips the
     * removal of a block, so blocks are told they are moved, as by a piston, and lose their block entity before they go.
     */
    private static final int SILENT = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_MOVE_BY_PISTON;

    private record Piece(BlockPos at, BlockState state, @Nullable CompoundTag data) {}
    private record Arrival(Piece piece, BlockPos at, BlockState previous, @Nullable BlockEntity entity) {}
    private record Rider(UUID id, @Nullable UUID vehicle) {}

    private static BoundingBox area(BlockPos low, Vec3i size) { return BoundingBox.fromCorners(low, low.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1)); }
    static Iterable<BlockPos> box(BlockPos low, Vec3i size) { return BlockPos.betweenClosed(low, low.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1)); }

    /** Blocks in the box that are not air. */
    static int count(ServerLevel level, BlockPos low, Vec3i size) {
        int n = 0;
        for (BlockPos p : box(low, size)) if (!level.getBlockState(p).isAir()) n++;
        return n;
    }
    /** Everything whose feet are in the box. Riders go with what they ride. */
    static List<Entity> inside(ServerLevel level, BlockPos low, Vec3i size) {
        BoundingBox all = area(low, size);
        return level.getEntities((Entity) null, AABB.of(all), e -> !e.isPassenger() && all.isInside(e.blockPosition()));
    }

    /** @param why the end of a translation key */
    record Problem(String why, BlockPos at) {}

    /** Why these blocks cannot be moved, or null. */
    static @Nullable Problem problem(ServerLevel level, BlockPos low, Vec3i size, UUID owner) {
        BoundingBox all = area(low, size);
        for (BlockPos p : box(low, size)) {
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            if (s.getDestroySpeed(level, p) < 0 || s.is(Pockets.FIXED)) return new Problem("fixed_block", p.immutable());
            BlockPos other = half(p, s);
            if (other != null && !all.isInside(other)) return new Problem("sticks_out", p.immutable());
            if (!Platform.GET.mayBreak(level, p.immutable(), owner)) return new Problem("protected", p.immutable());
        }
        return null;
    }
    /** The other half of a block that stands in two places. */
    private static @Nullable BlockPos half(BlockPos p, BlockState s) {
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? p.above() : p.below();
        return s.getBlock() instanceof BedBlock ? p.relative(BedBlock.getConnectedDirection(s)) : null;
    }

    static boolean move(ServerLevel from, BlockPos low, Vec3i size, ServerLevel to, BlockPos dest) {
        Vec3i by = dest.subtract(low);
        BoundingBox area = area(low, size);
        List<Arrival> arrivals = new ArrayList<>();
        for (BlockPos p : box(low, size)) {
            BlockPos at = p.offset(by);
            if (!to.isInWorldBounds(at)) return false;
            BlockState previous = to.getBlockState(at);
            if (!previous.isAir()) return false;
            BlockState s = from.getBlockState(p);
            if (s.isAir()) continue;
            BlockEntity be = from.getBlockEntity(p);
            CompoundTag data = be == null ? null : be.saveWithFullMetadata(from.registryAccess());
            BlockEntity arriving = data == null ? null : BlockEntity.loadStatic(at, s, data, to.registryAccess());
            if (data != null && arriving == null) return false;
            arrivals.add(new Arrival(new Piece(p.immutable(), s, data), at.immutable(), previous, arriving));
        }
        List<Arrival> placed = new ArrayList<>(), cleared = new ArrayList<>();
        List<Entity> things = inside(from, low, size);
        List<Entity> moved = new ArrayList<>();
        List<Rider> travellers = new ArrayList<>();
        Map<UUID, Entity> arrivedEntities = new HashMap<>();
        if (from != to && things.stream().flatMap(Entity::getSelfAndPassengers)
                .map(Entity::getUUID).anyMatch(id -> to.getEntity(id) != null)) return false;
        boolean complete = false;
        try {
            for (Arrival arrival : arrivals) {
                if (!to.setBlock(arrival.at(), arrival.piece().state(), SILENT)) return false;
                placed.add(arrival);
                if (arrival.entity() != null) {
                    to.setBlockEntity(arrival.entity());
                    if (to.getBlockEntity(arrival.at()) != arrival.entity()) return false;
                }
            }
            for (Arrival arrival : arrivals) {
                // A container that still had its block entity would drop what it holds, which has already gone with it.
                if (arrival.piece().data() != null) from.removeBlockEntity(arrival.piece().at());
                if (!from.setBlock(arrival.piece().at(), Blocks.AIR.defaultBlockState(), SILENT)) return false;
                cleared.add(arrival);
            }
            for (Entity entity : things) {
                int first = travellers.size();
                if (from != to) entity.getSelfAndPassengers().forEach(passenger -> {
                    Entity vehicle = passenger.getVehicle();
                    travellers.add(new Rider(passenger.getUUID(), vehicle == null ? null : vehicle.getUUID()));
                });
                Entity arrived = teleport(entity, to, by, e -> arrivedEntities.put(e.getUUID(), e));
                if (arrived == null) return false;
                moved.add(arrived);
                // A loaded plot can accept entities before its chunks start tracking them.
                for (int i = first; i < travellers.size(); i++) {
                    if (to.getEntity(travellers.get(i).id()) == null) return false;
                }
            }
            complete = true;
        } finally {
            if (!complete) {
                for (Arrival arrival : placed) to.setBlock(arrival.at(), arrival.previous(), SILENT);
                for (Arrival arrival : cleared) restore(from, arrival.piece());
                Vec3i back = low.subtract(dest);
                if (from == to) for (Entity entity : moved) teleport(entity, from, back, DimensionTransition.DO_NOTHING);
                else returnTravellers(from, to, back, travellers, arrivedEntities);
            }
        }

        to.getBlockTicks().copyAreaFrom(from.getBlockTicks(), area, by);
        to.getFluidTicks().copyAreaFrom(from.getFluidTicks(), area, by);
        from.getBlockTicks().clearArea(area);
        from.getFluidTicks().clearArea(area);
        var target = area.moved(by.getX(), by.getY(), by.getZ());
        for (Arrival arrival : arrivals) {
            Piece p = arrival.piece();
            settle(from, p.at, area, p.state.getBlock());
            settle(to, arrival.at(), target, p.state.getBlock());
        }
        return true;
    }

    private static void returnTravellers(ServerLevel from, ServerLevel to, Vec3i back, List<Rider> travellers, Map<UUID, Entity> arrivals) {
        for (Rider rider : travellers) {
            Entity entity = arrivals.get(rider.id());
            if (entity != null && entity.level() == to && !entity.isRemoved()) teleport(entity, from, back, DimensionTransition.DO_NOTHING);
        }
        for (Rider rider : travellers) {
            if (rider.vehicle() == null) continue;
            Entity entity = from.getEntity(rider.id()), vehicle = from.getEntity(rider.vehicle());
            if (entity != null && vehicle != null && entity.getVehicle() != vehicle) entity.startRiding(vehicle, true);
        }
    }

    private static @Nullable Entity teleport(Entity entity, ServerLevel to, Vec3i by, DimensionTransition.PostDimensionTransition after) {
        Vec3 pos = entity.position().add(by.getX(), by.getY(), by.getZ());
        return entity.changeDimension(new DimensionTransition(to, pos, entity.getDeltaMovement(),
                entity.getYRot(), entity.getXRot(), after));
    }

    private static void restore(ServerLevel level, Piece piece) {
        level.setBlock(piece.at(), piece.state(), SILENT);
        if (piece.data() == null) return;
        BlockEntity entity = BlockEntity.loadStatic(piece.at(), piece.state(), piece.data(), level.registryAccess());
        if (entity != null) level.setBlockEntity(entity);
    }
    /** What stands against the box has to notice what came or went beside it. */
    private static void settle(ServerLevel level, BlockPos at, BoundingBox area, Block block) {
        for (Direction d : Direction.values()) {
            BlockPos beside = at.relative(d);
            if (!area.isInside(beside)) level.neighborChanged(beside, block, at);
        }
    }
}

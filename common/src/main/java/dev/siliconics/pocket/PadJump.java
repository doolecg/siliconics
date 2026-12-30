package dev.siliconics.pocket;

import dev.siliconics.Text;
import dev.siliconics.core.security.Right;
import dev.siliconics.far.Links;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Sends players who stand on a pad to another one. Each loader has its own, and nothing of it is saved. */
public final class PadJump {
    /** Ticks between two looks at who stands on the pad. */
    static final int EVERY = 5;
    /** Somebody who has just arrived. They have to step off before the pad takes them. */
    private static final long ARRIVED = Long.MAX_VALUE;
    /** How far over the plates of the far pad a free place may be, and how high over this one somebody still stands on it. */
    private static final int HIGH = 16, STANDS = 2;
    /** The far pad may reach this far from its loader. */
    private static final int REACH = Pad.MOST + 1;

    /** Ticks the glass round the pad takes to light up. The last piece comes on with the jump. */
    private static final int SWEEP = 10;
    private static final long NEVER = Long.MAX_VALUE;

    private final Map<UUID, Long> since = new HashMap<>();
    /** When the glass begins to light up for the next jump. */
    private long glowsFrom = NEVER;
    /** Why somebody who stands here is not taken: the end of a translation key. */
    private @Nullable String why;

    /** What the loader does with a jump disk. Call at every look with a whole pad. */
    WorldLoader.Status look(WorldLoader loader, ServerLevel level, Pad pad) {
        BlockPos gap = Pockets.JUMP_NEEDS_GLASS.get() ? pad.unglazed(level, loader.getBlockPos()) : null;
        if (gap != null) { loader.refuse("jump_no_glass", gap); return WorldLoader.Status.PAD; }
        if (!loader.borrow(Pockets.JUMP_QUBITS.get())) return WorldLoader.Status.NO_QUBITS;
        if (why != null) loader.refuse(why, null);
        return loader.energy().stored() < fe(loader) ? WorldLoader.Status.CHARGING : WorldLoader.Status.READY;
    }
    private static long fe(WorldLoader loader) { return loader.upgrades().cost(Pockets.JUMP_FE.get()); }

    void arrived(UUID who) { since.put(who, ARRIVED); }

    /** Every {@link #EVERY} ticks while the loader is ready, with the pad that was found at the last look. */
    void tick(WorldLoader loader, ServerLevel level, Pad pad, GlobalPos to) {
        long now = level.getGameTime();
        glowsFrom = NEVER;
        // Those who ride together jump together.
        Map<Entity, List<ServerPlayer>> groups = new LinkedHashMap<>();
        Set<UUID> here = new HashSet<>();
        for (ServerPlayer p : level.players()) {
            Entity root = p.getRootVehicle();
            BlockPos in = root.blockPosition().subtract(pad.low());
            if (!p.isAlive() || p.isSpectator() || in.getX() < 0 || in.getY() < 0 || in.getZ() < 0 || in.getX() >= pad.width() || in.getY() >= STANDS || in.getZ() >= pad.depth()) continue;
            groups.computeIfAbsent(root, k -> new ArrayList<>()).add(p);
            here.add(p.getUUID());
        }
        since.keySet().retainAll(here);
        if (groups.isEmpty()) why = null;
        groups.forEach((root, who) -> {
            long from = 0;
            for (ServerPlayer p : who) from = Math.max(from, since.computeIfAbsent(p.getUUID(), k -> now));
            if (from != ARRIVED) step(loader, level, pad, to, root, who, now - from);
        });
    }

    /** Lights the glass from two opposite corners round to the next ones. Call every tick. */
    void glow(ServerLevel level, Pad pad) {
        long gone = level.getGameTime() - glowsFrom;
        if (glowsFrom == NEVER || gone < 0 || gone > SWEEP) return;
        List<BlockPos> ring = pad.ring();
        int half = ring.size() / 2;
        for (int i = 0; i < ring.size(); i++) if (i % half * SWEEP < (gone + 1) * half) JumpGlass.light(level, ring.get(i));
    }

    private void step(WorldLoader loader, ServerLevel level, Pad pad, GlobalPos to, Entity root, List<ServerPlayer> who, long waited) {
        ServerLevel there = level.getServer().getLevel(to.dimension());
        String near = to.dimension().equals(Pockets.LEVEL) ? "jump_in_world" : there == null ? "jump_gone"
                : Links.outOfReach(GlobalPos.of(level.dimension(), loader.getBlockPos()), to) != null ? "jump_too_far" : may(loader, who) ? null : "jump_no_right";
        if (near != null) { refuse(loader, who, near); return; }
        // Asked for again and again, because the wait may be longer than such a ticket lasts.
        there.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(to.pos()), 3, to.pos());
        long left = Pockets.JUMP_WAIT.get() - waited;
        if (left > 0) glowsFrom = Math.min(glowsFrom, level.getGameTime() + left - SWEEP);
        if (left > 0 || !loaded(there, to.pos())) {
            for (ServerPlayer p : who) p.displayClientMessage(Text.of("jump.wait", Math.max(1, (left + 19) / 20)), true);
            return;
        }
        // Looking for a free place takes a while on a full pad, so it is not done again at once.
        if (-left % WorldLoader.LOOK_EVERY < EVERY) jump(loader, level, pad, there, to.pos(), root, who);
    }
    private static boolean may(WorldLoader loader, List<ServerPlayer> who) { return who.stream().allMatch(p -> loader.allows(p, Right.VIEW)); }
    private void refuse(WorldLoader loader, List<ServerPlayer> who, String key) {
        why = key;
        loader.refuse(key, null);
        for (ServerPlayer p : who) p.displayClientMessage(Text.of("loader." + key), true);
    }
    /** Whether the loader there and all its pad could cover are loaded. */
    private static boolean loaded(ServerLevel level, BlockPos at) {
        for (int x = SectionPos.blockToSectionCoord(at.getX() - REACH); x <= SectionPos.blockToSectionCoord(at.getX() + REACH); x++) {
            for (int z = SectionPos.blockToSectionCoord(at.getZ() - REACH); z <= SectionPos.blockToSectionCoord(at.getZ() + REACH); z++) if (level.getChunkSource().getChunkNow(x, z) == null) return false;
        }
        return true;
    }

    private void jump(WorldLoader loader, ServerLevel level, Pad pad, ServerLevel there, BlockPos to, Entity root, List<ServerPlayer> who) {
        if (!(there.getBlockEntity(to) instanceof WorldLoader far)) { refuse(loader, who, "jump_gone"); return; }
        Pad farPad = Pad.find(there, to).pad();
        Vec3 at = farPad == null ? null : place(there, farPad, root.position().subtract(Vec3.atLowerCornerOf(pad.low())), root);
        String problem = !may(far, who) ? "jump_no_right" : !far.on() ? "jump_far_off" : !far.disk().isEmpty() && !far.disk().is(Pockets.JUMP_DISK.get()) ? "jump_far_busy"
                : farPad == null ? "jump_gone" : at == null ? "jump_no_room" : loader.energy().stored() < fe(loader) ? "no_energy" : null;
        if (problem != null) { refuse(loader, who, problem); return; }
        for (ServerPlayer p : who) far.jump.arrived(p.getUUID());
        Vec3 left = root.position();
        Entity moved = root.changeDimension(new DimensionTransition(there, at, Vec3.ZERO, root.getYRot(), root.getXRot(), Entity::resetFallDistance));
        if (moved == null) {
            // Another mod said no.
            for (ServerPlayer p : who) far.jump.since.remove(p.getUUID());
            return;
        }
        loader.energy().extract(fe(loader), true);
        why = null;
        sparks(level, left);
        sparks(there, at);
        for (BlockPos glass : farPad.ring()) JumpGlass.light(there, glass);
        Sounds.play(level, loader.getBlockPos(), Sounds.QUANTUM_LINK);
        Sounds.play(there, to, Sounds.QUANTUM_LINK);
    }

    /** Where somebody has just gone or come. */
    public static void sparks(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 50, .3, .8, .3, .12);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 260, .35, .9, .35, .16);
    }

    private record Cell(int x, int y, int z) {}
    /** Where somebody comes out who stood at {@code from}, counted from the corner of the first pad: the same place, or the nearest free one. */
    private static @Nullable Vec3 place(ServerLevel level, Pad pad, Vec3 from, Entity root) {
        AABB all = root.getBoundingBox();
        for (Entity e : root.getIndirectPassengers()) all = all.minmax(e.getBoundingBox());
        AABB size = all.move(root.position().scale(-1));
        int x = Mth.floor(from.x), z = Mth.floor(from.z);
        int x0 = Math.min(x, pad.width() - 1), z0 = Math.min(z, pad.depth() - 1);
        List<Cell> cells = new ArrayList<>();
        for (int y = 0; y < HIGH; y++) for (int cx = 0; cx < pad.width(); cx++) for (int cz = 0; cz < pad.depth(); cz++) cells.add(new Cell(cx, y, cz));
        // Among places as near as each other the lowest comes first, so a block is stepped round and not climbed.
        cells.sort(Comparator.comparingInt(c -> (c.x - x0) * (c.x - x0) + c.y * c.y + (c.z - z0) * (c.z - z0)));
        Set<Cell> wet = new HashSet<>();
        for (Cell c : cells) {
            Cell ground = new Cell(c.x, 0, c.z);
            if (wet.contains(ground)) continue;
            boolean same = c.x == x && c.z == z;
            Vec3 at = Vec3.atLowerCornerOf(pad.low()).add(same ? from.x : c.x + .5, c.y, same ? from.z : c.z + .5);
            AABB box = size.move(at);
            // Over a fluid they would fall into it.
            if (level.containsAnyLiquid(box)) wet.add(ground);
            else if (box.maxY <= (level.getMaxBuildHeight() - 1) + 1 && level.noCollision(null, box)) return at;
        }
        return null;
    }
}

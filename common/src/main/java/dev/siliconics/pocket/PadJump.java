package dev.siliconics.pocket;

import dev.siliconics.Text;
import dev.siliconics.core.security.Right;
import dev.siliconics.far.Links;
import dev.siliconics.mc.DimensionTransition;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.ParticleTypes;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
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
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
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
    WorldLoader.Status look(WorldLoader loader, WorldServer level, Pad pad) {
        BlockPos gap = Pockets.JUMP_NEEDS_GLASS.get() ? pad.unglazed(level, loader.getPos()) : null;
        if (gap != null) { loader.refuse("jump_no_glass", gap); return WorldLoader.Status.PAD; }
        if (!loader.borrow(Pockets.JUMP_QUBITS.get())) return WorldLoader.Status.NO_QUBITS;
        if (why != null) loader.refuse(why, null);
        return loader.energy().stored() < fe(loader) ? WorldLoader.Status.CHARGING : WorldLoader.Status.READY;
    }
    private static long fe(WorldLoader loader) { return loader.upgrades().cost(Pockets.JUMP_FE.get()); }

    void arrived(UUID who) { since.put(who, ARRIVED); }

    /** Every {@link #EVERY} ticks while the loader is ready, with the pad that was found at the last look. */
    void tick(WorldLoader loader, WorldServer level, Pad pad, GlobalPos to) {
        long now = level.getTotalWorldTime();
        glowsFrom = NEVER;
        // Those who ride together jump together.
        Map<Entity, List<EntityPlayerMP>> groups = new LinkedHashMap<>();
        Set<UUID> here = new HashSet<>();
        for (EntityPlayerMP p : Players.in(level)) {
            Entity root = p.getLowestRidingEntity();
            BlockPos in = Entities.blockPosition(root).subtract(pad.low());
            if (!p.isEntityAlive() || p.isSpectator() || in.getX() < 0 || in.getY() < 0 || in.getZ() < 0 || in.getX() >= pad.width() || in.getY() >= STANDS || in.getZ() >= pad.depth()) continue;
            groups.computeIfAbsent(root, k -> new ArrayList<>()).add(p);
            here.add(p.getUniqueID());
        }
        since.keySet().retainAll(here);
        if (groups.isEmpty()) why = null;
        groups.forEach((root, who) -> {
            long from = 0;
            for (EntityPlayerMP p : who) from = Math.max(from, since.computeIfAbsent(p.getUniqueID(), k -> now));
            if (from != ARRIVED) step(loader, level, pad, to, root, who, now - from);
        });
    }

    /** Lights the glass from two opposite corners round to the next ones. Call every tick. */
    void glow(WorldServer level, Pad pad) {
        long gone = level.getTotalWorldTime() - glowsFrom;
        if (glowsFrom == NEVER || gone < 0 || gone > SWEEP) return;
        List<BlockPos> ring = pad.ring();
        int half = ring.size() / 2;
        for (int i = 0; i < ring.size(); i++) if (i % half * SWEEP < (gone + 1) * half) JumpGlass.light(level, ring.get(i));
    }

    private void step(WorldLoader loader, WorldServer level, Pad pad, GlobalPos to, Entity root, List<EntityPlayerMP> who, long waited) {
        WorldServer there = Servers.getLevel(level.getMinecraftServer(), to.dimension());
        String near = to.dimension().equals(Pockets.LEVEL) ? "jump_in_world" : there == null ? "jump_gone"
                : Links.outOfReach(GlobalPos.of(Levels.dimension(level), loader.getPos()), to) != null ? "jump_too_far" : may(loader, who) ? null : "jump_no_right";
        if (near != null) { refuse(loader, who, near); return; }
        // A few chunks at a time, so that the wait before a jump is not felt by the whole server.
        if (there != null) Levels.fetch(there, to.pos(), REACH);
        long left = Pockets.JUMP_WAIT.get() - waited;
        if (left > 0) glowsFrom = Math.min(glowsFrom, level.getTotalWorldTime() + left - SWEEP);
        if (left > 0 || !loaded(there, to.pos())) {
            for (EntityPlayerMP p : who) Players.displayClientMessage(p, Text.of("jump.wait", Math.max(1, (left + 19) / 20)), true);
            return;
        }
        // Looking for a free place takes a while on a full pad, so it is not done again at once.
        if (-left % WorldLoader.LOOK_EVERY < EVERY) jump(loader, level, pad, there, to.pos(), root, who);
    }
    private static boolean may(WorldLoader loader, List<EntityPlayerMP> who) { return who.stream().allMatch(p -> loader.allows(p, Right.VIEW)); }
    private void refuse(WorldLoader loader, List<EntityPlayerMP> who, String key) {
        why = key;
        loader.refuse(key, null);
        for (EntityPlayerMP p : who) Players.displayClientMessage(p, Text.of("loader." + key), true);
    }
    /** Whether the loader there and all its pad could cover are loaded. */
    private static boolean loaded(WorldServer level, BlockPos at) {
        for (int x = Positions.blockToSectionCoord(at.getX() - REACH); x <= Positions.blockToSectionCoord(at.getX() + REACH); x++) {
            for (int z = Positions.blockToSectionCoord(at.getZ() - REACH); z <= Positions.blockToSectionCoord(at.getZ() + REACH); z++) if (Levels.getChunkNow(level, x, z) == null) return false;
        }
        return true;
    }

    private void jump(WorldLoader loader, WorldServer level, Pad pad, WorldServer there, BlockPos to, Entity root, List<EntityPlayerMP> who) {
        if (!(there.getTileEntity(to) instanceof WorldLoader far)) { refuse(loader, who, "jump_gone"); return; }
        Pad farPad = Pad.find(there, to).pad();
        Vec3d at = farPad == null ? null : place(there, farPad, Entities.position(root).subtract(Positions.atLowerCornerOf(pad.low())), root);
        String problem = !may(far, who) ? "jump_no_right" : !far.on() ? "jump_far_off" : !far.disk().isEmpty() && !Stacks.is(far.disk(), Pockets.JUMP_DISK.get()) ? "jump_far_busy"
                : farPad == null ? "jump_gone" : at == null ? "jump_no_room" : loader.energy().stored() < fe(loader) ? "no_energy" : null;
        if (problem != null) { refuse(loader, who, problem); return; }
        for (EntityPlayerMP p : who) far.jump.arrived(p.getUniqueID());
        Vec3d left = Entities.position(root);
        Entity moved = Entities.changeDimension(root, new DimensionTransition(there, at, Vec3d.ZERO, root.rotationYaw, root.rotationPitch, Entities::resetFallDistance));
        if (moved == null) {
            // Another mod said no.
            for (EntityPlayerMP p : who) far.jump.since.remove(p.getUniqueID());
            return;
        }
        loader.energy().extract(fe(loader), true);
        why = null;
        sparks(level, left);
        sparks(there, at);
        for (BlockPos glass : farPad.ring()) JumpGlass.light(there, glass);
        Sounds.play(level, loader.getPos(), Sounds.QUANTUM_LINK);
        Sounds.play(there, to, Sounds.QUANTUM_LINK);
    }

    /** Where somebody has just gone or come. */
    public static void sparks(WorldServer level, Vec3d at) {
        Levels.sendParticles(level, ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 50, .3, .8, .3, .12);
        Levels.sendParticles(level, ParticleTypes.REVERSE_PORTAL, at.x, at.y + 1, at.z, 260, .35, .9, .35, .16);
    }

    private record Cell(int x, int y, int z) {}
    /** Where somebody comes out who stood at {@code from}, counted from the corner of the first pad: the same place, or the nearest free one. */
    private static @Nullable Vec3d place(WorldServer level, Pad pad, Vec3d from, Entity root) {
        AxisAlignedBB all = root.getEntityBoundingBox();
        for (Entity e : Entities.getIndirectPassengers(root)) all = all.union(e.getEntityBoundingBox());
        AxisAlignedBB size = all.offset(Entities.position(root).scale(-1));
        int x = MathHelper.floor(from.x), z = MathHelper.floor(from.z);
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
            Vec3d at = Positions.atLowerCornerOf(pad.low()).add(same ? from.x : c.x + .5, c.y, same ? from.z : c.z + .5);
            AxisAlignedBB box = size.offset(at);
            // Over a fluid they would fall into it.
            if (level.containsAnyLiquid(box)) wet.add(ground);
            else if (box.maxY <= (Levels.getMaxBuildHeight(level) - 1) + 1 && Levels.noCollision(level, null, box)) return at;
        }
        return null;
    }
}

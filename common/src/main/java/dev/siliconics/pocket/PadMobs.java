package dev.siliconics.pocket;

import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Makes mobs of one kind on a pad. Each loader has its own, which remembers the mobs it made so that they never pile up. */
final class PadMobs {
    /** After loading, mobs in the chunks round it get this many ticks to appear before they count as gone. */
    private static final int GRACE = 100;

    private final Set<UUID> made = new LinkedHashSet<>();
    private long last, settled = -1;
    private @Nullable EntityType<?> asked;
    private double health;

    /** Call at every look with a whole pad. */
    WorldLoader.Status run(WorldLoader loader, ServerLevel level, Pad pad, EntityType<?> kind) {
        if (!level.getGameRules().get(GameRules.SPAWNER_BLOCKS_WORK)) return WorldLoader.Status.SWITCHED_OFF;
        if (kind.builtInRegistryHolder().is(Pockets.NOT_ON_PAD)) return WorldLoader.Status.NO_MOB;
        if (level.getDifficulty() == Difficulty.PEACEFUL && !kind.isAllowedInPeaceful()) return WorldLoader.Status.PEACEFUL;
        int qubits = Disks.qubits(loader.disk());
        if (count(qubits) == 0 || !loader.borrow(qubits)) return WorldLoader.Status.NO_QUBITS;
        long now = level.getGameTime();
        if (settled < 0) settled = now + GRACE;
        if (now >= settled) made.removeIf(id -> !(level.getEntity(id) instanceof Entity e) || !e.isAlive());
        int room = Pockets.MOST_MOBS.get() - made.size();
        if (room <= 0) return WorldLoader.Status.CROWDED;
        if (now - last < loader.upgrades().ticks(Pockets.PAD_SECONDS.get() * 20)) return WorldLoader.Status.COOLING;
        if (asked != kind) {
            // Its health is known only to a mob itself. This one never gets into the world.
            health = kind.create(level, EntitySpawnReason.SPAWNER) instanceof LivingEntity mob ? mob.getMaxHealth() : -1;
            asked = kind;
        }
        if (health < 0) return WorldLoader.Status.NO_MOB;
        long each = loader.upgrades().cost((long) Math.ceil(health * Pockets.MOB_FE.get()));
        int most = Math.min(count(qubits), room);
        if (each > 0) most = (int) Math.min(most, loader.energy().stored() / each);
        if (most <= 0) return WorldLoader.Status.CHARGING;
        if (!pad.mayBuild(level, loader.owner())) { loader.refuse("protected", pad.low()); return WorldLoader.Status.PAD; }
        List<BlockPos> places = places(level, pad, kind);
        if (places.isEmpty()) return WorldLoader.Status.NO_ROOM;
        boolean some = false;
        for (int i = 0; i < most; i++) {
            Entity mob = kind.spawn(level, places.get(level.getRandom().nextInt(places.size())), EntitySpawnReason.SPAWNER);
            // Another mod may have said no, and then it is not in the world.
            if (mob == null || level.getEntity(mob.getUUID()) != mob) continue;
            some = true;
            made.add(mob.getUUID());
            loader.energy().extract(each, true);
        }
        last = now;
        loader.setChanged();
        if (some) Sounds.play(level, loader.getBlockPos(), Sounds.QUANTUM_LINK);
        return WorldLoader.Status.COOLING;
    }
    /** Mobs in one round. */
    static int count(int qubits) { return qubits / Pockets.PAD_QUBITS_PER_MOB.get(); }

    private static List<BlockPos> places(ServerLevel level, Pad pad, EntityType<?> kind) {
        boolean swims = switch (kind.getCategory()) {
            case AXOLOTLS, UNDERGROUND_WATER_CREATURE, WATER_CREATURE, WATER_AMBIENT -> true;
            default -> false;
        };
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos at : Mover.box(pad.low(), pad.space(1))) {
            if (swims && !level.getFluidState(at).is(FluidTags.WATER)) continue;
            if (level.noCollision(kind.getSpawnAABB(Vec3.atBottomCenterOf(at)))) out.add(at.immutable());
        }
        return out;
    }

    void save(ValueOutput out) {
        out.putLong("mobs_last", last);
        out.store("mobs", UUIDUtil.CODEC.listOf(), List.copyOf(made));
    }
    void load(ValueInput in) {
        last = in.getLongOr("mobs_last", 0);
        made.clear();
        made.addAll(in.read("mobs", UUIDUtil.CODEC.listOf()).orElse(List.of()));
        settled = -1;
    }
}

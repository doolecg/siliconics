package dev.siliconics.client.sound;

import dev.siliconics.core.sound.Hums;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/** Plays the loops of the nearest humming blocks and their small sounds. It looks around a few times a second and lets the rest fade. */
final class HumManager {
    private static final int LOOK_EVERY = 5;
    /** More of one loop than this only adds up to noise, as beside a row of servers. */
    private static final int SAME_LOOP = 2;

    private record Key(BlockPos pos, Sounds.Cue cue) {}
    private record Voice(float volume, float pitch) {}

    private static final Map<Key, HumLoop> PLAYING = new HashMap<>();
    /** The age at which each heard block makes its next small sound. */
    private static final Map<Key, Integer> DUE = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static ClientLevel heardIn;
    private static int age;

    private HumManager() {}

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != heardIn) {
            stopAll(mc);
            heardIn = mc.level;
        }
        if (mc.level == null || mc.player == null || mc.isPaused() || ++age % LOOK_EVERY != 0) return;

        // A loop that the game stopped, such as after the sound device changed, is forgotten and may start again.
        PLAYING.values().removeIf(loop -> loop.isStopped() || !mc.getSoundManager().isActive(loop));

        Map<Key, Voice> voices = new HashMap<>();
        List<Hums.Wish<Key>> wishes = around(mc.level, mc.player.getEyePosition(), voices);
        List<Key> nearest = Hums.nearest(wishes, Sounds.LOOPS.get(), Key::cue, SAME_LOOP);
        Set<Key> wanted = new HashSet<>(nearest);

        PLAYING.forEach((key, loop) -> { if (!wanted.contains(key)) loop.fadeOut(); });
        for (Key key : nearest) {
            Voice voice = voices.get(key);
            HumLoop loop = PLAYING.get(key);
            if (loop != null) loop.aim(voice.volume, voice.pitch);
            // Loops that still fade out count, so there are never more than the setting allows.
            else if (PLAYING.size() < Sounds.LOOPS.get() && PLAYING.keySet().stream().filter(k -> k.cue == key.cue).count() < SAME_LOOP) {
                loop = new HumLoop(key.cue, key.pos, voice.volume, voice.pitch);
                mc.getSoundManager().play(loop);
                PLAYING.put(key, loop);
            }
        }
        details(nearest, wanted);
    }

    /** A block that comes into hearing waits a random time first, so that no two are ever in step. */
    private static void details(List<Key> heard, Set<Key> wanted) {
        DUE.keySet().retainAll(wanted);
        for (Key key : heard) {
            Sounds.Cue detail = Sounds.detail(key.cue);
            if (detail == null) continue;
            Integer due = DUE.get(key);
            if (due != null && age < due) continue;
            if (due != null) SoundClient.play(detail, key.pos, 0.9f + 0.2f * RANDOM.nextFloat());
            DUE.put(key, age + Hums.gap(RANDOM.nextDouble()));
        }
    }

    private static List<Hums.Wish<Key>> around(ClientLevel level, Vec3 ear, Map<Key, Voice> voices) {
        List<Hums.Wish<Key>> wishes = new ArrayList<>();
        int reach = Sounds.all().stream().mapToInt(Sounds.Cue::range).max().orElse(0);
        BlockPos at = BlockPos.containing(ear);
        for (int x = (at.getX() - reach) >> 4; x <= (at.getX() + reach) >> 4; x++) {
            for (int z = (at.getZ() - reach) >> 4; z <= (at.getZ() + reach) >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof Audible audible) || be.isRemoved()) continue;
                    BlockPos pos = be.getBlockPos();
                    double distance = Math.sqrt(Vec3.atCenterOf(pos).distanceToSqr(ear));
                    if (distance > reach) continue;
                    audible.hum((cue, load) -> {
                        float volume = (float) (Hums.volume(load) * Sounds.volume(cue.volume()));
                        if (volume <= 0) return;
                        Key key = new Key(pos, cue);
                        long seed = pos.asLong();
                        voices.put(key, new Voice(volume * Hums.swell(seed, age), Hums.pitch(load) * Hums.wobble(seed, age)));
                        wishes.add(new Hums.Wish<>(key, distance, cue.range()));
                    });
                }
            }
        }
        return wishes;
    }

    private static void stopAll(Minecraft mc) {
        PLAYING.values().forEach(mc.getSoundManager()::stop);
        PLAYING.clear();
        DUE.clear();
    }
}

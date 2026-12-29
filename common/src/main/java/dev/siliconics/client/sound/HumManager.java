package dev.siliconics.client.sound;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RandomSource;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.Chunk;

/** Plays each hum that is within hearing once, at the nearest block that makes it, with its small sounds. It looks around a few times a second. */
final class HumManager {
    private static final int LOOK_EVERY = 5;

    private record Key(BlockPos pos, Sounds.Cue cue) {}
    private record Voice(float volume, float pitch) {}

    private static final Map<Sounds.Cue, HumLoop> PLAYING = new HashMap<>();
    /** The age at which each hum is next joined by a small sound. */
    private static final Map<Sounds.Cue, Integer> DUE = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static WorldClient heardIn;
    private static int age;

    private HumManager() {}

    static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world != heardIn) {
            stopAll(mc);
            heardIn = mc.world;
        }
        if (mc.world == null || mc.player == null || mc.isGamePaused() || ++age % LOOK_EVERY != 0) return;

        // A loop that the game stopped, such as after the sound device changed, is forgotten and may start again.
        PLAYING.values().removeIf(loop -> loop.isStopped() || !mc.getSoundHandler().isSoundPlaying(loop));

        Map<Key, Voice> voices = new HashMap<>();
        List<Hums.Wish<Key>> wishes = around(mc.world, Entities.getEyePosition(mc.player), voices);
        List<Key> nearest = Hums.nearest(wishes, Sounds.LOOPS.get(), Key::cue);
        Set<Sounds.Cue> wanted = nearest.stream().map(Key::cue).collect(Collectors.toSet());

        PLAYING.forEach((cue, loop) -> { if (!wanted.contains(cue)) loop.fadeOut(); });
        for (Key key : nearest) {
            Voice voice = voices.get(key);
            HumLoop loop = PLAYING.get(key.cue);
            if (loop != null) loop.aim(key.pos, voice.volume, voice.pitch);
            // Loops that still fade out count, so there are never more than the setting allows.
            else if (PLAYING.size() < Sounds.LOOPS.get()) {
                loop = new HumLoop(key.cue, key.pos, voice.volume, voice.pitch);
                mc.getSoundHandler().playSound(loop);
                PLAYING.put(key.cue, loop);
            }
        }
        details(nearest, wanted);
    }

    /** A hum that comes into hearing waits a random time first, so that no two are ever in step. */
    private static void details(List<Key> heard, Set<Sounds.Cue> wanted) {
        DUE.keySet().retainAll(wanted);
        for (Key key : heard) {
            Sounds.Cue detail = Sounds.detail(key.cue);
            if (detail == null) continue;
            Integer due = DUE.get(key.cue);
            if (due != null && age < due) continue;
            if (due != null) SoundClient.play(detail, key.pos, 0.9f + 0.2f * RANDOM.nextFloat());
            DUE.put(key.cue, age + Hums.gap(RANDOM.nextDouble()));
        }
    }

    private static List<Hums.Wish<Key>> around(WorldClient level, Vec3d ear, Map<Key, Voice> voices) {
        List<Hums.Wish<Key>> wishes = new ArrayList<>();
        int reach = Sounds.all().stream().mapToInt(Sounds.Cue::range).max().orElse(0);
        BlockPos at = Positions.containing(ear);
        for (int x = (at.getX() - reach) >> 4; x <= (at.getX() + reach) >> 4; x++) {
            for (int z = (at.getZ() - reach) >> 4; z <= (at.getZ() + reach) >> 4; z++) {
                Chunk chunk = level.getChunkProvider().getLoadedChunk(x, z);
                if (chunk == null) continue;
                for (TileEntity be : List.copyOf(chunk.getTileEntityMap().values())) {
                    if (!(be instanceof Audible audible) || be.isInvalid() || be instanceof MachineEntity m && m.muted()) continue;
                    BlockPos pos = be.getPos();
                    double distance = Math.sqrt(Positions.atCenterOf(pos).squareDistanceTo(ear));
                    if (distance > reach) continue;
                    audible.hum((cue, load) -> {
                        float volume = (float) (Hums.volume(load) * Sounds.volume(cue.volume()));
                        if (volume <= 0) return;
                        Key key = new Key(pos, cue);
                        // The drift belongs to the hum, so that it does not jump when another block comes nearer.
                        long seed = cue.name().hashCode();
                        voices.put(key, new Voice(volume * Hums.swell(seed, age), (Sounds.steady(cue) ? 1 : Hums.pitch(load)) * Hums.wobble(seed, age)));
                        wishes.add(new Hums.Wish<>(key, distance, cue.range()));
                    });
                }
            }
        }
        return wishes;
    }

    private static void stopAll(Minecraft mc) {
        PLAYING.values().forEach(mc.getSoundHandler()::stopSound);
        PLAYING.clear();
        DUE.clear();
    }
}

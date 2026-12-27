package dev.siliconics.client.sound;

import dev.siliconics.Packets;
import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Text;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.guide.GuideClient;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** The client side of {@link Sounds}: plays what the server starts, the loops and the clicks of our screens. */
public final class SoundClient {
    private static final KeyMapping SILENCE = new KeyMapping("key.siliconics.silence", InputConstants.UNKNOWN.getValue(), GuideClient.CATEGORY);

    /** A one-shot sound at a block: one that plays, or one that is asked for and has no {@code sound} yet. */
    private record Shot(Sounds.Cue cue, BlockPos pos, float pitch, int due, SoundInstance sound) {}
    private static final List<Shot> PLAYING = new ArrayList<>(), ASKED = new ArrayList<>();
    private static int age;

    private SoundClient() {}

    public static void init() {
        ClientReg.KEYS.add(SILENCE);
        ClientReg.TICK.add(SoundClient::tick);
        ClientReg.TICK.add(HumManager::tick);
        Packets.onClient("sound", buf -> {
            Sounds.Cue cue = Sounds.byName(buf.readUtf());
            BlockPos pos = buf.readBlockPos();
            if (cue != null) play(cue, pos, 1);
        });
    }

    /** Turns every sound of the mod off or on again, for this player. */
    public static void silence() { Sounds.SILENT.set(!Sounds.SILENT.get()); }

    /** Asks for a sound at a block. It starts with the next tick, so that of many blocks that ask at once only the nearest is heard. */
    static void play(Sounds.Cue cue, BlockPos pos, float pitch) { ASKED.add(new Shot(cue, pos, pitch, age + cue.delay(), null)); }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            PLAYING.clear();
            ASKED.clear();
            return;
        }
        while (SILENCE.consumeClick()) {
            silence();
            mc.player.displayClientMessage(Text.of(Sounds.SILENT.get() ? "sound.off" : "sound.on"), true);
        }
        if (mc.isPaused()) return;
        age++;
        PLAYING.removeIf(s -> !mc.getSoundManager().isActive(s.sound));
        List<Shot> due = ASKED.stream().filter(s -> s.due <= age).toList();
        if (due.isEmpty()) return;
        ASKED.removeAll(due);
        // What plays comes first, so it goes on unless a block nearer than its own makes the same sound.
        List<Hums.Wish<Shot>> wishes = new ArrayList<>();
        for (List<Shot> shots : List.of(PLAYING, due)) {
            for (Shot s : shots) wishes.add(new Hums.Wish<>(s, Math.sqrt(Vec3.atCenterOf(s.pos).distanceToSqr(mc.player.getEyePosition())), s.cue.range()));
        }
        for (Shot s : Hums.nearest(wishes, wishes.size(), Shot::cue)) if (s.sound == null) start(mc, s);
    }

    private static void start(Minecraft mc, Shot shot) {
        float volume = (float) Sounds.volume(shot.cue.volume());
        if (volume <= 0 || !mc.level.isLoaded(shot.pos)) return;
        PLAYING.removeIf(s -> {
            if (s.cue == shot.cue) mc.getSoundManager().stop(s.sound);
            return s.cue == shot.cue;
        });
        var sound = new SimpleSoundInstance(shot.cue.event().get(), SoundSource.BLOCKS, volume, shot.pitch, SoundInstance.createUnseededRandom(), shot.pos);
        mc.getSoundManager().play(sound);
        PLAYING.add(new Shot(shot.cue, shot.pos, shot.pitch, shot.due, sound));
    }

    /** The key press of a button in one of our screens. It comes from the screen, not from a place in the world. */
    public static void type() {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu instanceof SyncedMenu menu && menu.muted()) return;
        float volume = (float) Sounds.volume(Sounds.Volume.INTERFACE);
        if (volume <= 0) return;
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(Sounds.TYPE.event().get().getLocation(), SoundSource.BLOCKS, volume, 1,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }
}

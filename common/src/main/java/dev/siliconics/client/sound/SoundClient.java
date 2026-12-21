package dev.siliconics.client.sound;

import dev.siliconics.Packets;
import dev.siliconics.client.ClientReg;
import dev.siliconics.sound.Sounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

/** The client side of {@link Sounds}: plays what the server starts, the loops and the clicks of our screens. */
public final class SoundClient {
    private SoundClient() {}

    public static void init() {
        ClientReg.TICK.add(HumManager::tick);
        Packets.onClient("sound", buf -> {
            Sounds.Cue cue = Sounds.byName(buf.readUtf());
            BlockPos pos = buf.readBlockPos();
            if (cue != null) play(cue, pos, 1);
        });
    }

    static void play(Sounds.Cue cue, BlockPos pos, float pitch) {
        Minecraft mc = Minecraft.getInstance();
        float volume = (float) Sounds.volume(cue.volume());
        if (mc.level == null || volume <= 0 || !mc.level.isLoaded(pos)) return;
        var sound = new SimpleSoundInstance(cue.event().get(), SoundSource.BLOCKS, volume, pitch, SoundInstance.createUnseededRandom(), pos);
        if (cue.delay() > 0) mc.getSoundManager().playDelayed(sound, cue.delay());
        else mc.getSoundManager().play(sound);
    }

    /** The key press of a button in one of our screens. It comes from the screen, not from a place in the world. */
    public static void type() {
        float volume = (float) Sounds.volume(Sounds.Volume.INTERFACE);
        if (volume <= 0) return;
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(Sounds.TYPE.event().get().getLocation(), SoundSource.BLOCKS, volume, 1,
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }
}

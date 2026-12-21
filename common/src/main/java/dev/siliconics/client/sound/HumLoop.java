package dev.siliconics.client.sound;

import dev.siliconics.core.sound.Hums;
import dev.siliconics.sound.Sounds;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

/** One block's loop. It fades towards what {@link HumManager} last asked for, and ends once it has faded out. */
final class HumLoop extends AbstractTickableSoundInstance {
    /** Volume and pitch gained or lost each tick, so a full fade takes a second. */
    private static final float FADE = 0.05f, SLIDE = 0.01f;

    private float wantedVolume, wantedPitch;

    HumLoop(Sounds.Cue cue, BlockPos pos, float volume, float pitch) {
        super(cue.event().get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.x = pos.getX() + 0.5;
        this.y = pos.getY() + 0.5;
        this.z = pos.getZ() + 0.5;
        this.looping = true;
        this.volume = 0;
        this.pitch = pitch;
        aim(volume, pitch);
    }

    void aim(float volume, float pitch) {
        wantedVolume = volume;
        wantedPitch = pitch;
    }

    void fadeOut() { wantedVolume = 0; }

    /** It starts silent and fades in, which the game would otherwise refuse to play. */
    @Override public boolean canStartSilent() { return true; }

    @Override public void tick() {
        volume = Hums.fade(volume, wantedVolume, FADE);
        pitch = Hums.fade(pitch, wantedPitch, SLIDE);
        if (volume <= 0 && wantedVolume <= 0) stop();
    }
}

package dev.siliconics.client.sound;

import dev.siliconics.core.sound.Hums;
import dev.siliconics.sound.Sounds;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

/**
 * One hum, however many blocks make it. It fades and slides towards what {@link HumManager} last asked for, so that walking from one
 * block to the next leaves no gap, and it ends once it has faded out.
 */
final class HumLoop extends AbstractTickableSoundInstance {
    /** Volume and pitch gained or lost each tick, so a full fade takes a second. */
    private static final float FADE = 0.05f, SLIDE = 0.01f;

    private float wantedVolume, wantedPitch;
    private double wantedX, wantedY, wantedZ;

    HumLoop(Sounds.Cue cue, BlockPos pos, float volume, float pitch) {
        super(cue.event().get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.looping = true;
        this.volume = 0;
        this.pitch = pitch;
        aim(pos, volume, pitch);
        this.x = wantedX;
        this.y = wantedY;
        this.z = wantedZ;
    }

    void aim(BlockPos pos, float volume, float pitch) {
        wantedX = pos.getX() + 0.5;
        wantedY = pos.getY() + 0.5;
        wantedZ = pos.getZ() + 0.5;
        wantedVolume = volume;
        wantedPitch = pitch;
    }

    void fadeOut() { wantedVolume = 0; }

    /** It starts silent and fades in, which the game would otherwise refuse to play. */
    @Override public boolean canStartSilent() { return true; }

    @Override public void tick() {
        volume = Hums.fade(volume, wantedVolume, FADE);
        pitch = Hums.fade(pitch, wantedPitch, SLIDE);
        x = Hums.glide(x, wantedX);
        y = Hums.glide(y, wantedY);
        z = Hums.glide(z, wantedZ);
        if (volume <= 0 && wantedVolume <= 0) stop();
    }
}

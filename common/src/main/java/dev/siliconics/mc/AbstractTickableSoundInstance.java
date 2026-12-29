package dev.siliconics.mc;

import net.minecraft.client.audio.ITickableSound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.util.SoundCategory;

/** A sound that changes while it plays. Fields and names are those of newer versions. */
public abstract class AbstractTickableSoundInstance extends PositionedSound implements ITickableSound {
    protected double x, y, z;
    protected boolean looping;
    private boolean stopped;
    protected AbstractTickableSoundInstance(net.minecraft.util.SoundEvent sound, SoundCategory category) { super(sound, category); }
    /** Called each tick by the game. */
    protected abstract void change();
    protected final void stop() { stopped = true; looping = false; }
    public final boolean isStopped() { return stopped; }
    @Override public final boolean isDonePlaying() { return stopped; }
    @Override public final void update() { change(); }
    @Override public final boolean canRepeat() { return looping; }
    @Override public final float getXPosF() { return (float) x; }
    @Override public final float getYPosF() { return (float) y; }
    @Override public final float getZPosF() { return (float) z; }
    /** The game refuses to start a sound that cannot be heard yet, so it is never quite silent. */
    @Override public float getVolume() { return Math.max(0.001f, super.getVolume()); }
}

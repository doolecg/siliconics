package dev.siliconics.mc;

import net.minecraft.util.EnumParticleTypes;

public enum ParticleTypes implements ParticleOptions {
    END_ROD(EnumParticleTypes.END_ROD), REVERSE_PORTAL(EnumParticleTypes.PORTAL), BARRIER(EnumParticleTypes.BARRIER);
    private final EnumParticleTypes vanilla;
    ParticleTypes(EnumParticleTypes vanilla) { this.vanilla = vanilla; }
    @Override public EnumParticleTypes vanilla() { return vanilla; }
}

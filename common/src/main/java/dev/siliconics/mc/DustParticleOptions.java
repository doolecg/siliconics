package dev.siliconics.mc;

import net.minecraft.util.EnumParticleTypes;
import org.joml.Vector3f;

/** Dust of one colour. Its size cannot be chosen on 1.12.2. */
public record DustParticleOptions(Vector3f colour, float size) implements ParticleOptions { @Override public EnumParticleTypes vanilla() { return EnumParticleTypes.REDSTONE; } }

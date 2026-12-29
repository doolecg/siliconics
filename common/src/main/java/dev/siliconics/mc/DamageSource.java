package dev.siliconics.mc;

/** Harm that no armour or totem stops. The words for it are {@code death.attack.<name>}. */
public final class DamageSource extends net.minecraft.util.DamageSource {
    public DamageSource(String name) { super(name); setDamageBypassesArmor(); setDamageAllowedInCreativeMode(); setDamageIsAbsolute(); }
}

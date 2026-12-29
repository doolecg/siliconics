package dev.siliconics.energy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.mc.GameCodecs;
import net.minecraft.util.IStringSerializable;

/**
 * What a player set for a whole power bank.
 *
 * @param in FE a tick it takes at most, or {@link #MOST}. {@code out} is the same for what it gives
 */
record BankSettings(long in, long out, When takes, When gives) {
    /** As much as the bank can, also after it has grown. */
    static final long MOST = -1;
    static final BankSettings DEFAULT = new BankSettings(MOST, MOST, When.ALWAYS, When.ALWAYS);

    /** What redstone has to say for energy to move. */
    public enum When implements IStringSerializable {
        ALWAYS, SIGNAL, NO_SIGNAL, NEVER;

        static final Codec<When> CODEC = GameCodecs.fromEnum(When::values);
        @Override public String getName() { return name().toLowerCase(java.util.Locale.ROOT); }
        boolean needsSignal() { return this == SIGNAL || this == NO_SIGNAL; }
        boolean allows(boolean signal) { return this == ALWAYS || this == (signal ? SIGNAL : NO_SIGNAL); }
        When next() { return values()[(ordinal() + 1) % values().length]; }
    }

    static final Codec<BankSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("in").forGetter(BankSettings::in), Codec.LONG.fieldOf("out").forGetter(BankSettings::out),
            When.CODEC.fieldOf("takes").forGetter(BankSettings::takes), When.CODEC.fieldOf("gives").forGetter(BankSettings::gives)).apply(i, BankSettings::new));

    static long limit(long set, long most) { return set < 0 ? most : Math.min(set, most); }
}

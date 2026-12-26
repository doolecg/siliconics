package dev.siliconics.terminal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Reg;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

/**
 * What a sample in a processing recipe means beyond its item. A {@code fluid} sample is shown as its bucket and stands for
 * {@code mb} thousandths of a bucket. A {@code kept} input, such as a programmed circuit or a mould, comes back after every
 * run. {@code options} are other items that will do in its place, by their ids.
 */
public record Ghost(String fluid, long mb, boolean kept, List<String> options) {
    public static final Ghost NONE = new Ghost("", 0, false, List.of());
    public static final Codec<Ghost> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("fluid", "").forGetter(Ghost::fluid),
            Codec.LONG.optionalFieldOf("mb", 0L).forGetter(Ghost::mb),
            Codec.BOOL.optionalFieldOf("kept", false).forGetter(Ghost::kept),
            Codec.STRING.listOf(0, 64).optionalFieldOf("options", List.of()).forGetter(Ghost::options)).apply(i, Ghost::new));
    public static final Reg.Entry<DataComponentType<Ghost>> TYPE = Reg.component("ghost", CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC));

    public Ghost {
        options = List.copyOf(options);
    }

    public static Ghost of(ItemStack stack) { return stack.getOrDefault(TYPE.get(), NONE); }
    public boolean isFluid() { return !fluid.isEmpty() && mb > 0; }
    public Ghost kept(boolean to) { return new Ghost(fluid, mb, to, options); }

    /** Marks a sample, or takes the mark off where there is nothing left to say. */
    public static void set(ItemStack stack, Ghost ghost) {
        if (ghost.equals(NONE)) stack.remove(TYPE.get());
        else stack.set(TYPE.get(), ghost);
    }

    static void register() {}
}

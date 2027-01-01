package dev.siliconics.terminal;

import dev.siliconics.core.Maths;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Reg;
import java.util.List;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

/**
 * What a sample means beyond its item. A {@code fluid} sample is drawn as that fluid and stands for {@code amount}
 * thousandths of a bucket; {@code data} is what the fluid carries, which only the picture uses. An item sample with an
 * {@code amount} stands for that many, which may be more than a stack holds, and 0 means the stack's own count.
 * With {@code chemical} the id names a chemical in place of a fluid.
 * A {@code kept} input, such as a programmed circuit or a mould, comes back after every run. {@code options} are other items
 * that will do in its place, by their ids.
 */
public record Ghost(String fluid, long amount, boolean kept, List<String> options, String data, boolean chemical) {
    /** The most that the wheel or the amount page gives a sample, in items or in thousandths of a bucket. */
    public static final long MOST = 1_000_000;
    public static final Ghost NONE = new Ghost("", 0, false, List.of(), "");
    public static final Codec<Ghost> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("fluid", "").forGetter(Ghost::fluid),
            // The key is older than amounts of items, so drafts that are saved already load as before.
            Codec.LONG.optionalFieldOf("mb", 0L).forGetter(Ghost::amount),
            Codec.BOOL.optionalFieldOf("kept", false).forGetter(Ghost::kept),
            net.minecraft.util.ExtraCodecs.validate(Codec.STRING.listOf(), l -> l.size() <= 64 ? com.mojang.serialization.DataResult.success(l)
                    : com.mojang.serialization.DataResult.error(() -> "Too many options: " + l.size())).optionalFieldOf("options", List.of()).forGetter(Ghost::options),
            Codec.STRING.optionalFieldOf("data", "").forGetter(Ghost::data),
            Codec.BOOL.optionalFieldOf("chemical", false).forGetter(Ghost::chemical)).apply(i, Ghost::new));
    public static final Reg.Entry<DataComponentType<Ghost>> TYPE = Reg.component("ghost", CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC));

    public Ghost {
        options = List.copyOf(options);
    }
    public Ghost(String fluid, long amount, boolean kept, List<String> options) { this(fluid, amount, kept, options, "", false); }
    public Ghost(String fluid, long amount, boolean kept, List<String> options, String data) { this(fluid, amount, kept, options, data, false); }
    public Ghost(String fluid, long amount, boolean kept, List<String> options, boolean chemical) { this(fluid, amount, kept, options, "", chemical); }

    public static Ghost of(ItemStack stack) { return stack.getOrDefault(TYPE.get(), NONE); }
    /** Whether it stands for a fluid or a chemical. */
    public boolean isFluid() { return !fluid.isEmpty() && amount > 0; }
    public Ghost kept(boolean to) { return new Ghost(fluid, amount, to, options, data, chemical); }
    private Ghost amount(long to) { return new Ghost(fluid, to, kept, options, data, chemical); }

    /** How many items, or thousandths of a bucket, a sample stands for. Everything that reads an amount asks here. */
    public static long amount(ItemStack sample) {
        long amount = of(sample).amount;
        return amount > 0 ? amount : sample.getCount();
    }

    /** Gives a sample an amount, of at least one. A stack holds no more than the game lets it, so a larger number lies beside it. */
    public static void setAmount(ItemStack sample, long to) {
        Ghost ghost = of(sample);
        if (ghost.isFluid()) {
            set(sample, ghost.amount(Math.max(1, to)));
        } else {
            sample.setCount((int) Maths.clamp(to, 1, sample.getMaxStackSize()));
            set(sample, ghost.amount(to > sample.getCount() ? to : 0));
        }
    }

    /**
     * Where the wheel takes an amount: to the next whole step up or down, so that 1 and a step of 10 make 10. A notch is one
     * item or 100 thousandths of a bucket, and a big one ten times that.
     */
    public static long step(long from, int notches, boolean fluid, boolean big) {
        long step = (fluid ? 100 : 1) * (big ? 10 : 1), to = from;
        for (int i = 0; i < Math.abs(notches); i++) to = Maths.clamp((notches > 0 ? to / step + 1 : (to - 1) / step) * step, 1, MOST);
        return to;
    }

    /** Marks a sample, or takes the mark off where there is nothing left to say. */
    public static void set(ItemStack stack, Ghost ghost) {
        if (ghost.equals(NONE)) stack.remove(TYPE.get());
        else stack.set(TYPE.get(), ghost);
    }

    static void register() {}
}

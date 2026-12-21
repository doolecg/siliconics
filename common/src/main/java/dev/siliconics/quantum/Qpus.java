package dev.siliconics.quantum;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.computer.Part;
import dev.siliconics.core.quantum.Qpu;
import dev.siliconics.core.sim.PartSpec;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The condition of QPU items. The rated number of qubits comes from the part file of the item. */
public final class Qpus {
    private Qpus() {}

    /** What a used QPU carries: the qubits it has lost, and whether the last fault is still going on. */
    public record State(int lost, boolean faulted) {
        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 1_000_000).fieldOf("lost").forGetter(State::lost), Codec.BOOL.optionalFieldOf("faulted", false).forGetter(State::faulted)).apply(i, State::new));
        static final StreamCodec<ByteBuf, State> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, State::lost, ByteBufCodecs.BOOL, State::faulted, State::new);
    }

    /** The QPU an item is, or null if it is not one. */
    static @Nullable Qpu of(HolderLookup.@Nullable Provider registries, ItemStack stack) {
        if (!stack.is(Quantum.QPU.get())) return null;
        PartSpec part = Part.of(registries, stack);
        if (part == null) return null;
        State state = stack.get(Quantum.QPU_STATE.get());
        return state == null ? Qpu.fresh(part.qubits()) : new Qpu(part.qubits(), Math.max(0, part.qubits() - state.lost()), state.faulted());
    }

    static void write(ItemStack stack, Qpu qpu) {
        State state = new State(qpu.rated() - qpu.qubits(), qpu.faulted());
        if (state.lost() == 0 && !state.faulted()) stack.remove(Quantum.QPU_STATE.get());
        else stack.set(Quantum.QPU_STATE.get(), state);
    }

    /** Qubits this QPU has left, or 0 for anything else. */
    public static int qubits(HolderLookup.Provider registries, ItemStack stack) {
        Qpu qpu = of(registries, stack);
        return qpu == null ? 0 : qpu.qubits();
    }

    static boolean damaged(ItemStack stack) {
        State state = stack.get(Quantum.QPU_STATE.get());
        return stack.is(Quantum.QPU.get()) && state != null && state.lost() > 0;
    }

    /** Gives a damaged QPU all its qubits back. Returns false, and changes nothing, if there is nothing to repair. */
    public static boolean repair(ItemStack stack) {
        if (!damaged(stack)) return false;
        if (stack.get(Quantum.QPU_STATE.get()).faulted()) stack.set(Quantum.QPU_STATE.get(), new State(0, true));
        else stack.remove(Quantum.QPU_STATE.get());
        return true;
    }
}

package dev.siliconics.quantum;

import dev.siliconics.network.Network;
import dev.siliconics.pocket.Pockets;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Finds a quantum computer on a network that can lend qubits. */
public final class Lending {
    private Lending() {}

    private record Seats(List<Pockets.Seat> all) {}
    /** The quantum computers of a network. */
    public static List<Pockets.Seat> seats(Network n) { return n.memo(Seats.class, x -> new Seats(x.all(Pockets.Seat.class))).all; }

    /**
     * Takes qubits for a holder, who has to ask again within two seconds to keep them.
     *
     * @return the computer that lends them, or null if none has enough
     */
    public static Pockets.@Nullable Keeper lend(@Nullable Network n, Object holder, Component use, int qubits) {
        return n == null ? null : lend(seats(n).stream().map(Pockets.Seat::keeper).toList(), holder, use, qubits);
    }
    /** The same from one of these. */
    public static Pockets.@Nullable Keeper lend(List<Pockets.Keeper> from, Object holder, Component use, int qubits) {
        Pockets.Keeper had = null;
        for (Pockets.Keeper k : from) if (k.lendsTo(holder)) had = k;
        if (had != null && had.lend(holder, use, qubits)) return had;
        for (Pockets.Keeper k : from) if (k != had && k.lend(holder, use, qubits)) return k;
        return null;
    }
}

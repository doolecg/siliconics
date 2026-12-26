package dev.siliconics.core.net;

import java.util.List;
import dev.siliconics.core.CableType;

/** A cable run with length in blocks. */
public record Run(int id, PortRef a, PortRef b, CableType type, int length, List<Long> taps) {
    public Run { taps = List.copyOf(taps); }
}

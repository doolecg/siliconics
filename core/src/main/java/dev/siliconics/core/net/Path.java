package dev.siliconics.core.net;

import java.util.List;

/** A route with bottleneck speed in Gb. */
public record Path(List<Hop> hops, double gb) {
    public Path { hops = List.copyOf(hops); }
}

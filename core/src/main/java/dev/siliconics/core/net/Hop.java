package dev.siliconics.core.net;

import java.util.List;

/** A hop with its aggregate and individual link speeds in Gb. */
public record Hop(List<Integer> runs, double gb, long from, long to, List<Link> links) {
    public record Link(int id, boolean bridge, double gb) {}

    public Hop {
        runs = List.copyOf(runs);
        links = List.copyOf(links);
    }

    public Hop(List<Integer> runs, double gb, long from, long to) {
        this(runs, gb, from, to, runs.stream().map(id -> new Link(id, false, gb / runs.size())).toList());
    }
}

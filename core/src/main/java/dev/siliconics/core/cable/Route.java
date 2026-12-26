package dev.siliconics.core.cable;

import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import java.util.List;
import java.util.Objects;

/** An ordered run, with device plugs and intermediate taps in ends. */
public record Route(CableType type, List<Cell> cells, List<End> ends) {
    public Route {
        Objects.requireNonNull(type);
        cells = List.copyOf(cells);
        ends = List.copyOf(ends);
        if (cells.isEmpty()) throw new IllegalArgumentException("A route needs a cell");
        for (int i = 1; i < cells.size(); i++) {
            if (cells.get(i - 1).toward(cells.get(i)) == null) {
                throw new IllegalArgumentException("Consecutive route cells must touch");
            }
        }
    }
}

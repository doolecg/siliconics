package dev.siliconics.core.clean;

import dev.siliconics.core.Cell;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Looks for a clean room hanging below a controller: a box with the controller in the middle of its
 * ceiling, the rest of the ceiling inside the rim made of filters, and walls, floor and rim made of wall,
 * glass, door or filter blocks. Width (x), height and depth (z) are chosen independently.
 */
public sealed interface RoomCheck {

    /** A complete room, with outer sizes in blocks. */
    record Formed(int width, int height, int depth) implements RoomCheck { }

    /** The first thing wrong, in order of height, then z, then x, with the outer shell before the inside. */
    record Fault(Cell at, Reason reason) implements RoomCheck { }

    static RoomCheck of(Function<Cell, BlockRole> blocks, Cell controller) {
        return of(blocks, controller, CleanSettings.DEFAULT);
    }

    static RoomCheck of(Function<Cell, BlockRole> blocks, Cell controller, CleanSettings settings) {
        if (blocks.apply(controller) != BlockRole.CONTROLLER) return new Fault(controller, Reason.NO_CONTROLLER);
        Map<Cell, BlockRole> seen = new HashMap<>();
        Function<Cell, BlockRole> role = c -> seen.computeIfAbsent(c, blocks);

        // A broken room has no certain size, so the fault is reported against the size closest to complete.
        Box best = null;
        double bestShare = Double.MAX_VALUE;
        // Nothing beats a size without a fault, so the search ends at the first one.
        sizes:
        for (int w = settings.minSide(); w <= settings.maxSide(); w += 2) {
            for (int h = settings.minSide(); h <= settings.maxSide(); h += 2) {
                for (int d = settings.minSide(); d <= settings.maxSide(); d += 2) {
                    Box box = new Box(controller, w, h, d);
                    double share = box.shellFaultShare(role, bestShare);
                    if (share < bestShare) {
                        best = box;
                        bestShare = share;
                        if (share == 0) break sizes;
                    }
                }
            }
        }
        Fault fault = bestShare > 0 ? best.firstShellFault(role) : best.firstInsideFault(role);
        return fault != null ? fault : new Formed(best.width(), best.height(), best.depth());
    }
}

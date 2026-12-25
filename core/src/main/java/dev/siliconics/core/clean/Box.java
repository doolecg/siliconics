package dev.siliconics.core.clean;

import dev.siliconics.core.Cell;
import java.util.function.Function;

/** One candidate size for the room under a controller. */
record Box(Cell controller, int width, int height, int depth) {

    /** The part of the shell that is at fault. A size that cannot come under {@code beat} is given up early, with a share above it. */
    double shellFaultShare(Function<Cell, BlockRole> role, double beat) {
        int shell = width * height * depth - (width - 2) * (height - 2) * (depth - 2), faults = 0;
        for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) {
            // Inside a row only its two ends are on the shell.
            boolean whole = y == 0 || y == height - 1 || z == 0 || z == depth - 1;
            for (int x = 0; x < width; x += whole ? 1 : width - 1) {
                if (shellReason(role, x, y, z) != null && (double) ++faults / shell >= beat) return Double.MAX_VALUE;
            }
        }
        return (double) faults / shell;
    }

    RoomCheck.Fault firstShellFault(Function<Cell, BlockRole> role) {
        for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            Reason reason = onShell(x, y, z) ? shellReason(role, x, y, z) : null;
            if (reason != null) return new RoomCheck.Fault(at(x, y, z), reason);
        }
        return null;
    }

    RoomCheck.Fault firstInsideFault(Function<Cell, BlockRole> role) {
        for (int y = 1; y < height - 1; y++) for (int z = 1; z < depth - 1; z++) for (int x = 1; x < width - 1; x++) {
            Reason reason = switch (role.apply(at(x, y, z))) {
                case DIRTY -> Reason.DIRTY_BLOCK;
                case OTHER -> Reason.NOT_ALLOWED;
                case CONTROLLER -> Reason.EXTRA_CONTROLLER;
                default -> null;
            };
            if (reason != null) return new RoomCheck.Fault(at(x, y, z), reason);
        }
        return null;
    }

    private Reason shellReason(Function<Cell, BlockRole> role, int x, int y, int z) {
        Cell cell = at(x, y, z);
        if (cell.equals(controller)) return null;
        BlockRole found = role.apply(cell);
        boolean ceiling = y == height - 1 && x > 0 && x < width - 1 && z > 0 && z < depth - 1;
        if (ceiling) return found == BlockRole.FILTER ? null : Reason.MISSING_FILTER;
        return switch (found) {
            case WALL, GLASS, DOOR, FILTER -> null;
            case OPEN_DOOR -> Reason.OPEN_DOOR;
            case CONTROLLER -> Reason.EXTRA_CONTROLLER;
            default -> Reason.MISSING_SHELL;
        };
    }

    private boolean onShell(int x, int y, int z) {
        return x == 0 || y == 0 || z == 0 || x == width - 1 || y == height - 1 || z == depth - 1;
    }

    private Cell at(int x, int y, int z) {
        return new Cell(controller.x() - width / 2 + x, controller.y() - height + 1 + y,
                controller.z() - depth / 2 + z);
    }
}

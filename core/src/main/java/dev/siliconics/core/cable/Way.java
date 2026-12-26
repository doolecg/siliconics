package dev.siliconics.core.cable;

import dev.siliconics.core.Side;

/** The cable's exit through a face. Stop is the face part thickness in sixteenths of a block. */
public record Way(Side side, boolean plug, double stop) {}

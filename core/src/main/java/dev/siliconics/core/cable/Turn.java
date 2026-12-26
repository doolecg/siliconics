package dev.siliconics.core.cable;

/** Rotation in degrees around axis 0=x, 1=y or 2=z, with origin in sixteenths of a block. */
public record Turn(int axis, double degrees, double ox, double oy, double oz) {}

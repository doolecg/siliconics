package dev.siliconics.core.cable;

/** The model box, optional rotation and angled ends, material, run axis and conservative model bounds. */
public record Box(Aabb box, Turn turn, Slant slant, Look look, int axis, Aabb bounds) {}

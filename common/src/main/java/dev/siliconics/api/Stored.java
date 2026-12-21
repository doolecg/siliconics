package dev.siliconics.api;

/**
 * How much of one resource a network holds, as read at one moment. Stable.
 *
 * @param amount items, or thousandths of a bucket for fluids and gases
 */
public record Stored(Resource resource, long amount) {}

package dev.siliconics.core.sim;

/** What a machine can supply: CPU operations per tick, RAM in MB and power in watts. */
public record Capacity(double operations, double ramMb, double watts) { }

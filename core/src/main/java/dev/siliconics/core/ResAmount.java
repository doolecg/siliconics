package dev.siliconics.core;

public record ResAmount(ResKey key, long amount) {
    public ResAmount {
        if (amount < 0) throw new IllegalArgumentException("Negative amount of " + key + ": " + amount);
    }
}

package dev.siliconics.mc;

@FunctionalInterface
public interface StreamEncoder<B, T> { void encode(B buf, T value); }

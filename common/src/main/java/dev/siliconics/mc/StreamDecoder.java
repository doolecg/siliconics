package dev.siliconics.mc;

@FunctionalInterface
public interface StreamDecoder<B, T> { T decode(B buf); }

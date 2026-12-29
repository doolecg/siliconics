package dev.siliconics.test;

/** What a test expected and did not find. Steps that wait try again after one. */
public final class Failure extends RuntimeException {
    public Failure(String message) { super(message); }
}

package dev.siliconics.core.sim;

/**
 * The shortage that sets a machine's pace. {@code have} and {@code need} are in the part's own unit
 * (operations per tick, MB or watts); for cooling they are the temperature and the full-speed limit, in
 * degrees Celsius; for a missing computer both are zero. {@code speed} is the fraction it allows and
 * {@code suggestion} is a translation key.
 */
public record Advice(Part part, double have, double need, double speed, String suggestion) { }

package dev.siliconics.network;

import dev.siliconics.mc.Component;

/**
 * Something a player should look at.
 *
 * @param bad whether something has stopped, and not merely runs short
 */
public record Warning(boolean bad, Component text) {}

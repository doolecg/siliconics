package dev.siliconics.mc;

/** Something with a window. Block entities have a method getDisplayName of the game's own, so this one is asked through {@link #title()}. */
public interface MenuProvider extends MenuConstructor { Component title(); }

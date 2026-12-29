package dev.siliconics.mc;

public enum MobCategory { MONSTER, CREATURE, WATER_CREATURE; public boolean isFriendly() { return this != MONSTER; } }

package dev.siliconics.core.clean;

/** What a block means to a clean room. ALLOWED may stand inside; OTHER may not. */
public enum BlockRole { WALL, GLASS, DOOR, OPEN_DOOR, FILTER, CONTROLLER, AIR, DIRTY, ALLOWED, OTHER }

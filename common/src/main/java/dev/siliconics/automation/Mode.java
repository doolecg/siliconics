package dev.siliconics.automation;

/** What an item, fluid or power card does. A redstone card sends on import and gives out on export; a world card breaks, places, uses and watches. Access offers storage to the pipes of other mods. */
public enum Mode { IMPORT, EXPORT, STOCK, STORE, SENSE, USE, ACCESS }

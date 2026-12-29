package dev.siliconics.mc;

public record LevelResource(String path) { public static final LevelResource ROOT = new LevelResource("."), PLAYER_DATA_DIR = new LevelResource("playerdata"); }

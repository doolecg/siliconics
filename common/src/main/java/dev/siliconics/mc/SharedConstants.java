package dev.siliconics.mc;

/** The data version of the game, which goes with everything that is saved. */
public final class SharedConstants {
    private SharedConstants() {}
    public record DataVersion(int version) { public int getVersion() { return version; } }
    public record Game() { public DataVersion getDataVersion() { return new DataVersion(1343); } }
    public static Game getCurrentVersion() { return new Game(); }
}

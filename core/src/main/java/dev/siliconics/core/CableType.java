package dev.siliconics.core;

/** Cable kinds with their default figures. Radii come from the design models, in sixteenths of a block. */
public enum CableType {
    CAT5E("cat5e", 1.2, 1, 100, true),
    CAT6A("cat6a", 1.2, 10, 100, true),
    /** As fast as the optics at its ends: 100 Gb for the first ones, 800 Gb for the best. */
    FIBRE("fibre", 0.65, 800, 1_000, false),
    /** The thickest cable whose plugs, which are wider still, fit side by side on one machine. */
    POWER("power", 1.35, 0, 1_000, true),
    /** For energy stores and the quantum computer. Few machines have a socket wide enough, and only one fits a face. */
    HEAVY("heavy", 2.4, 0, 1_000, true);

    public final String id;
    public final double radius;
    /** Link speed in Gb. A power cable carries no data. */
    public final double gb;
    public final int maxLength;
    public final boolean carriesPower;

    CableType(String id, double radius, double gb, int maxLength, boolean carriesPower) {
        this.id = id; this.radius = radius; this.gb = gb; this.maxLength = maxLength; this.carriesPower = carriesPower;
    }

    public boolean carriesData() { return gb > 0; }
    public static CableType byId(String id) {
        for (CableType t : values()) if (t.id.equals(id)) return t;
        throw new IllegalArgumentException("Unknown cable type " + id);
    }
}

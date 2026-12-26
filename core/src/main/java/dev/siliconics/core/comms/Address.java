package dev.siliconics.core.comms;

/** Addresses such as 10.0.1.42, which people and scripts use for a device. */
public final class Address {
    private Address() {}

    public static String text(long number) { return "10." + (number >> 16 & 255) + "." + (number >> 8 & 255) + "." + (number & 255); }

    /** Whether a word is meant as an address, right or wrong. No contact can be called so. */
    public static boolean like(String word) { return word.matches("[\\d.]+"); }

    /** The number an address is made from, or -1 if it is none. */
    public static long number(String text) {
        if (!text.matches("10(\\.\\d{1,3}){3}")) return -1;
        String[] parts = text.split("\\.");
        long out = 0;
        for (int i = 1; i < 4; i++) {
            int part = Integer.parseInt(parts[i]);
            if (part > 255) return -1;
            out = out << 8 | part;
        }
        return out;
    }
}

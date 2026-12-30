package dev.siliconics;

import dev.siliconics.core.storage.Drive;
import java.util.Locale;
import net.minecraft.network.chat.Component;

/** Numbers as players read them. */
public final class Text {
    private static final String ENDLESS = "\u221e";

    private Text() {}

    /** 41,208 */
    public static String count(long n) { return String.format(Locale.UK, "%,d", n); }

    /** At most four characters, for a number drawn on a slot: 950, 9.5K, 41K, 1.2M. What a drive gives without end has no number. */
    public static String brief(long n) {
        if (n >= Drive.ENDLESS) return ENDLESS;
        if (n < 1_000) return Long.toString(n);
        double v = n;
        int unit = 0;
        while (v >= 1_000 && unit < 6) { v /= 1_000; unit++; }
        // Rounded down, so a slot never claims more than there is.
        return (v < 10 ? String.format(Locale.UK, "%.1f", Math.floor(v * 10) / 10) : Long.toString((long) v)) + "KMBTPE".charAt(unit - 1);
    }

    /** The same for a fluid, in whole buckets. */
    public static String buckets(long millibuckets) { return millibuckets >= Drive.ENDLESS ? ENDLESS : brief(millibuckets / 1_000); }

    /** A size in KB, as MB, GB, TB or PB. */
    public static String size(double kb) {
        if (kb < 1_000_000) return number(kb / 1_000) + " MB";
        if (kb < 1_000_000_000) return number(kb / 1_000_000) + " GB";
        return kb < 1e12 ? number(kb / 1_000_000_000) + " TB" : number(kb / 1e12) + " PB";
    }

    /** Up to one decimal place, and none when it is zero. */
    public static String number(double n) {
        double tenths = Math.round(n * 10) / 10.0;
        return tenths == Math.rint(tenths) ? count((long) tenths) : String.format(Locale.UK, "%,.1f", tenths);
    }

    public static String percent(double share) { return Math.round(share * 100) + "%"; }

    public static Component of(String key, Object... values) { return Component.translatable("siliconics." + key, values); }
}

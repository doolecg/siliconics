package dev.siliconics.mc;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** The logger of the mod. 1.12.2 has log4j only. */
public final class LogUtils {
    private LogUtils() {}
    public static Logger getLogger() { return LogManager.getLogger("siliconics"); }
}

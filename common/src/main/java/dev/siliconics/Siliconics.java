package dev.siliconics;

import dev.siliconics.mc.Ids;
import dev.siliconics.mc.LogUtils;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.Logger;

public final class Siliconics {
    public static final String ID = "siliconics";
    public static final Logger LOG = LogUtils.getLogger();

    private Siliconics() {}

    public static ResourceLocation id(String path) { return Ids.of(ID, path); }

    /** Called once by the loader before any registry opens. */
    public static void init() {
        Features.register();
    }
}

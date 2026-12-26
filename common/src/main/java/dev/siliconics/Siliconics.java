package dev.siliconics;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;

public final class Siliconics {
    public static final String ID = "siliconics";
    public static final Logger LOG = LogUtils.getLogger();

    private Siliconics() {}

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(ID, path); }

    /** Called once by the loader before any registry opens. */
    public static void init() {
        Features.register();
    }
}

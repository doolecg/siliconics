package dev.siliconics.forge;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Siliconics;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.common.ForgeConfigSpec;

/** Builds the config files from the options the features declared. */
final class ForgeConfig {
    final ForgeConfigSpec server = build(Config.Side.SERVER), client = build(Config.Side.CLIENT);
    private final AtomicBoolean serverReloaded = new AtomicBoolean();

    void reloaded(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == server) serverReloaded.set(true);
    }

    void serverTick(MinecraftServer server) {
        // The watcher can reload the file off the server thread.
        if (serverReloaded.getAndSet(false)) Hooks.run(Hooks.SERVER_CONFIG_RELOADED, server);
    }

    private static ForgeConfigSpec build(Config.Side side) {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        ForgeConfigSpec[] spec = new ForgeConfigSpec[1];
        for (Config.Option<?> o : Config.all()) if (o.side == side) define(b, o, spec);
        return spec[0] = b.build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> void define(ForgeConfigSpec.Builder b, Config.Option<T> o, ForgeConfigSpec[] spec) {
        b.comment(o.comment).translation(Siliconics.ID + ".config." + o.path);
        Supplier<?> value;
        Object standard = o.standard;
        if (standard instanceof Enum<?> e) value = b.defineEnum(o.path, (Enum) e);
        else if (standard instanceof List<?> l) value = b.defineListAllowEmpty(List.of(o.path.split("\\.")), () -> (List<String>) l, s -> s instanceof String);
        else if (standard instanceof Integer n) value = b.defineInRange(o.path, n, (Integer) o.min, (Integer) o.max);
        else if (standard instanceof Long n) value = b.defineInRange(o.path, n, (Long) o.min, (Long) o.max);
        else if (standard instanceof Double n) value = b.defineInRange(o.path, n, (Double) o.min, (Double) o.max);
        else if (standard instanceof Boolean f) value = b.define(o.path, f.booleanValue());
        else throw new IllegalArgumentException("Unsupported option " + o.path);
        // Server options are read by shared code on the title screen too, before any world has loaded the file.
        o.bind(() -> spec[0] != null && spec[0].isLoaded() ? (T) value.get() : o.standard);
        o.keeper(changed -> {
            if (spec[0] == null || !spec[0].isLoaded()) return;
            var stored = (ForgeConfigSpec.ConfigValue<T>) value;
            stored.set(changed);
            stored.save();
        });
    }
}

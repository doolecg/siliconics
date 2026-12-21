package dev.siliconics.neoforge;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Siliconics;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Builds the config files from the options the features declared. */
final class NeoForgeConfig {
    final ModConfigSpec server = build(Config.Side.SERVER), client = build(Config.Side.CLIENT);
    private final AtomicBoolean serverReloaded = new AtomicBoolean();

    void reloaded(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == server) serverReloaded.set(true);
    }

    void serverTick(MinecraftServer server) {
        // The watcher can reload the file off the server thread.
        if (serverReloaded.getAndSet(false)) Hooks.run(Hooks.SERVER_CONFIG_RELOADED, server);
    }

    private static ModConfigSpec build(Config.Side side) {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ModConfigSpec[] spec = new ModConfigSpec[1];
        for (Config.Option<?> o : Config.all()) if (o.side == side) define(b, o, spec);
        return spec[0] = b.build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> void define(ModConfigSpec.Builder b, Config.Option<T> o, ModConfigSpec[] spec) {
        b.comment(o.comment).translation(Siliconics.ID + ".config." + o.path);
        Supplier<?> value = switch (o.standard) {
            case Enum<?> e -> b.defineEnum(o.path, (Enum) e);
            case List<?> l -> b.defineListAllowEmpty(o.path, (List<String>) l, () -> "", s -> s instanceof String);
            case Integer n -> b.defineInRange(o.path, n, (Integer) o.min, (Integer) o.max);
            case Long n -> b.defineInRange(o.path, n, (Long) o.min, (Long) o.max);
            case Double n -> b.defineInRange(o.path, n, (Double) o.min, (Double) o.max);
            case Boolean f -> b.define(o.path, f.booleanValue());
            default -> throw new IllegalArgumentException("Unsupported option " + o.path);
        };
        // Server options are read by shared code on the title screen too, before any world has loaded the file.
        o.bind(() -> spec[0] != null && spec[0].isLoaded() ? (T) value.get() : o.standard);
        o.keeper(changed -> {
            if (spec[0] == null || !spec[0].isLoaded()) return;
            var stored = (ModConfigSpec.ConfigValue<T>) value;
            stored.set(changed);
            stored.save();
        });
    }
}

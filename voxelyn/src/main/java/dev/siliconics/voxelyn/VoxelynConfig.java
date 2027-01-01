package dev.siliconics.voxelyn;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Siliconics;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.voxelyn.api.ModContext;
import net.voxelyn.api.config.ConfigEvents;
import net.voxelyn.api.config.ConfigSpec;
import net.voxelyn.api.config.ConfigType;
import net.voxelyn.api.event.ServerEvents;

/** Builds the config files from the options the features declared. */
final class VoxelynConfig {
    private VoxelynConfig() {}

    static void register(ModContext ctx) {
        ConfigSpec server = build(Config.Side.SERVER);
        ctx.registerConfig(ConfigType.SERVER, server);
        ctx.registerConfig(ConfigType.CLIENT, build(Config.Side.CLIENT));
        // A server's events carry no server, so it is remembered here.
        net.minecraft.server.MinecraftServer[] running = new net.minecraft.server.MinecraftServer[1];
        ctx.events().listen(ServerEvents.Started.class, e -> running[0] = e.server());
        ctx.events().listen(ServerEvents.Stopped.class, e -> running[0] = null);
        ctx.events().listen(ConfigEvents.Changed.class, e -> {
            if (e.spec() == server && e.source() != ConfigEvents.Source.SERVER && running[0] != null) Hooks.run(Hooks.SERVER_CONFIG_RELOADED, running[0]);
        });
    }

    /** A section is written in one go, so the options are sorted by it first. */
    private static ConfigSpec build(Config.Side side) {
        Map<String, List<Config.Option<?>>> sections = new LinkedHashMap<>();
        for (Config.Option<?> o : Config.all()) if (o.side == side) sections.computeIfAbsent(o.path.substring(0, Math.max(0, o.path.lastIndexOf('.'))), s -> new java.util.ArrayList<>()).add(o);
        ConfigSpec.Builder b = new ConfigSpec.Builder();
        ConfigSpec[] spec = new ConfigSpec[1];
        sections.forEach((section, options) -> {
            String[] names = section.isEmpty() ? new String[0] : section.split("\\.");
            for (String name : names) b.push(name);
            for (Config.Option<?> o : options) define(b, o, spec);
            for (String name : names) b.pop();
        });
        return spec[0] = b.build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> void define(ConfigSpec.Builder b, Config.Option<T> o, ConfigSpec[] spec) {
        String key = o.path.substring(o.path.lastIndexOf('.') + 1);
        b.comment(o.comment);
        if (o.side == Config.Side.SERVER) b.clientVisible();
        ConfigSpec.Value<?> value = switch (o.standard) {
            case Enum<?> e -> b.defineEnum(key, (Enum) e);
            case List<?> l -> b.defineList(key, (List<String>) l);
            case Integer n -> b.defineInRange(key, n.intValue(), (Integer) o.min, (Integer) o.max);
            case Long n -> b.defineInRange(key, n.longValue(), (Long) o.min, (Long) o.max);
            case Double n -> b.defineInRange(key, n.doubleValue(), (Double) o.min, (Double) o.max);
            // CurseForge only has the jars for other loaders, and the Voxelyn launcher finds updates by itself.
            case Boolean f -> b.define(key, f && !o.path.startsWith("updates."));
            default -> throw new IllegalArgumentException("Unsupported option " + o.path);
        };
        o.bind(() -> (T) value.get());
        o.keeper(changed -> {
            ((ConfigSpec.Value<T>) value).set(changed);
            try {
                spec[0].save();
            } catch (IOException e) {
                Siliconics.LOG.warn("The setting {} was not written to its file", o.path, e);
            }
        });
    }
}

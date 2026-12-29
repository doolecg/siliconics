package dev.siliconics.forge;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Siliconics;
import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import org.jspecify.annotations.Nullable;

/**
 * The config file, from the options the features declared. A change to it on a running server is picked up within a few seconds.
 * A client follows the server's settings while it is connected.
 */
public final class ForgeConfig {
    private static final int LOOK_EVERY = 100;
    private final File place;
    public final Configuration file;
    private final Map<String, Value<?>> values = new LinkedHashMap<>();
    private long written;
    private int wait;

    private static final class Value<T> {
        final Config.Option<T> option;
        volatile T own;
        volatile @Nullable T followed;
        Value(Config.Option<T> option) { this.option = option; own = option.standard; option.bind(() -> followed instanceof Object f ? cast(f) : own); }
        @SuppressWarnings("unchecked") private T cast(Object value) { return (T) value; }
        void follow(@Nullable String text) { followed = text == null ? null : read(option, text); }
        String text() { return write(own); }
    }

    ForgeConfig(File place) {
        this.place = place;
        file = new Configuration(place);
        for (Config.Option<?> o : Config.all()) add(o);
        read();
    }

    private <T> void add(Config.Option<T> o) {
        Value<T> v = new Value<>(o);
        values.put(o.path, v);
        o.keeper(changed -> {
            v.own = changed;
            Property p = property(o);
            if (changed instanceof List<?> l) p.set(l.stream().map(String::valueOf).toArray(String[]::new)); else p.set(write(changed));
            save();
        });
    }

    /** Lists are written one to a line, which no name contains. */
    private static String write(Object value) { return value instanceof List<?> l ? String.join("\n", l.stream().map(String::valueOf).toList()) : value instanceof Enum<?> e ? e.name() : String.valueOf(value); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> T read(Config.Option<T> o, String text) {
        try {
            Object out = switch (o.standard) {
                case Enum<?> e -> Enum.valueOf((Class) e.getDeclaringClass(), text.trim());
                case List<?> l -> text.isEmpty() ? List.of() : List.of(text.split("\n"));
                case Integer n -> Math.clamp(Long.parseLong(text.trim()), (Integer) o.min, (Integer) o.max);
                case Long n -> Math.clamp(Long.parseLong(text.trim()), (Long) o.min, (Long) o.max);
                case Double n -> Math.clamp(Double.parseDouble(text.trim()), (Double) o.min, (Double) o.max);
                case Boolean f -> Boolean.parseBoolean(text.trim());
                default -> throw new IllegalStateException("Unsupported option " + o.path);
            };
            return (T) out;
        } catch (IllegalArgumentException wrong) {
            Siliconics.LOG.warn("Setting {} cannot be {}, so it stays at {}", o.path, text, o.standard);
            return o.standard;
        }
    }

    private Property property(Config.Option<?> o) {
        int dot = o.path.lastIndexOf('.');
        String section = o.path.substring(0, dot), name = o.path.substring(dot + 1);
        Property p = switch (o.standard) {
            case Enum<?> e -> file.get(section, name, e.name(), o.comment, Arrays.stream(e.getDeclaringClass().getEnumConstants()).map(Enum::name).toArray(String[]::new));
            case List<?> l -> file.get(section, name, l.stream().map(String::valueOf).toArray(String[]::new), o.comment);
            case Integer n -> file.get(section, name, n, o.comment + "\n" + o.min + " to " + o.max, (Integer) o.min, (Integer) o.max);
            // Forge has no whole numbers of this size, so it is kept as text.
            case Long n -> file.get(section, name, n.toString(), o.comment + "\n" + o.min + " to " + o.max);
            case Double n -> file.get(section, name, n, o.comment + "\n" + o.min + " to " + o.max, (Double) o.min, (Double) o.max);
            case Boolean f -> file.get(section, name, f, o.comment);
            default -> throw new IllegalArgumentException("Unsupported option " + o.path);
        };
        return p.setLanguageKey(Siliconics.ID + ".config." + o.path);
    }

    private void save() {
        if (file.hasChanged()) file.save();
        written = place.lastModified();
    }

    private void read() { values.values().forEach(this::read); save(); }
    private <T> void read(Value<T> v) {
        Property p = property(v.option);
        v.own = read(v.option, p.isList() ? String.join("\n", p.getStringList()) : p.getString());
    }

    /** After a change in the screen of the mod list, or when null, in the file itself. */
    void changed(@Nullable MinecraftServer server) {
        read();
        if (server == null) return;
        Hooks.run(Hooks.SERVER_CONFIG_RELOADED, server);
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) tell(p);
    }

    void serverTick(MinecraftServer server) {
        if (++wait < LOOK_EVERY) return;
        wait = 0;
        if (place.lastModified() == written) return;
        file.load();
        changed(server);
    }

    void tell(EntityPlayerMP player) {
        Map<String, String> out = new HashMap<>();
        values.forEach((path, v) -> { if (v.option.side == Config.Side.SERVER) out.put(path, v.text()); });
        ForgeNetwork.settings(player, out);
    }

    /** Client side: what the server said, or an empty map after leaving it. */
    public void follow(Map<String, String> from) { values.forEach((path, v) -> { if (v.option.side == Config.Side.SERVER) v.follow(from.get(path)); }); }
}

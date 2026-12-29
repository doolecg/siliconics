package dev.siliconics.mc;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import org.jspecify.annotations.Nullable;

/** Making ids. 1.12.2 accepts any letters in them, so what a player typed is checked here. */
public final class Ids {
    private Ids() {}

    public static ResourceLocation of(String namespace, String path) { return new ResourceLocation(namespace, path); }
    public static ResourceLocation vanilla(String path) { return new ResourceLocation("minecraft", path); }
    public static ResourceLocation parse(String id) {
        ResourceLocation out = tryParse(id);
        if (out == null) throw new IllegalArgumentException("Not an id: " + id);
        return out;
    }
    public static @Nullable ResourceLocation tryParse(String id) {
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' || c == '/' || c == ':')) return null;
        }
        if (id.isEmpty()) return null;
        // The game takes a single letter before the colon for the drive of a file and leaves it out, but c: is where the ore dictionary is.
        int colon = id.indexOf(':');
        return colon > 0 ? new ResourceLocation(id.substring(0, colon), id.substring(colon + 1)) : new ResourceLocation(id);
    }
    public static SoundEvent sound(ResourceLocation id) { return new SoundEvent(id).setRegistryName(id); }
}

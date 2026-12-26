package dev.siliconics.platform;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The chemicals of another mod, as keys of the kind {@link ResKey.Kind#GAS}. Without such a mod there are none. */
public interface Chemicals {
    Chemicals NONE = new Chemicals() {
        @Override public boolean exists(ResKey key) { return false; }
        @Override public boolean keeps(ResKey key) { return false; }
        @Override public List<ResKey> all() { return List.of(); }
        @Override public Component name(ResKey key) { return Component.literal(key.id()); }
        @Override public ResourceLocation icon(ResKey key) { throw new IllegalStateException("There are no chemicals"); }
        @Override public int tint(ResKey key) { return 0xFFFFFF; }
        @Override public @Nullable ResAmount in(ItemStack container) { return null; }
    };

    /** Whether this is a chemical that the game knows. The rest may only be asked about one that is. */
    boolean exists(ResKey key);
    /** Whether a tank may hold it. A radioactive one would have to be spilt when the tank is broken. */
    boolean keeps(ResKey key);
    /** All that a tank may hold. */
    List<ResKey> all();
    Component name(ResKey key);
    /** The name of its picture among those of the blocks. */
    ResourceLocation icon(ResKey key);
    int tint(ResKey key);
    /** What one chemical container holds, or null. */
    @Nullable ResAmount in(ItemStack container);
}

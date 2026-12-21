package dev.siliconics.api;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import java.util.Objects;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * One kind of thing a network can hold: an item, a fluid or a gas, with its extra data. Two resources are the same kind
 * of thing exactly when they are equal. Stable.
 *
 * @param kind       what sort of thing it is
 * @param id         the registry id, such as {@code minecraft:stone}
 * @param components the item's data components as the mod writes them, or empty for none. Text made by hand rarely
 *                   matches; get a resource with data from {@link #of(ItemStack, RegistryAccess)} or from a network's list
 */
public record Resource(Kind kind, String id, String components) {
    /** What sort of thing a resource is. Items are counted one each, fluids and gases in thousandths of a bucket. */
    public enum Kind { ITEM, FLUID, GAS }

    public Resource {
        Objects.requireNonNull(kind);
        Objects.requireNonNull(id);
        Objects.requireNonNull(components);
    }

    /** An item with no extra data. */
    public static Resource item(String id) { return new Resource(Kind.ITEM, id, ""); }

    /** A fluid with no extra data. */
    public static Resource fluid(String id) { return new Resource(Kind.FLUID, id, ""); }

    /**
     * The resource of a stack, its count left out. Null for an empty stack, or for one whose data the mod cannot save,
     * which no network will take. Any thread.
     */
    public static @Nullable Resource of(ItemStack stack, RegistryAccess registries) {
        ResKey key = Keys.in(registries).of(stack);
        return key == null ? null : of(key);
    }

    /** Whether this has extra data. */
    public boolean hasComponents() { return !components.isEmpty(); }

    /**
     * A new stack of this item. Empty for a fluid or gas, or for an item that no longer exists, for example because its
     * mod was removed. Any thread.
     */
    public ItemStack toStack(RegistryAccess registries, int count) {
        return kind == Kind.ITEM && count > 0 ? Keys.in(registries).stack(key(), count) : ItemStack.EMPTY;
    }

    ResKey key() {
        ResKey.Kind k = switch (kind) {
            case ITEM -> ResKey.Kind.ITEM;
            case FLUID -> ResKey.Kind.FLUID;
            case GAS -> ResKey.Kind.GAS;
        };
        return new ResKey(k, id, components);
    }

    static Resource of(ResKey key) {
        Kind k = switch (key.kind()) {
            case ITEM -> Kind.ITEM;
            case FLUID -> Kind.FLUID;
            case GAS -> Kind.GAS;
        };
        return new Resource(k, key.id(), key.data());
    }
}

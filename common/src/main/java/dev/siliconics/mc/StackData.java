package dev.siliconics.mc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What a stack can do with data on newer versions. Every {@link ItemStack} gets this: the build adds it to the game's class so that
 * the code compiles, and a mixin of the loader adds it at run time.
 */
public interface StackData {
    /** What other mods have attached to this stack and want saved with it, which is not in its tag. */
    @Nullable CompoundTag siliconics$attached();
    void siliconics$attach(CompoundTag attached);

    private ItemStack self() { return (ItemStack) (Object) this; }

    default <T> @Nullable T get(DataComponentType<T> type) { return self().isEmpty() ? null : type.read(self().getTag()); }
    default <T> T getOrDefault(DataComponentType<T> type, T or) {
        T value = get(type);
        return value == null ? or : value;
    }
    default boolean has(DataComponentType<?> type) { return get(type) != null; }
    default <T> @Nullable T set(DataComponentType<T> type, @Nullable T value) {
        T was = get(type);
        self().setTag(type.write(self().getTag(), value));
        return was;
    }
    default <T> @Nullable T remove(DataComponentType<T> type) { return set(type, null); }

    default DataComponentPatch getComponentsPatch() {
        if (self().isEmpty()) return DataComponentPatch.EMPTY;
        CompoundTag tag = self().getTag();
        if (tag != null) {
            tag = tag.copy();
            // The game writes a damage of nothing onto every new tool, which would set it apart from the same tool without a tag.
            if (self().getItem().canBeDepleted() && tag.getInt("Damage") == 0) tag.remove("Damage");
        }
        return DataComponentPatch.of(tag, siliconics$attached());
    }
    default void applyComponents(DataComponentPatch patch) {
        if (patch.tag() != null) {
            CompoundTag tag = self().getTag() == null ? new CompoundTag() : self().getTag();
            tag.merge(patch.tag().copy());
            self().setTag(tag);
        }
        if (patch.attached() != null) siliconics$attach(patch.attached().copy());
    }
    /** The same data on another item. */
    default ItemStack transmuteCopy(Item to, int count) {
        ItemStack out = new ItemStack(to, count);
        CompoundTag tag = self().getTag();
        if (tag != null) out.setTag(tag.copy());
        return out;
    }
}

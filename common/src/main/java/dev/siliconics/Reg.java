package dev.siliconics;

import com.mojang.serialization.Codec;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Everything the mod registers. Features add entries here and the loader registers them when each registry opens. */
public final class Reg {
    public static final class Entry<T> implements Supplier<T> {
        public final ResourceKey<? extends Registry<?>> registry;
        public final Identifier id;
        private final Supplier<? extends T> make;
        private T value;

        private Entry(ResourceKey<? extends Registry<?>> registry, String name, Supplier<? extends T> make) {
            this.registry = registry; this.id = Siliconics.id(name); this.make = make;
        }

        @Override public T get() {
            if (value == null) throw new IllegalStateException(id + " is used before it is registered");
            return value;
        }

        /** For the loader only. */
        public T create() { return value = make.get(); }
    }

    private static final List<Entry<?>> ENTRIES = new ArrayList<>();
    private static final List<Consumer<Consumer<ItemStack>>> TAB = new ArrayList<>();
    private static final List<Entry<? extends BlockEntityType<?>>> ENTITIES = new ArrayList<>();

    private Reg() {}

    public static List<Entry<?>> entries() { return ENTRIES; }
    public static List<Entry<? extends BlockEntityType<?>>> entities() { return ENTITIES; }
    /** Writes the creative tab, in the order features added their items. */
    public static void fillTab(Consumer<ItemStack> out) { TAB.forEach(part -> part.accept(out)); }
    /** Adds extra stacks to the creative tab at this point in the order. */
    public static void tab(Consumer<Consumer<ItemStack>> part) { TAB.add(part); }

    public static <R, T extends R> Entry<T> add(ResourceKey<? extends Registry<R>> registry, String name, Supplier<T> make) {
        Entry<T> e = new Entry<>(registry, name, make);
        ENTRIES.add(e);
        return e;
    }

    /** A block without an item. */
    public static <B extends Block> Entry<B> bareBlock(String name, Function<BlockBehaviour.Properties, B> make, Supplier<BlockBehaviour.Properties> properties) {
        return add(Registries.BLOCK, name, () -> make.apply(properties.get().setId(ResourceKey.create(Registries.BLOCK, Siliconics.id(name)))));
    }

    /** A block with a plain item that goes in the creative tab. */
    public static <B extends Block> Entry<B> block(String name, Function<BlockBehaviour.Properties, B> make, Supplier<BlockBehaviour.Properties> properties) {
        Entry<B> block = bareBlock(name, make, properties);
        item(name, p -> new BlockItem(block.get(), p.useBlockDescriptionPrefix()));
        return block;
    }

    public static <I extends Item> Entry<I> item(String name, Function<Item.Properties, I> make) {
        Entry<I> e = hiddenItem(name, make);
        TAB.add(out -> out.accept(new ItemStack(e.get())));
        return e;
    }

    /** An item that does not appear in the creative tab. */
    public static <I extends Item> Entry<I> hiddenItem(String name, Function<Item.Properties, I> make) {
        return add(Registries.ITEM, name, () -> make.apply(new Item.Properties().setId(ResourceKey.create(Registries.ITEM, Siliconics.id(name)))));
    }

    public static Entry<Item> item(String name) { return item(name, Item::new); }

    @SafeVarargs
    public static <E extends BlockEntity> Entry<BlockEntityType<E>> entity(String name, BlockEntityType.BlockEntitySupplier<E> make, Supplier<? extends Block>... blocks) {
        Entry<BlockEntityType<E>> e = add(Registries.BLOCK_ENTITY_TYPE, name, () -> new BlockEntityType<>(make, Arrays.stream(blocks).<Block>map(Supplier::get).collect(Collectors.toUnmodifiableSet())));
        ENTITIES.add(e);
        return e;
    }

    public static <M extends AbstractContainerMenu> Entry<MenuType<M>> menu(String name, Platform.MenuFactory<M> make) {
        return add(Registries.MENU, name, () -> Platform.GET.menuType(make));
    }

    public static <T> Entry<DataComponentType<T>> component(String name, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> stream) {
        return add(Registries.DATA_COMPONENT_TYPE, name, () -> DataComponentType.<T>builder().persistent(codec).networkSynchronized(stream).build());
    }

    /** A component that changes while the item is held, so a change must not play the swap animation again. */
    public static <T> Entry<DataComponentType<T>> changingComponent(String name, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> stream) {
        return add(Registries.DATA_COMPONENT_TYPE, name,
                () -> DataComponentType.<T>builder().persistent(codec).networkSynchronized(stream).ignoreSwapAnimation().build());
    }

    public static Entry<SoundEvent> sound(String name) {
        return add(Registries.SOUND_EVENT, name, () -> SoundEvent.createVariableRangeEvent(Siliconics.id(name)));
    }
}

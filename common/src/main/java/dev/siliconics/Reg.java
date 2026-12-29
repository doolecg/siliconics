package dev.siliconics;

import com.mojang.serialization.Codec;
import dev.siliconics.mc.BaseBlockItem;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Registry;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.StreamCodec;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;

/** Everything the mod registers. Features add entries here and the loader registers them when each registry opens. */
public final class Reg {
    public static final class Entry<T> implements Supplier<T> {
        public final ResourceKey<? extends Registry<?>> registry;
        public final ResourceLocation id;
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
    public static <B extends Block> Entry<B> bareBlock(String name, Function<BlockProperties, B> make, Supplier<BlockProperties> properties) {
        return add(Registries.BLOCK, name, () -> make.apply(properties.get()));
    }

    /** A block with a plain item that goes in the creative tab. */
    public static <B extends Block> Entry<B> block(String name, Function<BlockProperties, B> make, Supplier<BlockProperties> properties) {
        Entry<B> block = bareBlock(name, make, properties);
        item(name, p -> new BaseBlockItem(block.get(), p));
        return block;
    }

    public static <I extends Item> Entry<I> item(String name, Function<ItemProperties, I> make) {
        Entry<I> e = hiddenItem(name, make);
        TAB.add(out -> out.accept(Stacks.of(e.get())));
        return e;
    }

    /** An item that does not appear in the creative tab. */
    public static <I extends Item> Entry<I> hiddenItem(String name, Function<ItemProperties, I> make) {
        return add(Registries.ITEM, name, () -> make.apply(new ItemProperties()));
    }

    public static Entry<Item> item(String name) { return item(name, BaseItem::new); }

    /** Makes a block entity. The game itself only makes one without a place. */
    @FunctionalInterface
    public interface EntityFactory<E extends TileEntity> { E create(BlockPos pos, IBlockState state); }

    @SafeVarargs
    public static <E extends TileEntity> Entry<BlockEntityType<E>> entity(String name, EntityFactory<E> make, Supplier<? extends Block>... blocks) {
        Entry<BlockEntityType<E>> e = add(Registries.BLOCK_ENTITY_TYPE, name,
                () -> Platform.GET.blockEntityType(make, Arrays.stream(blocks).map(Supplier::get).toArray(Block[]::new)));
        ENTITIES.add(e);
        return e;
    }

    public static <M extends Container> Entry<MenuType<M>> menu(String name, Platform.MenuFactory<M> make) {
        return add(Registries.MENU, name, () -> Platform.GET.menuType(make));
    }

    public static <T> Entry<DataComponentType<T>> component(String name, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> stream) {
        return add(Registries.DATA_COMPONENT_TYPE, name, () -> DataComponentType.<T>builder().persistent(codec).networkSynchronized(stream).build());
    }

    /**
     * A component that changes while the item is held, so a change must not play the swap animation again. The
     * item that carries it says so in {@code shouldCauseReequipAnimation}.
     */
    public static <T> Entry<DataComponentType<T>> changingComponent(String name, Codec<T> codec, StreamCodec<? super RegistryFriendlyByteBuf, T> stream) {
        return component(name, codec, stream);
    }

    public static Entry<SoundEvent> sound(String name) {
        return add(Registries.SOUND_EVENT, name, () -> Ids.sound(Siliconics.id(name)));
    }
}

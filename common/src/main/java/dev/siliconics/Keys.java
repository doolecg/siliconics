package dev.siliconics;

import com.mojang.serialization.DynamicOps;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.NbtOps;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Platform;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** Turns items and fluids into network keys and back. Both ways are cached, because cards and terminals ask all the time. */
public final class Keys {
    private static final int CACHE = 8_192;
    private static final Map<RegistryAccess, Keys> BY_REGISTRIES = new WeakHashMap<>();

    private record Patched(Object type, DataComponentPatch patch) {}

    private final DynamicOps<NBTBase> ops;
    private final Map<Object, ResKey> plain = new HashMap<>();
    private final Map<Patched, ResKey> patched = lru();
    private final Map<ResKey, ItemStack> stacks = lru();
    private final Map<ResKey, DataComponentPatch> patches = lru();

    private Keys(RegistryAccess registries) { ops = registries.createSerializationContext(NbtOps.INSTANCE); }

    private static <K, V> Map<K, V> lru() {
        return new LinkedHashMap<>(256, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) { return size() > CACHE; }
        };
    }

    public static synchronized Keys in(RegistryAccess registries) { return BY_REGISTRIES.computeIfAbsent(registries, Keys::new); }

    /** The key of this stack, or null for an empty stack or one whose data cannot be saved. */
    public @Nullable ResKey of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        DataComponentPatch patch = Stacks.getComponentsPatch(stack);
        ResKey unknown = stack.getItem() instanceof UnknownItem ? UnknownItem.key(patch) : null;
        if (unknown != null) return unknown;
        Kind kind = Kind.of(stack);
        return key(ResKey.Kind.ITEM, kind, kind.id(), patch.without(kind));
    }

    public @Nullable ResKey of(Fluid fluid, DataComponentPatch patch) {
        return key(ResKey.Kind.FLUID, fluid, BuiltInRegistries.FLUID.getKey(fluid), patch);
    }

    private synchronized @Nullable ResKey key(ResKey.Kind kind, Object type, ResourceLocation id, DataComponentPatch patch) {
        if (patch.isEmpty()) return plain.computeIfAbsent(type, t -> new ResKey(kind, id.toString(), ""));
        Patched p = new Patched(type, patch);
        ResKey known = patched.get(p);
        if (known != null) return known;
        // Refusing data that cannot be written and read back is safer than storing the item without it.
        NBTBase tag = DataComponentPatch.CODEC.encodeStart(ops, patch).result().orElse(null);
        if (tag == null) return null;
        ResKey key = new ResKey(kind, id.toString(), tag.toString());
        if (!patch.equals(readPatch(key))) return null;
        patched.put(p, key);
        patches.put(key, patch);
        return key;
    }

    private @Nullable DataComponentPatch readPatch(ResKey key) {
        try {
            NBTTagCompound data = Stacks.parseTag(key.data());
            DataComponentPatch patch = DataComponentPatch.CODEC.parse(ops, data).result().orElse(null);
            // Data of another form, such as that of a newer game, must not be read as less than it says.
            return patch != null && data.equals(DataComponentPatch.CODEC.encodeStart(ops, patch).result().orElse(null)) ? patch : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** The key of an item as this game names it, for one that a game with an older data version saved. 1.12.2 is the first game of this line, so nothing was ever renamed. */
    public static <T> ResKey updated(ResKey key, int from, DynamicOps<T> ops) { return key; }

    /** The extra data of a key, or null if this game cannot read it, for example because a mod was removed. */
    public synchronized @Nullable DataComponentPatch patch(ResKey key) {
        if (!key.hasData()) return DataComponentPatch.EMPTY;
        DataComponentPatch known = patches.get(key);
        if (known == null && (known = readPatch(key)) != null) patches.put(key, known);
        return known;
    }

    public static @Nullable Kind item(ResKey key) {
        ResourceLocation id = key.kind() == ResKey.Kind.ITEM ? Ids.tryParse(key.id()) : null;
        Kind kind = id == null ? Kind.NONE : Kind.of(id);
        return kind.isEmpty() ? null : kind;
    }

    public static @Nullable Fluid fluid(ResKey key) {
        ResourceLocation id = key.kind() == ResKey.Kind.FLUID ? Ids.tryParse(key.id()) : null;
        return id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
    }

    /** A new stack of this key, or an empty stack if the item no longer exists. */
    public synchronized ItemStack stack(ResKey key, int count) {
        ItemStack known = stacks.get(key);
        if (known == null) {
            Kind kind = item(key);
            DataComponentPatch patch = kind == null ? null : patch(key);
            if (patch == null) return ItemStack.EMPTY;
            known = kind.stack(1);
            Stacks.applyComponents(known, patch);
            stacks.put(key, known);
        }
        return Stacks.copyWithCount(known, count);
    }

    /** Whether this is a chemical that the game knows. */
    public static boolean chemical(ResKey key) { return key.kind() == ResKey.Kind.GAS && Platform.GET.chemicals().exists(key); }

    /** The name a player knows this thing by. Things this game no longer has show their id. */
    /** An item that stands for this in a filter: the thing itself, a bucket of the fluid, or a picture of the chemical. */
    public ItemStack shown(ResKey key) {
        if (chemical(key)) return ChemicalItem.of(key);
        Fluid fluid = fluid(key);
        return fluid == null ? stack(key, 1) : fluid.bucket();
    }

    public Component name(ResKey key) {
        if (chemical(key)) return Platform.GET.chemicals().name(key);
        Fluid fluid = fluid(key);
        if (fluid != null) return fluid.getName();
        ItemStack stack = stack(key, 1);
        return stack.isEmpty() ? Component.literal(key.id()) : Stacks.getHoverName(stack);
    }
}

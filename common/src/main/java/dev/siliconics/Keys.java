package dev.siliconics;

import net.minecraft.resources.RegistryOps;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import dev.siliconics.terminal.Ghost;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/** Turns items and fluids into network keys and back. Both ways are cached, because cards and terminals ask all the time. */
public final class Keys {
    private static final int CACHE = 8_192;
    /**
     * One for the server and one for the client, and room for a change from one world to the next. What is kept here holds on to
     * the world's registries, so without a limit every world that was opened would stay in memory until the game closes.
     */
    private static final int WORLDS = 4;
    private static final Map<RegistryAccess, Keys> BY_REGISTRIES = lru(WORLDS);

    private record Patched(Object type, DataComponentPatch patch) {}

    private final DynamicOps<Tag> ops;
    private final Map<Object, ResKey> plain = new IdentityHashMap<>();
    private final Map<Patched, ResKey> patched = lru(CACHE);
    private final Map<ResKey, ItemStack> stacks = lru(CACHE);
    private final Map<ResKey, DataComponentPatch> patches = lru(CACHE);

    private Keys(RegistryAccess registries) { ops = RegistryOps.create(NbtOps.INSTANCE, registries); }

    private static <K, V> Map<K, V> lru(int most) {
        return new LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) { return size() > most; }
        };
    }

    public static synchronized Keys in(RegistryAccess registries) { return BY_REGISTRIES.computeIfAbsent(registries, Keys::new); }

    /** The key of this stack, or null for an empty stack or one whose data cannot be saved. */
    public @Nullable ResKey of(ItemStack stack) { return stack.isEmpty() ? null : of(stack.getItem(), stack.getComponentsPatch()); }

    private static final int SAMPLE_DATA = 16_384;
    /**
     * Whether a filter or a recipe may keep this as a sample. What holds samples can be one itself, so two of them filled with
     * each other in turn would soon be too large to send to a player or to save.
     */
    public boolean fitsSample(ItemStack stack) {
        ResKey key = of(stack);
        return key != null && key.data().length() <= SAMPLE_DATA;
    }

    public @Nullable ResKey of(Item item, DataComponentPatch patch) {
        ResKey unknown = item instanceof UnknownItem ? UnknownItem.key(patch) : null;
        if (unknown != null) return unknown;
        return item == Items.AIR ? null : key(ResKey.Kind.ITEM, item, BuiltInRegistries.ITEM.getKey(item), patch);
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
        Tag tag = DataComponentPatch.CODEC.encodeStart(ops, patch).result().orElse(null);
        if (tag == null) return null;
        ResKey key = new ResKey(kind, id.toString(), tag.toString());
        if (!patch.equals(readPatch(key))) return null;
        patched.put(p, key);
        patches.put(key, patch);
        return key;
    }

    private @Nullable DataComponentPatch readPatch(ResKey key) {
        try {
            // The codec passes over what it does not know, so data that reads as nothing was not read.
            return DataComponentPatch.CODEC.parse(ops, TagParser.parseTag(key.data())).result().filter(patch -> !patch.isEmpty()).orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * The key of an item as this game names it, for one that a game with an older data version saved. It goes through the
     * game's own fixes for item stacks, so that what an update renamed is still found. Fluids have no such fixes.
     */
    public static <T> ResKey updated(ResKey key, int from, DynamicOps<T> ops) {
        int now = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        if (from >= now || key.kind() != ResKey.Kind.ITEM) return key;
        try {
            CompoundTag stack = new CompoundTag();
            stack.putString("id", key.id());
            stack.putByte("Count", (byte) 1);
            CompoundTag own = key.hasData() ? TagParser.parseTag(key.data()) : new CompoundTag();
            if (own.contains("tag")) stack.put("tag", own.getCompound("tag"));
            Dynamic<Tag> fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, stack.copy()), from, now);
            if (fixed.getValue().equals(stack)) return key;
            CompoundTag parts = new CompoundTag();
            fixed.get("tag").result().ifPresent(tag -> parts.put("tag", (Tag) tag.getValue()));
            // What other mods attached to the stack is not the game's to fix.
            if (own.contains("attached")) parts.put("attached", own.getCompound("attached"));
            String data = "";
            if (!parts.isEmpty()) {
                CompoundTag extra = parts;
                // Read and written by this game, so that the text is the same as for a stack that comes in today.
                DataComponentPatch patch = DataComponentPatch.CODEC.parse(ops, NbtOps.INSTANCE.convertTo(ops, extra)).result().orElse(null);
                Tag written = patch == null ? null : DataComponentPatch.CODEC.encodeStart(ops, patch).result().map(t -> ops.convertTo(NbtOps.INSTANCE, t)).orElse(null);
                data = patch == null || written == null ? extra.toString() : patch.isEmpty() ? "" : written.toString();
            }
            return new ResKey(key.kind(), fixed.get("id").asString(key.id()), data);
        } catch (Exception e) {
            Siliconics.LOG.warn("Could not bring the saved item {} up to date", key.id(), e);
            return key;
        }
    }

    /** The extra data of a key, or null if this game cannot read it, for example because a mod was removed. */
    public synchronized @Nullable DataComponentPatch patch(ResKey key) {
        if (!key.hasData()) return DataComponentPatch.EMPTY;
        DataComponentPatch known = patches.get(key);
        if (known == null && (known = readPatch(key)) != null) patches.put(key, known);
        return known;
    }

    public static @Nullable Item item(ResKey key) {
        ResourceLocation id = key.kind() == ResKey.Kind.ITEM ? ResourceLocation.tryParse(key.id()) : null;
        return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).filter(i -> i != Items.AIR).orElse(null);
    }

    public static @Nullable Fluid fluid(ResKey key) {
        ResourceLocation id = key.kind() == ResKey.Kind.FLUID ? ResourceLocation.tryParse(key.id()) : null;
        return id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
    }

    /** A new stack of this key, or an empty stack if the item no longer exists. */
    public synchronized ItemStack stack(ResKey key, int count) {
        ItemStack known = stacks.get(key);
        if (known == null) {
            Item item = item(key);
            DataComponentPatch patch = item == null ? null : patch(key);
            if (patch == null) return ItemStack.EMPTY;
            known = new ItemStack(item);
            known.applyComponents(patch);
            stacks.put(key, known);
        }
        return known.copyWithCount(count);
    }

    /** Whether this is a chemical that the game knows. */
    public static boolean chemical(ResKey key) { return key.kind() == ResKey.Kind.GAS && Platform.GET.chemicals().exists(key); }

    /** The name a player knows this thing by. Things this game no longer has show their id. */
    /**
     * The stack that stands for this where only a stack fits: the thing itself, or for a fluid its bucket, marked so that
     * windows draw the fluid. A fluid without a bucket sits in the item that stands for what the game has none of.
     */
    public ItemStack shown(ResKey key) {
        if (chemical(key)) return ChemicalItem.of(key);
        Fluid fluid = fluid(key);
        if (fluid == null) return stack(key, 1);
        Item bucket = fluid.getBucket();
        ItemStack out = new ItemStack(bucket == Items.AIR ? UnknownItem.ITEM.get() : bucket);
        Ghost.set(out, new Ghost(key.id(), 1_000, false, List.of(), key.data()));
        return out;
    }

    /** The fluid a stack stands for by its mark, or null. A real bucket carries no mark. */
    public static @Nullable ResKey marked(ItemStack stack) {
        Ghost ghost = Ghost.of(stack);
        // A chemical has a picture of its own, and may share its id with a fluid.
        if (!ghost.isFluid() || ghost.chemical()) return null;
        ResKey key = new ResKey(ResKey.Kind.FLUID, ghost.fluid(), ghost.data());
        return fluid(key) == null ? null : key;
    }

    /** What a stack is called: the fluid it stands for, or itself. */
    public Component name(ItemStack shown) {
        ResKey fluid = marked(shown);
        return fluid == null ? shown.getHoverName() : name(fluid);
    }

    public Component name(ResKey key) {
        if (chemical(key)) return Platform.GET.chemicals().name(key);
        Fluid fluid = fluid(key);
        if (fluid != null) {
            DataComponentPatch data = patch(key);
            return Platform.GET.fluidName(fluid, data == null ? DataComponentPatch.EMPTY : data);
        }
        ItemStack stack = stack(key, 1);
        return stack.isEmpty() ? Component.literal(key.id()) : stack.getHoverName();
    }
}

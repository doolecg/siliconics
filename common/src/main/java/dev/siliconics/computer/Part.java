package dev.siliconics.computer;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.storage.DriveSpec;
import dev.siliconics.core.storage.Wear;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What an item does when it is fitted in a computer, read from {@code data/<item namespace>/siliconics/part/<item>.json}.
 * Drives also use the stats ops (items each tick), hours or writes (endurance, one of the two) and cold.
 *
 * @param source a drive that stores nothing and gives this without end
 */
public record Part(PartType type, int tier, Map<String, Double> stats, Optional<ResKey> source) {
    public static final ResourceKey<Registry<Part>> REGISTRY = ResourceKey.createRegistryKey(Siliconics.id("part"));
    private static final Codec<PartType> TYPE = Codec.STRING.comapFlatMap(name -> {
        for (PartType t : PartType.values()) if (t.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(t);
        return DataResult.error(() -> "Unknown kind of computer part: " + name);
    }, t -> t.name().toLowerCase(Locale.ROOT));
    private static final Codec<ResKey> SOURCE = net.minecraft.util.ExtraCodecs.xor(ResourceLocation.CODEC.fieldOf("item").codec(), ResourceLocation.CODEC.fieldOf("fluid").codec())
            .xmap(e -> e.map(id -> ResKey.item(id.toString()), id -> ResKey.fluid(id.toString())), k -> k.kind() == ResKey.Kind.ITEM ? Either.left(new ResourceLocation(k.id())) : Either.right(new ResourceLocation(k.id())));
    public static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
            TYPE.fieldOf("type").forGetter(Part::type), Codec.intRange(0, 100).optionalFieldOf("tier", 1).forGetter(Part::tier),
            Codec.unboundedMap(Codec.STRING, Codec.doubleRange(0, 1e15)).fieldOf("stats").forGetter(Part::stats), SOURCE.optionalFieldOf("source").forGetter(Part::source)).apply(i, Part::new));

    // Made fixed once here, or every look at a part would copy them.
    public Part { stats = Map.copyOf(stats); }

    /** The figures of this item, or null if it is not a computer part. */
    public static @Nullable PartSpec of(HolderLookup.@Nullable Provider registries, ItemStack stack) {
        if (registries == null || stack.isEmpty()) return null;
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Optional<? extends HolderLookup.RegistryLookup<Part>> parts = registries.lookup(REGISTRY);
        return parts.flatMap(r -> r.get(ResourceKey.create(REGISTRY, item))).map(h -> new PartSpec(item.toString(), h.value().type, h.value().tier, h.value().stats, h.value().source.orElse(null))).orElse(null);
    }

    public static DriveSpec drive(PartSpec p) {
        double hours = p.stat("hours"), writes = p.stat("writes");
        Wear wear = hours > 0 ? Wear.HOURS : writes > 0 ? Wear.WRITES : Wear.NONE;
        return new DriveSpec(p.id(), (long) (p.gb() * 1_000_000), (long) p.stat("ops"), hours > 0 ? hours : writes, wear, p.stat("cold") > 0, p.source());
    }
}

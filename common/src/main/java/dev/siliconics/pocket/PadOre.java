package dev.siliconics.pocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;

/**
 * Ore that an ore disk puts on a pad, read from {@code data/<namespace>/siliconics/pad_ore/<name>.json}. {@code block} is a
 * block id, or a tag id with # before it. The blocks of a tag share its weight.
 */
public record PadOre(String block, int weight) {
    public static final ResourceKey<Registry<PadOre>> REGISTRY = ResourceKey.createRegistryKey(Siliconics.id("pad_ore"));
    public static final Codec<PadOre> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("block").forGetter(PadOre::block),
            Codec.intRange(1, 1_000_000).fieldOf("weight").forGetter(PadOre::weight)).apply(i, PadOre::new));

    private record Choice(List<Block> blocks, int weight) {}

    /** Picks ores for this many places. Empty if no data pack names any ore. */
    static List<Block> pick(RegistryAccess registries, RandomSource random, int count) {
        List<Choice> all = new ArrayList<>();
        int total = 0;
        for (PadOre entry : registries.registryOrThrow(REGISTRY)) {
            List<Block> blocks = new ArrayList<>();
            if (entry.block.startsWith("#")) BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, ResourceLocation.parse(entry.block.substring(1)))).forEach(h -> blocks.add(h.value()));
            else BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(entry.block)).ifPresent(blocks::add);
            if (blocks.isEmpty()) continue;
            all.add(new Choice(blocks, entry.weight));
            total += entry.weight;
        }
        List<Block> out = new ArrayList<>(count);
        for (int n = 0; n < count && total > 0; n++) {
            int at = random.nextInt(total);
            for (Choice c : all) if ((at -= c.weight) < 0) { out.add(c.blocks.get(random.nextInt(c.blocks.size()))); break; }
        }
        return out;
    }
}

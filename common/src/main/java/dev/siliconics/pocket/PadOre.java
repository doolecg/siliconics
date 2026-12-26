package dev.siliconics.pocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Siliconics;
import dev.siliconics.core.quantum.OreMix;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * Ore that an ore disk puts on a pad, read from {@code data/<namespace>/siliconics/pad_ore/<name>.json}. {@code block} is a
 * block id, or a tag id with # before it. The blocks of a tag share its weight.
 */
public record PadOre(String block, int weight) {
    public static final ResourceKey<Registry<PadOre>> REGISTRY = ResourceKey.createRegistryKey(Siliconics.id("pad_ore"));
    public static final Codec<PadOre> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("block").forGetter(PadOre::block),
            Codec.intRange(1, 1_000_000).fieldOf("weight").forGetter(PadOre::weight)).apply(i, PadOre::new));

    /** Every ore a pad can make. Empty if no data pack names any. */
    static OreMix<Block> mix(RegistryAccess registries) {
        OreMix<Block> all = new OreMix<>();
        for (PadOre entry : registries.registryOrThrow(REGISTRY)) {
            List<Block> blocks = new ArrayList<>();
            if (entry.block.startsWith("#")) BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, ResourceLocation.parse(entry.block.substring(1)))).forEach(h -> blocks.add(h.value()));
            else BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(entry.block)).ifPresent(blocks::add);
            all.add(blocks, entry.weight);
        }
        return all;
    }
}

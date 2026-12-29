package dev.siliconics.pocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Siliconics;
import dev.siliconics.core.quantum.OreMix;
import dev.siliconics.mc.Flat;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Registry;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.TagKey;
import dev.siliconics.mc.Tags;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;

/**
 * Ore that an ore disk puts on a pad, read from {@code data/<namespace>/siliconics/pad_ore/<name>.json}. {@code block} is a
 * block id, or a tag id with # before it. The blocks of a tag share its weight.
 */
public record PadOre(String block, int weight) {
    public static final ResourceKey<Registry<PadOre>> REGISTRY = ResourceKey.createRegistryKey(Siliconics.id("pad_ore"));
    public static final Codec<PadOre> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("block").forGetter(PadOre::block),
            Codec.intRange(1, 1_000_000).fieldOf("weight").forGetter(PadOre::weight)).apply(i, PadOre::new));

    /** Every ore a pad can make. Empty if no data pack names any. */
    static OreMix<IBlockState> mix(RegistryAccess registries) {
        OreMix<IBlockState> all = new OreMix<>();
        for (PadOre entry : registries.registryOrThrow(REGISTRY).stream().toList()) {
            List<IBlockState> blocks = new ArrayList<>();
            if (entry.block.startsWith("#")) blocks.addAll(Tags.states(TagKey.create(Registries.BLOCK, Ids.parse(entry.block.substring(1)))));
            else java.util.Optional.ofNullable(Flat.find(entry.block)).ifPresent(blocks::add);
            all.add(blocks, entry.weight);
        }
        return all;
    }
}

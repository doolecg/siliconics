package dev.siliconics;

import dev.siliconics.mc.BaseBlockItem;
import dev.siliconics.mc.Component;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;

/** What newer versions have and this one lacks: copper, and an alloy in the place of netherite. */
public final class Metals {
    private Metals() {}

    /** Stone and metal of the ground, which take a pickaxe. */
    private static final class Rock extends Block {
        Rock(Material material, MapColor colour, SoundType sound, float hardness, float resistance) {
            super(material, colour);
            setHardness(hardness);
            // The game multiplies what is set here by three and divides by five when it asks.
            setResistance(resistance * 5 / 3);
            setSoundType(sound);
            setHarvestLevel("pickaxe", 1);
        }
        @Override public String getTranslationKey() { ResourceLocation id = getRegistryName(); return id == null ? super.getTranslationKey() : "block." + id.getNamespace() + "." + id.getPath(); }
        @Override public String getLocalizedName() { return Component.translatable(getTranslationKey()).getString(); }
    }
    private static Reg.Entry<Block> rock(String name, java.util.function.Supplier<Block> make) {
        Reg.Entry<Block> block = Reg.add(dev.siliconics.mc.Registries.BLOCK, name, make);
        Reg.item(name, p -> new BaseBlockItem(block.get(), p));
        return block;
    }

    public static final Reg.Entry<Block> COPPER_ORE = rock("copper_ore", () -> new Rock(Material.ROCK, MapColor.STONE, SoundType.STONE, 3, 3));
    public static final Reg.Entry<Block> COPPER_BLOCK = rock("copper_block", () -> new Rock(Material.IRON, MapColor.ADOBE, SoundType.METAL, 3, 6));
    public static final Reg.Entry<Item> COPPER_INGOT = Reg.item("copper_ingot"), ALLOY_SCRAP = Reg.item("alloy_scrap"), REFINED_ALLOY = Reg.item("refined_alloy");

    /** Whether another mod has copper ore, so that ours is not put in the ground as well. The loader finds out once every mod is there. */
    public static boolean otherCopper;

    public static void register() {}
}

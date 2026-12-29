package dev.siliconics.test;

import net.minecraft.block.Block;
import net.minecraft.item.Item;

/** Items by the names the tests of newer versions use for them. What came later is the item that does the same here: iron ore for raw iron. */
final class Items {
    private Items() {}
    private static Item of(Block block) { return Item.getItemFromBlock(block); }

    static final Item AIR = net.minecraft.init.Items.AIR;
    static final Item APPLE = net.minecraft.init.Items.APPLE;
    static final Item BLAZE_ROD = net.minecraft.init.Items.BLAZE_ROD;
    static final Item BREAD = net.minecraft.init.Items.BREAD;
    static final Item BUCKET = net.minecraft.init.Items.BUCKET;
    static final Item CAKE = net.minecraft.init.Items.CAKE;
    static final Item CHEST = of(net.minecraft.init.Blocks.CHEST);
    static final Item CLAY_BALL = net.minecraft.init.Items.CLAY_BALL;
    static final Item COAL = net.minecraft.init.Items.COAL;
    static final Item COBBLESTONE = of(net.minecraft.init.Blocks.COBBLESTONE);
    static final Item COMPASS = net.minecraft.init.Items.COMPASS;
    static final Item COOKED_BEEF = net.minecraft.init.Items.COOKED_BEEF;
    static final Item COPPER_INGOT = dev.siliconics.mc.BuiltInRegistries.ITEM.get(dev.siliconics.Siliconics.id("copper_ingot"));
    static final Item DIAMOND = net.minecraft.init.Items.DIAMOND;
    static final Item DIAMOND_SWORD = net.minecraft.init.Items.DIAMOND_SWORD;
    static final Item DIRT = of(net.minecraft.init.Blocks.DIRT);
    static final Item DRAGON_EGG = of(net.minecraft.init.Blocks.DRAGON_EGG);
    static final Item EGG = net.minecraft.init.Items.EGG;
    static final Item EMERALD = net.minecraft.init.Items.EMERALD;
    static final Item GOLD_BLOCK = of(net.minecraft.init.Blocks.GOLD_BLOCK);
    static final Item GOLD_INGOT = net.minecraft.init.Items.GOLD_INGOT;
    static final Item GRAVEL = of(net.minecraft.init.Blocks.GRAVEL);
    static final Item IRON_INGOT = net.minecraft.init.Items.IRON_INGOT;
    static final Item IRON_NUGGET = net.minecraft.init.Items.IRON_NUGGET;
    static final Item IRON_PICKAXE = net.minecraft.init.Items.IRON_PICKAXE;
    static final Item LAVA_BUCKET = net.minecraft.init.Items.LAVA_BUCKET;
    static final Item MILK_BUCKET = net.minecraft.init.Items.MILK_BUCKET;
    static final Item NETHER_STAR = net.minecraft.init.Items.NETHER_STAR;
    static final Item OAK_LOG = of(net.minecraft.init.Blocks.LOG);
    static final Item OAK_PLANKS = of(net.minecraft.init.Blocks.PLANKS);
    static final Item OAK_SLAB = of(net.minecraft.init.Blocks.WOODEN_SLAB);
    static final Item QUARTZ = net.minecraft.init.Items.QUARTZ;
    static final Item RAW_IRON = of(net.minecraft.init.Blocks.IRON_ORE);
    static final Item REDSTONE = net.minecraft.init.Items.REDSTONE;
    static final Item SAND = of(net.minecraft.init.Blocks.SAND);
    static final Item SHULKER_BOX = of(net.minecraft.init.Blocks.PURPLE_SHULKER_BOX);
    static final Item SHULKER_SHELL = net.minecraft.init.Items.SHULKER_SHELL;
    static final Item STICK = net.minecraft.init.Items.STICK;
    static final Item STONE = of(net.minecraft.init.Blocks.STONE);
    static final Item SUGAR = net.minecraft.init.Items.SUGAR;
    static final Item TORCH = of(net.minecraft.init.Blocks.TORCH);
    static final Item WATER_BUCKET = net.minecraft.init.Items.WATER_BUCKET;
    static final Item WHEAT = net.minecraft.init.Items.WHEAT;
    static final Item DIAMOND_PICKAXE = net.minecraft.init.Items.DIAMOND_PICKAXE;
    static final Item DIAMOND_AXE = net.minecraft.init.Items.DIAMOND_AXE;
    static final Item DIAMOND_SHOVEL = net.minecraft.init.Items.DIAMOND_SHOVEL;
}

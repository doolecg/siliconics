package dev.siliconics.mc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/**
 * Blocks and items of the game by the names of newer versions, such as {@code smooth_stone} or {@code red_wool}, for the guide's scenes
 * and the practice world, which were written with them. What came later than 1.12.2 is shown by the block that looks most like it.
 */
public final class Flat {
    private Flat() {}
    private static final Map<String, String> NAMES = new HashMap<>();
    private static void put(String names) { for (String one : names.trim().split("\\s+")) NAMES.put(one.substring(0, one.indexOf('=')), one.substring(one.indexOf('=') + 1)); }
    static {
        for (EnumDyeColor c : EnumDyeColor.values()) {
            String now = c == EnumDyeColor.SILVER ? "light_gray" : c.getName();
            for (String kind : List.of("wool", "carpet", "concrete", "concrete_powder", "stained_glass", "stained_glass_pane")) NAMES.put(now + "_" + kind, kind + ":" + c.getMetadata());
            NAMES.put(now + "_terracotta", "stained_hardened_clay:" + c.getMetadata());
            NAMES.put(now + "_dye", "dye:" + c.getDyeDamage());
        }
        String[] woods = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"};
        for (int i = 0; i < 6; i++) {
            NAMES.put(woods[i] + "_planks", "planks:" + i);
            NAMES.put(woods[i] + "_log", i < 4 ? "log:" + i : "log2:" + (i - 4));
            NAMES.put(woods[i] + "_leaves", i < 4 ? "leaves:" + i : "leaves2:" + (i - 4));
            NAMES.put(woods[i] + "_sapling", "sapling:" + i);
            NAMES.put(woods[i] + "_slab", "wooden_slab:" + i);
        }
        put("raw_iron=iron_ore raw_gold=gold_ore polished_deepslate=stained_hardened_clay:9 waxed_cut_copper=siliconics:copper_block ochre_froglight=sea_lantern granite=stone:1 polished_granite=stone:2 diorite=stone:3 polished_diorite=stone:4 andesite=stone:5 polished_andesite=stone:6 smooth_stone=double_stone_slab:8 smooth_stone_slab=stone_slab:0 "
                + "grass_block=grass short_grass=tallgrass:1 fern=tallgrass:2 oak_fence=fence oak_door=wooden_door oak_stairs=oak_stairs oak_sign=standing_sign oak_wall_sign=wall_sign oak_button=wooden_button "
                + "oak_pressure_plate=wooden_pressure_plate oak_trapdoor=trapdoor bricks=brick_block nether_quartz_ore=quartz_ore nether_bricks=nether_brick red_nether_bricks=red_nether_brick "
                + "stone_bricks=stonebrick mossy_stone_bricks=stonebrick:1 cracked_stone_bricks=stonebrick:2 chiseled_stone_bricks=stonebrick:3 terracotta=hardened_clay dirt_path=grass_path "
                + "redstone_wall_torch=redstone_torch wall_torch=torch sugar_cane=reeds melon=melon_block jack_o_lantern=lit_pumpkin cobweb=web spawner=mob_spawner end_stone_bricks=end_bricks "
                + "deepslate=stone barrel=chest polished_blackstone_bricks=nether_brick crimson_nylium=netherrack crimson_stem=log2:1 crimson_fungus=red_mushroom crimson_roots=nether_wart "
                + "light_gray_shulker_box=silver_shulker_box light_gray_glazed_terracotta=silver_glazed_terracotta moss_block=mossy_cobblestone lapis_lazuli=dye:4 bone_meal=dye:15 ink_sac=dye:0 cocoa_beans=dye:3 charcoal=coal:1 "
                + "popped_chorus_fruit=chorus_fruit_popped wither_skeleton_skull=skull:1 skeleton_skull=skull:0 lily_pad=waterlily nether_portal=portal powered_rail=golden_rail note_block=noteblock snow_block=snow snow=snow_layer "
                + "lever=lever writable_book=writable_book clock=clock bell=noteblock lectern=bookshelf copper_ingot=siliconics:copper_ingot copper_block=siliconics:copper_block raw_copper=siliconics:copper_ore copper_ore=siliconics:copper_ore "
                + "netherite_scrap=siliconics:alloy_scrap netherite_ingot=siliconics:refined_alloy coarse_dirt=dirt:1 cobbled_deepslate=cobblestone deepslate_bricks=stonebrick deepslate_tiles=stonebrick cracked_deepslate_bricks=stonebrick:2 cracked_deepslate_tiles=stonebrick:2 "
                + "smooth_stone_slab=stone_slab cobblestone_slab=stone_slab:3 brick_slab=stone_slab:4 stone_brick_slab=stone_slab:5 deepslate_brick_slab=stone_slab:5 chain=iron_bars lightning_rod=iron_bars composter=planks:1 "
                + "lantern=glowstone potted_dead_bush=flower_pot red_bed=bed smoker=furnace stripped_spruce_wood=log:1 amethyst_shard=prismarine_shard echo_shard=ghast_tear dried_kelp=reeds sculk_sensor=daylight_detector");
    }

    private static String[] old(String id) {
        String path = id.startsWith("minecraft:") ? id.substring(10) : id;
        if (path.startsWith("deepslate_") && !NAMES.containsKey(path)) path = path.substring(10);
        String known = path.contains(":") ? path : NAMES.getOrDefault(path, path);
        int meta = known.lastIndexOf(':');
        boolean numbered = meta >= 0 && meta + 1 < known.length() && Character.isDigit(known.charAt(meta + 1));
        return numbered ? new String[] {known.substring(0, meta), known.substring(meta + 1)} : new String[] {known, null};
    }
    /** The usual state of a block, or null when there is none of that name here. */
    public static @Nullable IBlockState find(String id) {
        String[] old = old(id);
        Block b = BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(old[0])).orElse(null);
        return b == null ? null : old[1] == null ? b.getDefaultState() : b.getStateFromMeta(Integer.parseInt(old[1]));
    }
    public static IBlockState state(String id) { IBlockState s = find(id); if (s == null) throw new IllegalArgumentException("unknown block " + id); return s; }
    /** {@code id[name=value,...]}. A property or value that 1.12.2 does not have is passed over for blocks of the game, and an error for the mod's own. */
    public static @Nullable IBlockState parse(String text) {
        int open = text.indexOf('[');
        String id = open < 0 ? text : text.substring(0, open);
        IBlockState s = find(id);
        if (s == null || open < 0) return s;
        for (String pair : text.substring(open + 1, text.length() - 1).split(",")) {
            int eq = pair.indexOf('=');
            if (eq < 0) throw new IllegalArgumentException("bad block state " + text);
            IBlockState with = with(s, pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
            if (with == null && id.startsWith("siliconics:")) throw new IllegalArgumentException("bad block state " + text);
            if (with != null) s = with;
        }
        return s;
    }
    private static @Nullable IBlockState with(IBlockState s, String name, String value) {
        // The upper and lower half of a slab are its type in newer versions.
        if (s.getBlock() instanceof net.minecraft.block.BlockSlab && name.equals("type")) name = "half";
        for (IProperty<?> p : s.getPropertyKeys()) if (p.getName().equals(name)) return with(s, p, value);
        return null;
    }
    private static <T extends Comparable<T>> @Nullable IBlockState with(IBlockState s, IProperty<T> p, String value) { T v = p.parseValue(value).orNull(); return v == null ? null : s.withProperty(p, v); }

    /** A stack of an item by its newer name, or an empty one. */
    public static ItemStack stack(String id, int count) {
        String[] old = old(id);
        Item item = BuiltInRegistries.ITEM.getOptional(new ResourceLocation(old[0])).orElse(null);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count, old[1] == null ? 0 : Integer.parseInt(old[1]));
    }
    public static boolean is(ItemStack s, String id) { ItemStack one = stack(id, 1); return !one.isEmpty() && s.getItem() == one.getItem() && s.getMetadata() == one.getMetadata(); }
}

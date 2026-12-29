package dev.siliconics.mc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.block.Block;
import net.minecraft.block.BlockShulkerBox;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.CapabilityDispatcher;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.OreIngredient;
import org.jspecify.annotations.Nullable;

/** What newer versions can do with a stack or an item. */
public final class Stacks {
    private Stacks() {}

    public static ItemStack of(Item item) { return new ItemStack(item); }
    public static ItemStack of(Item item, int count) { return new ItemStack(item, count); }
    public static ItemStack of(Block block) { return new ItemStack(block); }
    public static ItemStack of(Block block, int count) { return new ItemStack(block, count); }
    public static ItemStack of(Holder<Item> item) { return new ItemStack(item.value()); }
    public static ItemStack copyWithCount(ItemStack s, int count) {
        if (s.isEmpty()) return ItemStack.EMPTY;
        ItemStack out = s.copy();
        out.setCount(count);
        return out;
    }

    public static <T> @Nullable T get(ItemStack s, DataComponentType<T> type) { return s.isEmpty() ? null : type.read(s.getTagCompound()); }
    public static <T> T getOrDefault(ItemStack s, DataComponentType<T> type, T or) { T v = get(s, type); return v == null ? or : v; }
    public static boolean has(ItemStack s, DataComponentType<?> type) { return get(s, type) != null; }
    public static <T> @Nullable T set(ItemStack s, DataComponentType<T> type, @Nullable T value) {
        T was = get(s, type);
        s.setTagCompound(type.write(s.getTagCompound(), value));
        return was;
    }
    public static <T> @Nullable T remove(ItemStack s, DataComponentType<T> type) { return set(s, type, null); }

    public static DataComponentPatch getComponentsPatch(ItemStack s) { return s.isEmpty() ? DataComponentPatch.EMPTY : DataComponentPatch.of(s.getMetadata(), s.hasTagCompound() ? s.getTagCompound().copy() : null, attached(s)); }
    /** Whether nothing sets it apart from a new one of its {@link Kind}. */
    public static boolean plain(ItemStack s) { return getComponentsPatch(s).without(Kind.of(s)).isEmpty(); }

    private static final Field ATTACHED = ReflectionHelper.findField(ItemStack.class, "capabilities");
    /** What other mods have attached to a stack and want kept with it, which is not in its tag. */
    private static @Nullable NBTTagCompound attached(ItemStack s) {
        try {
            return ATTACHED.get(s) instanceof CapabilityDispatcher all ? all.serializeNBT() : null;
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
    private static void attach(ItemStack s, NBTTagCompound kept) {
        try {
            if (ATTACHED.get(s) instanceof CapabilityDispatcher all) all.deserializeNBT(kept.copy());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
    public static void applyComponents(ItemStack s, DataComponentPatch patch) {
        if (patch.meta() != 0) s.setItemDamage(patch.meta());
        if (patch.tag() != null) s.setTagCompound(patch.tag().copy());
        if (patch.attached() != null) attach(s, patch.attached());
    }
    /** The same data on another item. */
    public static ItemStack transmuteCopy(ItemStack s, Item to, int count) {
        ItemStack out = new ItemStack(to, count);
        if (s.hasTagCompound()) out.setTagCompound(s.getTagCompound().copy());
        return out;
    }

    public static Component getHoverName(ItemStack s) {
        if (!s.hasDisplayName() && s.getItem() instanceof BaseItem own) return own.getName(s);
        return s.hasDisplayName() ? Component.literal(s.getDisplayName()).withStyle(TextFormatting.ITALIC) : Component.literal(s.getDisplayName());
    }
    public static Component getHoverName(Item item, ItemStack s) { return getHoverName(s); }

    public static boolean is(ItemStack s, Item item) { return s.getItem() == item; }
    public static boolean is(ItemStack s, Holder<Item> item) { return s.getItem() == item.value(); }
    /** For the ore dictionary the damage value counts too. */
    public static boolean is(ItemStack s, TagKey<Item> tag) {
        if (s.isEmpty()) return false;
        if (!tag.location().getNamespace().equals("c")) return BuiltInRegistries.ITEM.in(s.getItem(), tag);
        Set<Integer> ores = Tags.ores(tag.location());
        if (!ores.isEmpty()) for (int id : OreDictionary.getOreIDs(s)) if (ores.contains(id)) return true;
        return false;
    }
    public static Stream<TagKey<Item>> getTags(ItemStack s) {
        return s.isEmpty() ? Stream.empty() : Arrays.stream(OreDictionary.getOreIDs(s)).boxed().flatMap(id -> Tags.groups(OreDictionary.getOreName(id))).distinct().map(id -> TagKey.create(Registries.ITEM, id));
    }
    /** One of everything in a group. */
    public static List<ItemStack> all(TagKey<Item> tag) { return Arrays.asList(ingredient(tag).getMatchingStacks()); }
    public static Holder<Item> holder(Item item) { return BuiltInRegistries.ITEM.wrapAsHolder(item); }

    public static boolean isCorrectToolForDrops(ItemStack s, IBlockState state) { return s.canHarvestBlock(state); }
    public static boolean isSameItemSameComponents(ItemStack a, ItemStack b) {
        return a.isEmpty() && b.isEmpty() || a.getItem() == b.getItem() && a.getMetadata() == b.getMetadata() && ItemStack.areItemStackTagsEqual(a, b);
    }
    public static boolean listMatches(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.areItemStacksEqual(a.get(i), b.get(i))) return false;
        return true;
    }
    public static int hashStackList(List<ItemStack> all) {
        int h = 0;
        for (ItemStack s : all) h = h * 31 + (s.isEmpty() ? 0 : 31 * (31 * System.identityHashCode(s.getItem()) + s.getMetadata()) + (s.hasTagCompound() ? s.getTagCompound().hashCode() : 0));
        return h;
    }
    public static NBTTagCompound parseTag(String text) throws NBTException { return JsonToNBT.getTagFromJson(text); }
    public static NBTBase save(ItemStack s, HolderLookup.Provider registries) { return GameCodecs.STACK.encodeStart(NbtOps.INSTANCE, s).getOrThrow(); }
    public static ItemStack parseOptional(HolderLookup.Provider registries, NBTTagCompound tag) {
        return tag.isEmpty() ? ItemStack.EMPTY : GameCodecs.STACK.parse(NbtOps.INSTANCE, tag).resultOrPartial(e -> LogUtils.getLogger().error("Could not read an item: {}", e)).orElse(ItemStack.EMPTY);
    }

    public static boolean canFitInsideContainerItems(Item item) { return !(Block.getBlockFromItem(item) instanceof BlockShulkerBox); }
    public static @Nullable EnumDyeColor dye(String name, @Nullable EnumDyeColor or) {
        String here = name.equals("light_gray") ? "silver" : name;
        for (EnumDyeColor c : EnumDyeColor.values()) if (c.getName().equals(here)) return c;
        return or;
    }
    /** The block a player looks at. */
    public static BlockHitResult lookingAt(World level, EntityPlayer player, ClipContext.Fluid fluids) {
        Vec3d from = player.getPositionEyes(1), look = player.getLook(1);
        double reach = player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue();
        Vec3d to = from.add(look.scale(reach));
        RayTraceResult hit = level.rayTraceBlocks(from, to, fluids != ClipContext.Fluid.NONE, fluids == ClipContext.Fluid.NONE, false);
        return hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK ? BlockHitResult.miss(to, EnumFacing.UP, new BlockPos(to)) : new BlockHitResult(hit.hitVec, hit.sideHit, hit.getBlockPos(), false);
    }

    // ------------------------------------------------------------------ ingredients
    public static Ingredient ingredient(TagKey<Item> tag) {
        List<Integer> ores = List.copyOf(Tags.ores(tag.location()));
        if (ores.size() == 1) return new OreIngredient(OreDictionary.getOreName(ores.getFirst()));
        if (!ores.isEmpty()) return new CompoundIngredient(ores.stream().<Ingredient>map(id -> new OreIngredient(OreDictionary.getOreName(id))).toList()) {};
        return Ingredient.fromItems(Tags.members(BuiltInRegistries.ITEM, tag).toArray(new Item[0]));
    }
    static Ingredient readIngredient(JsonElement json) {
        if (json.isJsonArray()) {
            List<Ingredient> all = new ArrayList<>();
            json.getAsJsonArray().forEach(e -> all.add(readIngredient(e)));
            return all.isEmpty() ? Ingredient.EMPTY : Ingredient.fromStacks(all.stream().flatMap(i -> Arrays.stream(i.getMatchingStacks())).toArray(ItemStack[]::new));
        }
        JsonObject o = json.getAsJsonObject();
        if (o.has("ore")) return new OreIngredient(o.get("ore").getAsString());
        if (o.has("tag")) return ingredient(TagKey.create(Registries.ITEM, Ids.parse(o.get("tag").getAsString())));
        Item item = BuiltInRegistries.ITEM.getOptional(Ids.parse(o.get("item").getAsString())).orElseThrow(() -> new IllegalArgumentException("unknown item " + o.get("item").getAsString()));
        return Ingredient.fromStacks(new ItemStack(item, 1, o.has("data") ? o.get("data").getAsInt() : item.getHasSubtypes() ? OreDictionary.WILDCARD_VALUE : 0));
    }
    static JsonElement writeIngredient(Ingredient i) {
        JsonArray out = new JsonArray();
        for (ItemStack s : i.getMatchingStacks()) {
            JsonObject o = new JsonObject();
            o.addProperty("item", String.valueOf(s.getItem().getRegistryName()));
            if (s.getMetadata() != OreDictionary.WILDCARD_VALUE) o.addProperty("data", s.getMetadata());
            out.add(o);
        }
        return out;
    }
}

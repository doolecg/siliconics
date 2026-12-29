package dev.siliconics.forge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.siliconics.Metals;
import dev.siliconics.Siliconics;
import dev.siliconics.computer.Part;
import dev.siliconics.making.Making;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.OwnRecipe;
import dev.siliconics.mc.CraftingRecipe;
import dev.siliconics.mc.PackFiles;
import dev.siliconics.mc.Recipe;
import dev.siliconics.mc.RecipeHolder;
import dev.siliconics.mc.RecipeManager;
import dev.siliconics.mc.RecipeSerializer;
import dev.siliconics.mc.RecipeType;
import dev.siliconics.mc.Registry;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.Tags;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.pocket.PadOre;
import dev.siliconics.quantum.MatterCost;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.IRecipeFactory;
import net.minecraftforge.common.crafting.JsonContext;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;
import org.jspecify.annotations.Nullable;

/** The lists that newer versions read from data packs. Here they come from the jar and from {@link PackFiles}. */
public final class ForgeData {
    private ForgeData() {}

    /** The names other mods know these by. */
    static void ores() {
        Map.of("wireCopper", "copper_wire", "itemSilicon", "silicon", "circuitBasic", "chip_basic", "circuitAdvanced", "chip_advanced", "circuitElite", "chip_elite", "ingotCopper", "copper_ingot",
                "oreCopper", "copper_ore", "blockCopper", "copper_block").forEach((ore, item) -> OreDictionary.registerOre(ore, item(item)));
    }
    private static Item item(String name) { return BuiltInRegistries.ITEM.getOptional(name.contains(":") ? Ids.parse(name) : Siliconics.id(name)).orElseThrow(() -> new IllegalStateException("No item " + name)); }

    static void load() {
        fill(Part.REGISTRY, Part.CODEC, "siliconics/part");
        fill(MatterCost.REGISTRY, MatterCost.CODEC, "siliconics/matter_cost");
        fill(PadOre.REGISTRY, PadOre.CODEC, "siliconics/pad_ore");
        recipes(Making.RECIPE_TYPE.get(), NasFeature.RECOVERY.get());
        try (Reader in = new InputStreamReader(ForgeData.class.getResourceAsStream("/data/siliconics/smelting.json"), StandardCharsets.UTF_8)) {
            for (JsonElement e : new JsonParser().parse(in).getAsJsonArray()) {
                JsonObject o = e.getAsJsonObject();
                GameRegistry.addSmelting(item(o.get("input").getAsString()), new ItemStack(item(o.get("result").getAsString())), o.get("experience").getAsFloat());
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        for (String table : List.of("blocks/cracked_screen", "blocks/ruined_casing", "blocks/ruined_rack", "chests/broken_parts", "chests/buried_data_centre", "chests/office", "chests/radio_hut", "chests/server_room"))
            LootTableList.register(Siliconics.id(table));
    }

    /** Once no mod adds anything more. */
    static void settled() {
        Tags.clear();
        RecipeManager.INSTANCE.changed();
        Metals.otherCopper = OreDictionary.getOres("oreCopper", false).stream().anyMatch(s -> !Siliconics.ID.equals(s.getItem().getRegistryName().getNamespace()));
    }

    private static <T> void fill(ResourceKey<Registry<T>> registry, Codec<T> codec, String folder) {
        Map<ResourceLocation, T> out = new TreeMap<>();
        read(folder).forEach((name, json) -> { if (parse(codec, folder, name, json) instanceof Object one) out.put(name, cast(one)); });
        RegistryAccess.GAME.fill(registry, out);
    }
    @SuppressWarnings("unchecked") private static <T> T cast(Object value) { return (T) value; }

    /** Machine recipes of these types. The game reads all others itself. */
    private static void recipes(RecipeType<?>... types) {
        List<RecipeHolder<?>> all = new ArrayList<>();
        read("recipe").forEach((name, json) -> { if (recipe("recipe", name, json) instanceof Recipe<?> one) all.add(new RecipeHolder<>(name, one)); });
        for (RecipeType<?> type : types) RecipeManager.INSTANCE.fill(type, all.stream().filter(r -> r.value().getType() == type).toList());
    }
    private static @Nullable Object recipe(String folder, Object name, JsonObject json) {
        RecipeSerializer<?> serializer = json.has("type") ? BuiltInRegistries.RECIPE_SERIALIZER.getOptional(Ids.parse(json.get("type").getAsString())).orElse(null) : null;
        if (serializer != null) return parse(serializer.codec().codec(), folder, name, json);
        Siliconics.LOG.error("Left out {} {}: only recipes for machines of this mod are read here", folder, name);
        return null;
    }
    private static @Nullable Object parse(Codec<?> codec, String folder, Object name, JsonObject json) {
        return codec.parse(JsonOps.INSTANCE, json).resultOrPartial(e -> Siliconics.LOG.error("Could not read {}/{}: {}", folder, name, e)).orElse(null);
    }

    private static Map<ResourceLocation, JsonObject> read(String folder) {
        Map<ResourceLocation, JsonObject> out = new TreeMap<>();
        CraftingHelper.findFiles(Loader.instance().getIndexedModList().get(Siliconics.ID), "data/siliconics/" + folder, null, (root, file) -> {
            String name = root.relativize(file).toString().replace('\\', '/');
            if (!name.endsWith(".json")) return true;
            try (Reader in = Files.newBufferedReader(file)) {
                out.put(Siliconics.id(name.substring(0, name.length() - 5)), new JsonParser().parse(in).getAsJsonObject());
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            return true;
        }, false, false);
        PackFiles.all(folder).forEach((name, json) -> { if (json.size() == 0) out.remove(name); else out.put(name, json); });
        return out;
    }

    /** For the recipe files that Forge reads itself: those of a type of the mod. */
    public static final class Crafting implements IRecipeFactory {
        @Override public IRecipe parse(JsonContext context, JsonObject json) {
            if (recipe("recipes", json.get("type").getAsString(), json) instanceof CraftingRecipe one) return new OwnRecipe(one);
            throw new com.google.gson.JsonSyntaxException("Not a crafting recipe");
        }
    }
}

package dev.siliconics.mc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;
import org.jspecify.annotations.Nullable;

/**
 * Groups of things. The mod's own come from {@code data/siliconics/tags} in its jar, written like those of newer versions; an entry
 * that this game does not have is passed over. {@link PackFiles} can add to them. For items every name of the ore dictionary is a group too, in the namespace {@code c}.
 */
public final class Tags {
    private Tags() {}

    private static final Map<TagKey<?>, Set<?>> READ = new ConcurrentHashMap<>();
    /** How newer versions call the great families of the ore dictionary: {@code c:ingots} is every ingot and {@code c:ingots/iron} is {@code ingotIron}. */
    private static final Map<String, String> FAMILIES = Map.ofEntries(Map.entry("ingots", "ingot"), Map.entry("nuggets", "nugget"), Map.entry("ores", "ore"), Map.entry("dusts", "dust"), Map.entry("gems", "gem"), Map.entry("plates", "plate"),
            Map.entry("gears", "gear"), Map.entry("rods", "stick"), Map.entry("storage_blocks", "block"), Map.entry("dyes", "dye"), Map.entry("logs", "log"), Map.entry("planks", "plank"));
    /** The numbers of the ore dictionary that a group stands for, by its path, and how many names there were when they were looked up. */
    private static final Map<String, Set<Integer>> ORES = new ConcurrentHashMap<>();
    private static volatile int names;

    /** Forgets what was read. Call after the ore dictionary changed. */
    public static void clear() { READ.clear(); ORES.clear(); }

    /** The names of the ore dictionary that a group stands for, by their numbers. The dictionary knows items by their damage value too. */
    static Set<Integer> ores(ResourceLocation id) {
        if (!id.getNamespace().equals("c")) return Set.of();
        String[] all = OreDictionary.getOreNames();
        // Mods and scripts can add names late.
        if (all.length != names) { ORES.clear(); names = all.length; }
        return ORES.computeIfAbsent(id.getPath(), path -> {
            int slash = path.indexOf('/');
            String family = FAMILIES.get(slash < 0 ? path : path.substring(0, slash)), one = family == null || slash < 0 ? path : family + path.substring(slash + 1).replace("_", "");
            Set<Integer> out = new LinkedHashSet<>();
            for (String name : all) if (name.toLowerCase(Locale.ROOT).equals(one) || slash < 0 && family != null && belongs(name, family)) out.add(OreDictionary.getOreID(name));
            return out;
        });
    }
    private static boolean belongs(String name, String family) { return name.startsWith(family) && name.length() > family.length() && Character.isUpperCase(name.charAt(family.length())); }
    /** The groups a name of the ore dictionary is in: its own, and its family. */
    static Stream<ResourceLocation> groups(String ore) {
        return Stream.concat(Stream.of(ore.toLowerCase(Locale.ROOT)), FAMILIES.entrySet().stream().filter(f -> belongs(ore, f.getValue())).map(Map.Entry::getKey)).map(path -> new ResourceLocation("c", path));
    }
    private static String folder(Registry<?> registry) { return registry.name.getPath(); }
    /** What the files say is in a group, others with a {@code #} before them. Null when there is no file of it. */
    private static @Nullable List<String> values(ResourceLocation id, String folder) {
        String path = "tags/" + folder + "/" + id.getPath() + ".json";
        JsonObject pack = PackFiles.one(id.getNamespace(), path);
        List<String> out = null;
        try (InputStream in = Tags.class.getResourceAsStream("/data/" + id.getNamespace() + "/" + path)) {
            if (in != null) add(out = new ArrayList<>(), new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            if (pack == null) return out;
            if (out == null || pack.has("replace") && pack.get("replace").getAsBoolean()) out = new ArrayList<>();
            add(out, pack);
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("Could not read the group {}", id, e);
        }
        return out;
    }
    private static void add(List<String> to, JsonObject json) {
        if (json.has("values")) for (JsonElement e : json.getAsJsonArray("values")) to.add(e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString());
    }

    /** The ids in a group of something 1.12.2 has no registry for, such as structures. */
    public static Set<String> names(TagKey<?> tag) {
        List<String> values = values(tag.location(), tag.registry().getPath());
        return values == null ? Set.of() : new HashSet<>(values);
    }
    /** The states in a group of blocks. {@code c:ores/iron} is everything the ore dictionary has as {@code oreIron}. */
    public static List<IBlockState> states(TagKey<Block> tag) {
        String path = tag.location().getPath();
        // Every ore there is.
        boolean all = path.equals("ores");
        if (!tag.location().getNamespace().equals("c") || !all && !path.startsWith("ores/")) return members(BuiltInRegistries.BLOCK, tag).stream().map(Block::getDefaultState).toList();
        List<IBlockState> out = new ArrayList<>();
        for (String name : OreDictionary.getOreNames()) {
            if (all ? !name.startsWith("ore") || name.length() < 4 || !Character.isUpperCase(name.charAt(3)) : !name.toLowerCase(Locale.ROOT).equals("ore" + path.substring(5))) continue;
            for (ItemStack s : OreDictionary.getOres(name, false)) {
                Block b = Block.getBlockFromItem(s.getItem());
                if (b != Blocks.AIR) out.add(b.getStateFromMeta(s.getMetadata() == OreDictionary.WILDCARD_VALUE ? 0 : s.getItem().getMetadata(s.getMetadata())));
            }
        }
        return out;
    }

    static <T> boolean known(Registry<T> registry, TagKey<T> tag) {
        if (registry == BuiltInRegistries.ITEM && !ores(tag.location()).isEmpty()) return !members(registry, tag).isEmpty();
        return values(tag.location(), folder(registry)) != null;
    }

    @SuppressWarnings("unchecked")
    static <T> Set<T> members(Registry<T> registry, TagKey<T> tag) {
        Set<?> known = READ.get(tag);
        if (known == null) READ.put(tag, known = read(registry, tag, new HashSet<>()));
        return (Set<T>) known;
    }

    @SuppressWarnings("unchecked")
    private static <T> Set<T> read(Registry<T> registry, TagKey<T> tag, Set<ResourceLocation> open) {
        Set<T> out = new LinkedHashSet<>();
        if (!open.add(tag.location())) return out;
        if (registry == BuiltInRegistries.ITEM) for (int ore : ores(tag.location())) for (ItemStack stack : OreDictionary.getOres(OreDictionary.getOreName(ore), false)) out.add((T) stack.getItem());
        List<String> values = values(tag.location(), folder(registry));
        if (values != null) for (String id : values) {
            if (id.startsWith("#")) out.addAll(read(registry, new TagKey<>(tag.registry(), Ids.parse(id.substring(1))), open));
            else registry.getOptional(Ids.parse(id)).ifPresent(out::add);
        }
        return out;
    }

    static <T> Stream<TagKey<T>> names(Registry<T> registry) {
        if (registry != BuiltInRegistries.ITEM) return Stream.empty();
        return Arrays.stream(OreDictionary.getOreNames()).filter(n -> !OreDictionary.getOres(n, false).isEmpty()).flatMap(Tags::groups).distinct().map(id -> new TagKey<>(registry.name, id));
    }
}

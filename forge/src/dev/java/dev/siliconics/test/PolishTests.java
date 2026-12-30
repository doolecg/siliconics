package dev.siliconics.test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.Updates;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.security.Right;
import dev.siliconics.gear.MapMenu;
import dev.siliconics.making.LithographyRecipe;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.EntityBlock;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Recipe;
import dev.siliconics.mc.RecipeHolder;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tiles;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.nas.RecoveryRecipe;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.overlay.Overlays;
import dev.siliconics.security.AccessMenu;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * Checks that the whole mod hangs together, and the sounds and overlay lines. The completeness tests walk the registries,
 * so a new block or item is covered without being named here. What is left out on purpose is listed with a reason.
 */
public final class PolishTests {
    /** Blocks of the ruins. They are placed by world generation, so their loot is a source of materials. */
    public static final List<String> FOUND_IN_RUINS = new ArrayList<>(List.of("ruined_casing", "ruined_rack", "cracked_screen"));
    /** Items in the creative tab that no recipe or loot gives, and why. */
    public static final Map<String, String> NOT_OBTAINED = new LinkedHashMap<>();
    /** Blocks that do not give themselves back, and why. */
    public static final Map<String, String> NOT_DROPPED = new LinkedHashMap<>();
    static {
        NOT_OBTAINED.put("matter_pellet", "Only the matter condenser makes it, and the matter machines are not counted.");
        NOT_OBTAINED.put("spent_reactor_cell", "The reactor leaves it behind.");
        NOT_DROPPED.put("world_edge", "Nobody can break it, and it has no item.");
        NOT_DROPPED.put("cable", "Has no item. It gives back the cables and parts that are in it.");
        for (String ruin : FOUND_IN_RUINS) NOT_DROPPED.put(ruin, "Breaks into scrap. Silk touch lifts it whole.");
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), C = new BlockPos(14, 1, 10), D = new BlockPos(22, 1, 10);

    private PolishTests() {}

    static void register() {
        SharedGameTests.add("settingsHaveWords", 20, PolishTests::settingsHaveWords);
        SharedGameTests.add("everyItemObtainable", 40, PolishTests::everyItemObtainable);
        SharedGameTests.add("keyGroupsDoNotShareAName", 40, PolishTests::keyGroupsDoNotShareAName);
        SharedGameTests.add("noMissingTexturesOrNames", 40, PolishTests::noMissingTexturesOrNames);
        SharedGameTests.add("everyBlockDropsItself", 40, PolishTests::everyBlockDropsItself);
        SharedGameTests.add("everyScreenOpens", 60, PolishTests::everyScreenOpens);
        SharedGameTests.add("soundsFollowWhatHappens", 200, PolishTests::soundsFollowWhatHappens);
        SharedGameTests.add("everyMachineHasItsOwnHum", 20, PolishTests::everyMachineHasItsOwnHum);
        SharedGameTests.add("speakerSilencesOneBlock", 40, PolishTests::speakerSilencesOneBlock);
        SharedGameTests.add("speakerAsksForRights", 40, PolishTests::speakerAsksForRights);
        SharedGameTests.add("updatesAreReadFromCurseForge", 20, PolishTests::updatesAreReadFromCurseForge);
        SharedGameTests.add("overlayReadsCablesAndPlates", 100, PolishTests::overlayReadsCablesAndPlates);
        SharedGameTests.add("overlayReadsMachines", 200, PolishTests::overlayReadsMachines);
    }

    // ------------------------------------------------------------------ words
    private static void settingsHaveWords(GameTestHelper h) {
        Map<String, String> words = words();
        Set<String> missing = new TreeSet<>();
        for (Config.Option<?> o : Config.all()) {
            String key = "siliconics.config." + o.path, section = "siliconics.configuration." + o.path.substring(0, o.path.lastIndexOf('.'));
            for (String needed : List.of(key, key + ".tooltip", section, section + ".tooltip")) if (!words.containsKey(needed)) missing.add(needed);
        }
        h.assertTrue(missing.isEmpty(), "settings without words: " + missing);
        h.succeed();
    }

    private static Map<String, String> words() {
        Map<String, String> out = new LinkedHashMap<>();
        try (var in = PolishTests.class.getResourceAsStream("/assets/siliconics/lang/en_us.lang")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\r?\n")) if (line.contains("=") && !line.startsWith("#")) out.put(line.substring(0, line.indexOf('=')), line.substring(line.indexOf('=') + 1));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    // ------------------------------------------------------------------ obtaining
    private static void everyItemObtainable(GameTestHelper h) {
        Set<Item> wanted = new HashSet<>();
        Reg.fillTab(stack -> { if (ours(stack.getItem())) wanted.add(stack.getItem()); });
        h.assertTrue(wanted.size() > 50, "the creative tab has only " + wanted.size() + " items");

        Set<Item> have = new HashSet<>();
        BuiltInRegistries.ITEM.stream().forEach(item -> { if (!ours(item)) have.add(item); });
        // The condenser presses it from anything.
        have.add(dev.siliconics.quantum.Quantum.PELLET.get());
        var server = h.getLevel().getMinecraftServer();
        Map<ResourceLocation, List<Item>> tables = new LinkedHashMap<>();
        List<String> chests = new ArrayList<>(List.of("chests/broken_parts"));
        for (String ruin : WorldTests.RUINS) chests.add("chests/" + ruin);
        for (String ruin : FOUND_IN_RUINS) chests.add("blocks/" + ruin);
        // Silk touch lifts the blocks themselves.
        for (String ruin : FOUND_IN_RUINS) have.add(BuiltInRegistries.ITEM.get(Siliconics.id(ruin)));
        for (String table : chests) {
            List<Item> items = new ArrayList<>();
            lootItems(asset("loot_tables/" + table + ".json"), items);
            tables.put(Siliconics.id(table), items);
        }
        tables.values().forEach(have::addAll);

        // The ground holds it.
        have.add(BuiltInRegistries.ITEM.get(Siliconics.id("copper_ore")));
        for (boolean grew = true; grew; ) {
            grew = false;
            for (var e : FurnaceRecipes.instance().getSmeltingList().entrySet()) if (have.contains(e.getKey().getItem())) grew |= have.add(e.getValue().getItem());
            for (RecipeHolder<?> holder : Servers.getRecipeManager(server).getRecipes()) {
                Recipe<?> recipe = holder.value();
                List<Ingredient> needs = new ArrayList<>();
                List<Item> gives = new ArrayList<>();
                if (recipe instanceof LithographyRecipe l) {
                    needs.add(l.input().ingredient());
                    l.second().ifPresent(p -> needs.add(p.ingredient()));
                    if (!have.contains(l.mask().value())) continue;
                    gives.add(l.result().getItem());
                } else if (recipe instanceof RecoveryRecipe r) {
                    needs.add(r.input());
                    r.materials().forEach(m -> needs.add(m.item()));
                    r.results().forEach(result -> gives.add(result.item()));
                } else {
                    recipe.getIngredients().stream().filter(i -> i != Ingredient.EMPTY).forEach(needs::add);
                    ItemStack result = recipe.getResultItem(Servers.registryAccess(server));
                    if (!result.isEmpty()) gives.add(result.getItem());
                    if (needs.isEmpty()) continue;
                }
                if (needs.stream().allMatch(i -> java.util.Arrays.stream(i.getMatchingStacks()).anyMatch(stack -> have.contains(stack.getItem())))) grew |= have.addAll(gives);
            }
        }
        Set<String> missing = new TreeSet<>();
        for (Item item : wanted) {
            String name = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (!have.contains(item) && !NOT_OBTAINED.containsKey(name)) missing.add(name);
        }
        h.assertTrue(missing.isEmpty(), "cannot be obtained: " + missing);
        h.succeed();
    }

    private static boolean ours(Item item) { return BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Siliconics.ID); }

    private static void lootItems(JsonElement json, List<Item> out) {
        if (json.isJsonArray()) json.getAsJsonArray().forEach(e -> lootItems(e, out));
        if (!json.isJsonObject()) return;
        JsonObject o = json.getAsJsonObject();
        if (o.has("type") && o.get("type").getAsString().equals("item") && o.has("name"))
            out.add(BuiltInRegistries.ITEM.get(Ids.parse(o.get("name").getAsString())));
        o.entrySet().forEach(e -> lootItems(e.getValue(), out));
    }

    // ------------------------------------------------------------------ names, models, keys, sounds, tags
    /** The controls screen of the game crashes on two key groups with the same name. */
    private static void keyGroupsDoNotShareAName(GameTestHelper h) {
        Bench b = new Bench(h);
        try (var in = new java.io.BufferedReader(new java.io.InputStreamReader(Siliconics.class.getResourceAsStream("/assets/siliconics/lang/en_us.lang"), java.nio.charset.StandardCharsets.UTF_8))) {
            List<String> names = in.lines().filter(l -> l.startsWith("key.category.")).map(l -> l.substring(l.indexOf('=') + 1)).toList();
            b.check(!names.isEmpty() && names.stream().distinct().count() == names.size(), "key groups: " + names);
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        h.succeed();
    }

    private static void noMissingTexturesOrNames(GameTestHelper h) {
        Map<String, String> words = words();
        Set<String> wrong = new TreeSet<>(), models = new HashSet<>();
        for (Item item : BuiltInRegistries.ITEM.stream().toList()) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!ours(item)) continue;
            named(words, Stacks.getHoverName(Stacks.of(item)), "item " + id.getPath(), wrong);
            // There are no item model definitions here: the model of the item's own name is it.
            String path = "models/item/" + id.getPath() + ".json";
            if (!hasAsset(path)) wrong.add("no item model " + path);
            else models.add(Siliconics.ID + ":item/" + id.getPath());
        }
        for (Block block : BuiltInRegistries.BLOCK.stream().toList()) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(Siliconics.ID)) continue;
            named(words, States.getName(block), "block " + id.getPath(), wrong);
            String path = "blockstates/" + id.getPath() + ".json";
            if (!hasAsset(path)) {
                wrong.add("no block state file " + path);
                continue;
            }
            JsonObject file = asset(path).getAsJsonObject();
            modelsNamed(file, models);
            if (file.has("variants")) for (IBlockState state : block.getBlockState().getValidStates())
                if (file.getAsJsonObject("variants").entrySet().stream().map(Map.Entry::getKey).toList().stream().noneMatch(key -> fits(state, key))) wrong.add("no model for " + state);
        }
        for (String model : models) checkModel(model, wrong);
        sources(words, wrong);
        sounds(words, wrong);
        h.assertTrue(wrong.isEmpty(), wrong.size() + " missing: " + wrong);
        h.succeed();
    }

    private static void named(Map<String, String> words, Component name, String what, Set<String> wrong) {
        String key = Joining.key(name);
        if (key == null) return;
        String words_ = words.get(key);
        if (words_ == null || words_.equals(key)) wrong.add("no name for " + what);
    }

    private static void modelsNamed(JsonElement json, Set<String> out) {
        if (json.isJsonArray()) json.getAsJsonArray().forEach(e -> modelsNamed(e, out));
        if (!json.isJsonObject()) return;
        json.getAsJsonObject().entrySet().forEach(e -> {
            if ((e.getKey().equals("model") || e.getKey().equals("base")) && e.getValue().isJsonPrimitive()) out.add(e.getValue().getAsString());
            else modelsNamed(e.getValue(), out);
        });
    }

    private static boolean fits(IBlockState state, String variant) {
        if (variant.isEmpty() || variant.equals("normal")) return true;
        for (String pair : variant.split(",")) {
            String[] parts = pair.split("=");
            IProperty<?> property = state.getBlock().getBlockState().getProperty(parts[0]);
            if (property == null || !valueName(state, property).equals(parts[1])) return false;
        }
        return true;
    }

    private static <T extends Comparable<T>> String valueName(IBlockState state, IProperty<T> property) { return property.getName(state.getValue(property)); }

    private static void checkModel(String name, Set<String> wrong) {
        ResourceLocation id = Ids.parse(name);
        if (!id.getNamespace().equals(Siliconics.ID)) return;
        String path = "models/" + id.getPath() + ".json";
        if (!hasAsset(path)) {
            wrong.add("no model " + path);
            return;
        }
        JsonObject model = asset(path).getAsJsonObject();
        if (model.has("parent")) checkModel(model.get("parent").getAsString(), wrong);
        if (!model.has("textures")) return;
        model.getAsJsonObject("textures").entrySet().forEach(e -> {
            JsonElement value = e.getValue().isJsonObject() ? e.getValue().getAsJsonObject().get("sprite") : e.getValue();
            if (value == null || value.getAsString().startsWith("#")) return;
            ResourceLocation texture = Ids.parse(value.getAsString());
            if (texture.getNamespace().equals(Siliconics.ID) && !hasAsset("textures/" + texture.getPath() + ".png"))
                wrong.add("no texture " + texture.getPath() + " for " + name);
        });
    }

    /** Words and textures the code asks for by name. Game tests only run in the workspace, so the sources are there. */
    private static void sources(Map<String, String> words, Set<String> wrong) {
        Pattern asked = Pattern.compile("Text\\.of\\(\\s*\"([^\"]+)\"\\s*([,)+?])|\"(siliconics\\.[a-z0-9_.]+)\""),
                texture = Pattern.compile("\"(block/[a-z0-9_]+)\"");
        String code = code();
        for (Matcher m = asked.matcher(code); m.find(); ) {
            String key = m.group(1) != null ? "siliconics." + m.group(1) : m.group(3);
            // The name of a store nobody sees, and a way to die, whose words are under death.attack.
            if (key.equals("siliconics.container") || key.equals("siliconics.world_stopped") && words.containsKey("death.attack." + key)) continue;
            boolean prefix = key.endsWith(".") || key.endsWith("_") || "+".equals(m.group(2)) || "?".equals(m.group(2));
            if (prefix ? words.keySet().stream().noneMatch(k -> k.startsWith(key)) : !words.containsKey(key)) wrong.add("no words for " + key);
        }
        // The doors are parts of the game, whose parts have other names in newer versions.
        for (Matcher m = texture.matcher(code); m.find(); )
            if (!m.group(1).startsWith("block/door_") && !hasAsset("textures/" + m.group(1) + ".png") && !hasAsset("models/" + m.group(1) + ".json")) wrong.add("no texture " + m.group(1));
    }

    private static String code() {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.isDirectory(root.resolve("common/src/main/java"))) root = root.getParent();
        if (root == null) throw new IllegalStateException("the sources are not above the run directory");
        StringBuilder out = new StringBuilder();
        for (String source : List.of("common/src/main/java", "forge/src/main/java")) {
            try (Stream<Path> files = Files.walk(root.resolve(source))) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java") && !f.getFileName().toString().endsWith("Tests.java")).toList())
                    out.append(Files.readString(file)).append('\n');
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return out.toString();
    }

    private static void sounds(Map<String, String> words, Set<String> wrong) {
        JsonObject file = asset("sounds.json").getAsJsonObject();
        Set<String> registered = new TreeSet<>();
        for (ResourceLocation id : ForgeRegistries.SOUND_EVENTS.getKeys()) {
            if (id.getNamespace().equals(Siliconics.ID)) registered.add(id.getPath());
        }
        for (String id : registered) if (!file.has(id)) wrong.add("sounds.json lacks " + id);
        String code = code();
        for (var e : file.entrySet()) {
            if (!registered.contains(e.getKey())) wrong.add("sound not registered: " + e.getKey());
            JsonObject sound = e.getValue().getAsJsonObject();
            if (!sound.has("subtitle") || !words.containsKey(sound.get("subtitle").getAsString())) wrong.add("no subtitle words for " + e.getKey());
            for (JsonElement variant : sound.getAsJsonArray("sounds")) {
                String name = variant.isJsonObject() ? variant.getAsJsonObject().get("name").getAsString() : variant.getAsString();
                ResourceLocation id = Ids.parse(name);
                if (id.getNamespace().equals(Siliconics.ID) && !hasAsset("sounds/" + id.getPath() + ".ogg")) wrong.add("no recording " + name);
            }
            // The cue's own declaration is one mention; a second one is a place that plays it.
            Matcher m = Pattern.compile("\\b" + e.getKey().toUpperCase(java.util.Locale.ROOT) + "\\b").matcher(code);
            if (!(m.find() && m.find())) wrong.add("sound never played: " + e.getKey());
        }
    }

    private static boolean hasAsset(String path) { return PolishTests.class.getResource("/assets/siliconics/" + path) != null; }

    private static JsonElement asset(String path) {
        try (var in = PolishTests.class.getResourceAsStream("/assets/siliconics/" + path)) {
            if (in == null) throw new IllegalStateException("no resource " + path);
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------------ drops
    private static void everyBlockDropsItself(GameTestHelper h) {
        EntityPlayerMP player = join(h, GameType.SURVIVAL);
        BlockPos pos = new BlockPos(16, 2, 16), at = h.absolutePos(pos);
        var level = h.getLevel();
        AxisAlignedBB around = new AxisAlignedBB(at).grow(3);
        Set<String> wrong = new TreeSet<>();
        for (Block block : BuiltInRegistries.BLOCK.stream().toList()) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(Siliconics.ID) || NOT_DROPPED.containsKey(id.getPath())) continue;
            h.setBlock(pos.down(), Blocks.STONE);
            h.setBlock(pos, block.getDefaultState());
            block.onBlockPlacedBy(level, at, level.getBlockState(at), player, ItemStack.EMPTY);
            IBlockState placed = level.getBlockState(at);
            ItemStack tool = ItemStack.EMPTY;
            for (Item item : List.of(Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL)) {
                if (Stacks.isCorrectToolForDrops(Stacks.of(item), placed)) {
                    tool = Stacks.of(item);
                    break;
                }
            }
            if (tool.isEmpty() && States.requiresCorrectToolForDrops(placed)) wrong.add(id.getPath() + " has no tool that harvests it");
            player.setHeldItem(EnumHand.MAIN_HAND, tool);
            player.interactionManager.tryHarvestBlock(at);
            if (States.is(level.getBlockState(at), block)) wrong.add(id.getPath() + " did not break");
            else if (Levels.getEntitiesOfClass(level, EntityItem.class, around, e -> Stacks.is(e.getItem(), States.asItem(block))).isEmpty()) wrong.add(id.getPath() + " did not drop itself");
            Levels.getEntitiesOfClass(level, EntityItem.class, around).forEach(EntityItem::setDead);
            h.setBlock(pos.up(), Blocks.AIR);
            h.setBlock(pos, Blocks.AIR);
        }
        h.assertTrue(wrong.isEmpty(), wrong.toString());
        h.succeed();
    }

    // ------------------------------------------------------------------ screens
    private static void everyScreenOpens(GameTestHelper h) {
        EntityPlayerMP player = join(h, GameType.CREATIVE);
        Bench b = new Bench(h);
        Computer computer = b.computer(A, "ssd");
        h.runAfterDelay(30, () -> {
            var level = h.getLevel();
            BlockPos pos = new BlockPos(16, 1, 16);
            Set<String> wrong = new TreeSet<>();
            int opened = 0;
            for (Block block : BuiltInRegistries.BLOCK.stream().toList()) {
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                if (!id.getNamespace().equals(Siliconics.ID) || !(States.asItem(block) instanceof ItemBlock) || !id.equals(States.asItem(block).getRegistryName())) continue;
                TileEntity be = b.machine(id.getPath(), pos, EnumFacing.NORTH);
                if (be instanceof MenuProvider menu) {
                    try {
                        var made = menu.createMenu(1, player.inventory, player);
                        if (made == null) wrong.add(id.getPath() + " made no menu");
                        else made.detectAndSendChanges();
                        opened++;
                    } catch (RuntimeException e) {
                        wrong.add(id.getPath() + ": " + e);
                    }
                }
                if (be instanceof DeviceHost host) host.devices(d -> opens(player, () -> d.open(player), id.getPath(), wrong));
                h.setBlock(pos.up(), Blocks.AIR);
                h.setBlock(pos, Blocks.AIR);
            }
            h.assertTrue(opened > 8, "only " + opened + " blocks have a screen");
            opened += partScreens(h, b, player, wrong);
            // Screens that belong to no block: items that open one, and those of a network.
            Reg.fillTab(stack -> {
                if (!ours(stack.getItem())) return;
                ItemStack held = stack.copy();
                player.setHeldItem(EnumHand.MAIN_HAND, held);
                String name = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
                if (!(held.getItem() instanceof ItemBlock)) opens(player, () -> Acts.use(held, level, player, EnumHand.MAIN_HAND), name, wrong);
            });
            opens(player, () -> AccessMenu.open(player, computer), "access rights", wrong);
            opens(player, () -> MapMenu.open(player, computer), "network map", wrong);
            h.assertTrue(wrong.isEmpty(), wrong.toString());
            h.succeed();
        });
    }

    /** Runs something that may open a screen, sends the screen's first values, and closes it. */
    private static void opens(EntityPlayerMP player, Runnable action, String what, Set<String> wrong) {
        try {
            action.run();
            if (player.openContainer != player.inventoryContainer) {
                player.openContainer.detectAndSendChanges();
                player.closeScreen();
            }
        } catch (RuntimeException e) {
            wrong.add(what + ": " + e);
        }
    }

    private static int partScreens(GameTestHelper h, Bench b, EntityPlayerMP player, Set<String> wrong) {
        int opened = 0, x = 0;
        for (PartKind kind : PartKind.all()) {
            BlockPos from = new BlockPos(2 + x, 1, 24), to = new BlockPos(2 + x, 1, 29);
            x += 2;
            h.setBlock(from, Blocks.STONE);
            h.setBlock(to, Blocks.STONE);
            String refused = b.cable(from, EnumFacing.SOUTH, to, EnumFacing.NORTH);
            CableEntity cable = b.bundle(from.south());
            if (refused != null || cable == null) {
                wrong.add("no cable for " + kind.id() + ": " + refused);
                continue;
            }
            CablePart part = kind.make().apply(cable, dev.siliconics.core.Side.ALL[EnumFacing.UP.ordinal()]);
            cable.put(part);
            b.networks().attach(cable);
            cable.lookChanged();
            if (part instanceof MenuProvider menu) {
                opens(player, () -> menu.createMenu(1, player.inventory, player).detectAndSendChanges(), kind.id(), wrong);
                opened++;
            }
            opens(player, () -> part.device().open(player), kind.id(), wrong);
        }
        return opened;
    }

    // ------------------------------------------------------------------ sounds
    private static void soundsFollowWhatHappens(GameTestHelper h) {
        List<Sounds.Played> heard = new ArrayList<>();
        Consumer<Sounds.Played> ear = heard::add;
        Sounds.HEARD.add(ear);
        Bench b = new Bench(h);
        BlockPos door = new BlockPos(28, 1, 4);
        Computer spinning = b.computer(A, "hdd"), silent = b.computer(C, "ssd");
        h.setBlock(B, Blocks.STONE);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        b.check(heardAt(h, heard, Sounds.PLUG, B.north()), "no plug sound where the cable went in");
        h.setBlock(door, dev.siliconics.quantum.Quantum.CLEAN_DOOR.get().getDefaultState());
        h.runAfterDelay(30, () -> {
            b.check(heardAt(h, heard, Sounds.POWER_ON, A), "no sound when the computer came on");
            b.check(heardAt(h, heard, Sounds.BOOT, A), "no boot sound");
            b.check(!heardAt(h, heard, Sounds.DOOR, door), "a door that was only placed made a sound");
            dev.siliconics.quantum.Quantum.CLEAN_DOOR.get().toggleDoor(h.getLevel(), h.absolutePos(door), true);
            b.check(heardAt(h, heard, Sounds.DOOR, door), "no door sound");
            var key = b.key("minecraft:cobblestone");
            b.same(b.network(spinning).insert(null, 0, key, 64, true), 64, "items stored on the hard drive");
            b.same(b.network(silent).insert(null, 0, key, 64, true), 64, "items stored on the SSD");
        });
        h.runAfterDelay(60, () -> {
            b.check(heardAt(h, heard, Sounds.DRIVE_SEEK, A), "the hard drive did not tick when written");
            b.check(!heardAt(h, heard, Sounds.DRIVE_SEEK, C), "an SSD ticked");
            spinning.bay().drives().getFirst().fail();
        });
        h.runAfterDelay(100, () -> {
            b.check(heardAt(h, heard, Sounds.DRIVE_FAIL, A), "no sound when the drive failed");
            b.check(heardAt(h, heard, Sounds.ALERT, A), "no alarm when the drive failed");
            CableEntity cable = b.bundle(A.south());
            dev.siliconics.cable.CableBlock.breakPiece(h.getLevel(), cable, new CableEntity.Target(cable.strands().getFirst(), null, 0, cable.shape()), b.player, false);
            b.check(heardAt(h, heard, Sounds.UNPLUG, A.south()), "no sound when the cable was pulled out");
            Sounds.HEARD.remove(ear);
            b.check(!Bench.hums(atLoad(h, C, 1)).contains(Sounds.COMPUTE_LOOP), "a computer at a quarter load is heard to calculate");
            b.check(Bench.hums(atLoad(h, C, 2)).contains(Sounds.COMPUTE_LOOP), "a computer at half load is silent");
            h.succeed();
        });
    }

    /** Only a release for this Minecraft version counts, and the highest of them wins whatever their order. */
    private static void updatesAreReadFromCurseForge(GameTestHelper h) {
        Bench b = new Bench(h);
        String files = """
                {"data":[
                {"id":1,"fileName":"siliconics-neoforge-26.3-9.0.0.jar","releaseType":1,"gameVersions":["Client","NeoForge","26.3"]},
                {"id":2,"fileName":"siliconics-neoforge-26.4.1-8.0.0.jar","releaseType":2,"gameVersions":["NeoForge","26.4.1"]},
                {"id":3,"fileName":"siliconics-neoforge-26.4.1-1.9.0.jar","releaseType":1,"gameVersions":["NeoForge","26.4.1"]},
                {"id":4,"fileName":"siliconics-neoforge-26.4.1-1.10.0.jar","releaseType":1,"gameVersions":["NeoForge","26.4.1"]},
                {"id":5,"fileName":"notes.zip","releaseType":1,"gameVersions":["NeoForge","26.4.1"]}]}""";
        Updates.Update update = Updates.newer(files, "26.4.1", "1.0.0");
        b.check(update != null && update.version().equals("1.10.0") && update.page().endsWith("/files/4"), "wrong update: " + update);
        b.check(Updates.newer(files, "26.4.1", "1.10") == null, "the same version is taken for an update");
        b.check(Updates.newer(files, "26.4.1", "2.0.0") == null, "an older version is taken for an update");
        b.check(Updates.newer("{\"data\":[],\"pagination\":{}}", "26.4.1", "1.0.0") == null, "an empty list gives an update");
        h.succeed();
    }

    /** Each machine at work has a sound that no other machine has, and says nothing at rest. */
    private static void everyMachineHasItsOwnHum(GameTestHelper h) {
        Bench b = new Bench(h);
        Map<Sounds.Cue, String> heard = new java.util.HashMap<>();
        for (String name : List.of("lithography", "scanner", "replicator", "matter_condenser", "fabricator", "memory_reader", "recovery_bench", "world_loader",
                "quantum_sensor", "tunnel_broadcaster", "reactor_core", "dish", "tape_library", "switch_24", "nas_4", "generator", "clean_controller")) {
            Block block = BuiltInRegistries.BLOCK.get(Siliconics.id(name));
            TileEntity be = ((EntityBlock) block).newBlockEntity(h.absolutePos(A), block.getDefaultState());
            b.check(be instanceof Audible, name + " has no sound");
            b.check(Bench.hums((Audible) be).isEmpty(), name + " is heard at rest");
            TileEntity busy = ((EntityBlock) block).newBlockEntity(h.absolutePos(A), block.getDefaultState().withProperty(MachineBlock.LIT, true));
            List<Sounds.Cue> hums = Bench.hums((Audible) busy);
            b.check(!hums.isEmpty(), name + " is silent at work");
            String other = heard.put(hums.getFirst(), name);
            b.check(other == null, name + " sounds like " + other);
        }
        h.succeed();
    }

    /** The speaker in a window silences the block of that window and no other, and the block remembers it. */
    private static void speakerSilencesOneBlock(GameTestHelper h) {
        Bench b = new Bench(h);
        MachineEntity one = (MachineEntity) b.machine("fabricator", A, EnumFacing.NORTH), two = (MachineEntity) b.machine("fabricator", C, EnumFacing.NORTH);
        List<Sounds.Played> heard = new ArrayList<>();
        Consumer<Sounds.Played> ear = heard::add;
        Sounds.HEARD.add(ear);
        Acts.move(b.player, Positions.atCenterOf(h.absolutePos(A)));
        one.open(b.player);
        SyncedMenu menu = (SyncedMenu) b.player.openContainer;
        b.check(menu.speaks() && !menu.muted(), "a new block is silent");
        Bench.press(b.player, -3, buf -> {});
        b.check(menu.muted() && one.muted() && !two.muted(), "the speaker did not silence its own block alone");
        for (BlockPos at : List.of(A, C)) Sounds.play(h.getLevel(), h.absolutePos(at), Sounds.PLUG);
        b.check(!heardAt(h, heard, Sounds.PLUG, A) && heardAt(h, heard, Sounds.PLUG, C), "heard " + heard);
        Sounds.tell(b.player, Sounds.BOOP);
        b.check(heard.stream().noneMatch(p -> p.cue() == Sounds.BOOP), "the window of a silenced block answers aloud");
        b.check(one.getUpdateTag(Levels.registryAccess(h.getLevel())).getBoolean("muted"), "clients are not told");
        NBTTagCompound saved = Tiles.saveWithoutMetadata(one, Levels.registryAccess(h.getLevel()));
        Tiles.loadWithComponents(two, saved, Levels.registryAccess(h.getLevel()));
        b.check(two.muted(), "it is forgotten when the world is saved");
        Bench.press(b.player, -3, buf -> {});
        b.check(!one.muted(), "a second click does not bring the sound back");
        Sounds.HEARD.remove(ear);
        b.player.closeScreen();
        h.succeed();
    }

    /** Somebody who may only look cannot silence a block for everybody else. */
    private static void speakerAsksForRights(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        MachineEntity block = (MachineEntity) b.machine("fabricator", A, EnumFacing.NORTH);
        other.player.setGameType(GameType.SURVIVAL);
        for (Bench who : List.of(b, other)) Acts.move(who.player, Positions.atCenterOf(h.absolutePos(A)));
        h.runAfterDelay(10, () -> {
            long id = block.deviceAt(EnumFacing.UP, 0).id();
            b.networks().setAccess(id, b.networks().access(id).withPlayer(other.player.getUniqueID(), Set.of(Right.VIEW)));
            block.open(other.player);
            SyncedMenu menu = (SyncedMenu) other.player.openContainer;
            b.check(menu.speaks() && !menu.muted() && !menu.mayMute(), "the speaker looks usable to somebody who may only look");
            Bench.press(other.player, -3, buf -> {});
            b.check(!block.muted(), "somebody who may only look silenced the block");
            b.networks().setAccess(id, b.networks().access(id).withPlayer(other.player.getUniqueID(), Set.of(Right.VIEW, Right.MANAGE)));
            b.check(menu.mayMute(), "the speaker stays locked to somebody who may manage");
            Bench.press(other.player, -3, buf -> {});
            b.check(block.muted() && menu.muted(), "somebody who may manage cannot silence the block");
            other.player.closeScreen();
            h.succeed();
        });
    }

    /** The computer as a client has it that was told this load step. */
    private static TowerCase atLoad(GameTestHelper h, BlockPos pos, int step) {
        TowerCase tower = (TowerCase) h.getBlockEntity(pos);
        var registries = Levels.registryAccess(h.getLevel());
        NBTTagCompound tag = Tiles.saveWithoutMetadata(tower, registries);
        tag.setInteger("hum", step);
        Tiles.loadWithComponents(tower, tag, registries);
        return tower;
    }

    private static boolean heardAt(GameTestHelper h, List<Sounds.Played> heard, Sounds.Cue cue, BlockPos pos) {
        BlockPos at = h.absolutePos(pos);
        return heard.stream().anyMatch(p -> p.cue() == cue && p.pos().equals(at));
    }

    // ------------------------------------------------------------------ overlay
    private static void overlayReadsCablesAndPlates(GameTestHelper h) {
        Bench b = new Bench(h);
        EntityPlayerMP owner = join(h, GameType.SURVIVAL), stranger = join(h, GameType.SURVIVAL);
        Computer a = b.computer(A), c = b.computer(B);
        a.rename("Vault");
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        h.runAfterDelay(10, () -> {
            b.networks().setAccess(a.id(), b.networks().access(a.id()).withPlayer(owner.getUniqueID(), EnumSet.allOf(Right.class))
                    .withPlayer(stranger.getUniqueID(), EnumSet.complementOf(EnumSet.of(Right.VIEW))));
            BlockPos run = A.south(3);
            List<Component> seen = lines(h, owner, run);
            b.same(seen.size(), 2, "lines about a cable");
            // Other overlays take the name and the icon from here, as the game itself only knows one block.
            Acts.look(owner, spot(h, run));
            ItemStack piece = Overlays.piece(b.bundle(run), owner);
            b.check(Stacks.is(piece, Bench.stack("cat5e_cable", 1).getItem()), "the piece looked at is " + piece);
            b.check(mentions(Overlays.name(piece), "item.siliconics.cat5e_cable"), "the cable is called " + Overlays.name(piece));
            b.check(mentions(seen.get(0), "siliconics.overlay.speed"), "no speed: " + seen);
            b.check(mentions(seen.get(1), "siliconics.overlay.cable.ends") && mentions(seen.get(1), "Vault"), "the ends are not named: " + seen);
            List<Component> hidden = lines(h, stranger, run);
            b.check(!mentions(hidden.get(1), "Vault"), "a name was shown without the right to view");
            b.check(mentions(hidden.get(1), "siliconics.device.computer"), "the kind of device is not shown: " + hidden);

            CableEntity cable = b.bundle(run);
            var plate = (dev.siliconics.automation.PortPlate) PartKind.byId("port_plate").make().apply(cable, dev.siliconics.core.Side.ALL[EnumFacing.UP.ordinal()]);
            cable.put(plate);
            b.networks().attach(cable);
            for (String card : List.of("item_card", "fluid_card", "power_card", "item_card")) plate.fit(Bench.stack(card, 1));
            List<Component> about = linesAt(h, owner, run, Positions.atLowerCornerOf(h.absolutePos(run)).add(0.5, plateTop(plate), 0.5));
            b.same(about.size(), 3, "lines about a plate with four cards");
            b.check(mentions(about.get(2), "siliconics.overlay.more"), "the rest of the cards are not counted: " + about);
            h.setBlock(C, Blocks.STONE);
            b.check(lines(h, owner, C).isEmpty(), "lines about a block of the game");
            h.succeed();
        });
    }

    /** The height in the block of the highest point of a part on the top side that can be clicked: what reaches into the next block cannot. */
    private static double plateTop(CablePart part) {
        double out = 0;
        for (var box : part.boxes()) out = Math.max(out, dev.siliconics.cable.PartLook.turn(box, part.side).y1() / 16);
        return Math.min(1, out);
    }

    private static void overlayReadsMachines(GameTestHelper h) {
        Bench b = new Bench(h);
        EntityPlayerMP player = join(h, GameType.SURVIVAL);
        Computer computer = b.computer(A, "ssd");
        NasEntity nas = (NasEntity) b.machine("nas_4", B, EnumFacing.NORTH);
        for (int i = 0; i < 3; i++) nas.nas().setInventorySlotContents(i, Bench.stack("hdd", 1));
        b.energy(B);
        b.machine("generator", C, EnumFacing.NORTH);
        BlockPos dish = D, controller = new BlockPos(28, 1, 10), lithography = new BlockPos(22, 1, 20), cryostat = new BlockPos(14, 1, 20);
        b.machine("dish", dish, EnumFacing.NORTH);
        b.machine("clean_controller", controller, EnumFacing.NORTH);
        b.machine("lithography", lithography, EnumFacing.NORTH);
        b.machine("cryostat", cryostat, EnumFacing.NORTH);
        h.runAfterDelay(30, () -> {
            says(h, b, player, A, "siliconics.overlay.running", "siliconics.overlay.temperature");
            b.fine(nas.nas().makeArray(dev.siliconics.core.storage.RaidLevel.RAID5, 0, 1, 2));
        });
        h.runAfterDelay(40, () -> {
            says(h, b, player, B, "siliconics.overlay.nas.healthy");
            b.networks().storage().vault().drive(dev.siliconics.computer.DriveItem.id(nas.nas().getStackInSlot(1))).fail();
        });
        h.runAfterDelay(80, () -> {
            says(h, b, player, B, "siliconics.overlay.nas.degraded", "siliconics.nas.has_failed");
            says(h, b, player, C, "siliconics.overlay.generator.idle", "siliconics.machine.energy");
            says(h, b, player, dish, "siliconics.dish.status.");
            says(h, b, player, dish.up(), "siliconics.dish.status.");
            says(h, b, player, controller, "siliconics.cleanroom.level", "siliconics.cleanroom.fault.");
            says(h, b, player, lithography, "siliconics.matter.status.idle", "siliconics.machine.energy");
            says(h, b, player, cryostat.up(), "siliconics.cryostat.no_shell", "siliconics.frame.missing_shell");
            computer.switched(false);
            says(h, b, player, A, "siliconics.overlay.off");
            h.succeed();
        });
    }

    /** Checks that the lines about a block start with these keys, or hold them further on, and are at most three. */
    private static void says(GameTestHelper h, Bench b, EntityPlayerMP player, BlockPos pos, String... keys) {
        List<Component> lines = lines(h, player, pos);
        b.check(lines.size() <= Overlays.MOST, "more than " + Overlays.MOST + " lines: " + lines);
        for (String key : keys) b.check(lines.stream().anyMatch(l -> mentions(l, key)), "no " + key + " about " + pos + ": " + lines);
    }

    private static List<Component> lines(GameTestHelper h, EntityPlayerMP player, BlockPos pos) { return linesAt(h, player, pos, spot(h, pos)); }
    /** The middle of the top of the first cable here. */
    private static Vec3d spot(GameTestHelper h, BlockPos pos) {
        BlockPos at = h.absolutePos(pos);
        CableEntity cable = h.getLevel().getTileEntity(at) instanceof CableEntity c ? c : null;
        Vec3d spot = Positions.atCenterOf(at);
        if (cable != null && !cable.strands().isEmpty()) {
            var box = cable.strands().getFirst().boxes().getFirst().bounds();
            spot = new Vec3d(at.getX() + (box.x0() + box.x1()) / 32, at.getY() + box.y1() / 16, at.getZ() + (box.z0() + box.z1()) / 32);
        }
        return spot;
    }

    /** As Jade asks: with the player looking straight down on a spot of the block. */
    private static List<Component> linesAt(GameTestHelper h, EntityPlayerMP player, BlockPos pos, Vec3d spot) {
        Acts.move(player, spot.x, spot.y + 1, spot.z);
        return Overlays.lines(player, new BlockHitResult(spot, EnumFacing.UP, h.absolutePos(pos), false));
    }

    /** Whether a line, or anything put into it, is this translation key or literal text. A key may be given by its start. */
    private static boolean mentions(Component line, String what) { return mentions(line.vanilla(), what); }
    private static boolean mentions(ITextComponent line, String what) {
        if (!(line instanceof TextComponentTranslation t)) return line.getUnformattedText().equals(what);
        if (what.endsWith(".") ? t.getKey().startsWith(what) : t.getKey().equals(what)) return true;
        for (Object arg : t.getFormatArgs()) if (arg instanceof ITextComponent c && mentions(c, what)) return true;
        return false;
    }

    // ------------------------------------------------------------------ players
    /** A player with a name of their own who takes the mod's messages. */
    private static EntityPlayerMP join(GameTestHelper h, GameType mode) {
        EntityPlayerMP player = Joining.player(h.getLevel(), "p" + UUID.randomUUID().toString().substring(0, 8));
        Joining.join(player);
        player.setGameType(mode);
        Acts.move(player, Positions.atCenterOf(h.absolutePos(new BlockPos(16, 2, 30))));
        return player;
    }
}

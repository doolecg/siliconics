package dev.siliconics.test;

import dev.siliconics.Siliconics;
import dev.siliconics.computer.Part;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.world.Milestones;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class WorldTests {
    private WorldTests() {}

    private static final List<String> RUINS = List.of("office", "server_room", "radio_hut", "buried_data_centre");
    private static final List<String> RUIN_BLOCKS = List.of("ruined_rack", "ruined_casing", "cracked_screen");
    private static final List<String> BROKEN = List.of("broken_cpu", "broken_ram", "broken_board", "broken_psu", "broken_drive");
    private static final List<String> VANILLA_CHESTS = List.of("chests/simple_dungeon", "chests/abandoned_mineshaft", "chests/stronghold_corridor", "chests/stronghold_crossing", "chests/stronghold_library");

    /** Advancement to the items it cannot do without. An empty list means it needs no item of ours. */
    private static final Map<String, List<String>> ADVANCEMENTS = new LinkedHashMap<>();
    static {
        ADVANCEMENTS.put("root", List.of());
        ADVANCEMENTS.put("first_chip", List.of("chip_basic"));
        ADVANCEMENTS.put("first_cable", List.of("cat5e_cable"));
        ADVANCEMENTS.put("first_computer", List.of("tower_case"));
        ADVANCEMENTS.put("first_terminal", List.of("terminal"));
        ADVANCEMENTS.put("raid_survived", List.of());
        ADVANCEMENTS.put("advanced_chip", List.of("chip_advanced"));
        ADVANCEMENTS.put("elite_chip", List.of("chip_elite"));
        ADVANCEMENTS.put("relay", List.of());
        ADVANCEMENTS.put("entangled_link", List.of());
        ADVANCEMENTS.put("clean_room", List.of());
        ADVANCEMENTS.put("quantum_chip", List.of("chip_quantum"));
        ADVANCEMENTS.put("first_qpu", List.of("qpu"));
        ADVANCEMENTS.put("ruins_found", List.of());
    }

    static void register() {
        SharedGameTests.add("lootTablesLoad", 100, WorldTests::lootTablesLoad);
        SharedGameTests.add("fluidsLeaveBlocksStanding", 20, WorldTests::fluidsLeaveBlocksStanding);
        SharedGameTests.add("ruinsPlaceWithoutErrors", 100, WorldTests::ruinsPlaceWithoutErrors);
        SharedGameTests.add("ruinBlocksDropScrap", 100, WorldTests::ruinBlocksDropScrap);
        SharedGameTests.add("structuresAreRegistered", 100, WorldTests::structuresAreRegistered);
        SharedGameTests.add("ruinsCanBeLocated", 100, WorldTests::ruinsCanBeLocated);
        SharedGameTests.add("advancementsLoad", 100, WorldTests::advancementsLoad);
        SharedGameTests.add("milestonesCompleteAdvancements", 100, WorldTests::milestonesCompleteAdvancements);
        SharedGameTests.add("vanillaChestsHoldBrokenParts", 100, WorldTests::vanillaChestsHoldBrokenParts);
    }

    private static boolean registered(String item) { return BuiltInRegistries.ITEM.containsKey(Siliconics.id(item)); }

    private static ResourceKey<LootTable> table(Identifier id) { return ResourceKey.create(Registries.LOOT_TABLE, id); }

    /** Rolls a chest table many times and returns everything that came out. */
    private static List<ItemStack> roll(GameTestHelper h, Identifier id, int times) {
        LootTable table = h.getLevel().getServer().reloadableRegistries().getLootTable(table(id));
        h.assertTrue(table != LootTable.EMPTY, "no loot table " + id);
        LootParams params = new LootParams.Builder(h.getLevel())
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(new BlockPos(1, 1, 1))))
                .create(LootContextParamSets.CHEST);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < times; i++) table.getRandomItems(params, out::add);
        return out;
    }

    private static Set<Identifier> ids(List<ItemStack> stacks) {
        Set<Identifier> out = new LinkedHashSet<>();
        stacks.forEach(s -> out.add(BuiltInRegistries.ITEM.getKey(s.getItem())));
        return out;
    }

    private static void lootTablesLoad(GameTestHelper h) {
        for (String ruin : RUINS) {
            List<ItemStack> got = roll(h, Siliconics.id("chests/" + ruin), 200);
            h.assertTrue(!got.isEmpty(), ruin + " chests are always empty");
            Set<Identifier> items = ids(got);
            for (String broken : BROKEN) {
                if (registered(broken)) h.assertTrue(items.contains(Siliconics.id(broken)), ruin + " chests never hold " + broken);
            }
            int working = 0;
            for (ItemStack s : got) {
                PartSpec part = Part.of(h.getLevel().registryAccess(), s);
                if (part == null) continue;
                h.assertTrue(part.tier() <= 2, ruin + " chests hold a part above workstation tier: " + s.getItem());
                working++;
            }
            h.assertTrue(working > 0, ruin + " chests never hold a working part");
            if (ruin.equals("office")) {
                List<Identifier> starter = List.of("motherboard", "cpu_dual", "ram_4", "hdd", "psu", "cooler").stream()
                        .filter(WorldTests::registered).map(Siliconics::id).toList();
                for (int i = 0; i < 20; i++) {
                    Set<Identifier> chest = ids(roll(h, Siliconics.id("chests/office"), 1));
                    h.assertTrue(chest.containsAll(starter), "an office chest is missing a starter part");
                }
            } else {
                h.assertTrue(working < got.size() / 8, ruin + " chests hold working parts too often: " + working + " of " + got.size());
            }
        }
        for (String block : RUIN_BLOCKS) {
            h.assertTrue(h.getLevel().getServer().reloadableRegistries().getLootTable(table(Siliconics.id("blocks/" + block))) != LootTable.EMPTY, "no loot table for " + block);
        }
        if (BROKEN.stream().anyMatch(WorldTests::registered)) h.assertTrue(!roll(h, Siliconics.id("chests/broken_parts"), 50).isEmpty(), "the table of broken parts gives nothing");
        h.succeed();
    }

    private static CompoundTag read(GameTestHelper h, Identifier template) {
        Identifier file = Identifier.fromNamespaceAndPath(template.getNamespace(), "structure/" + template.getPath() + ".nbt");
        try (InputStream in = h.getLevel().getServer().getResourceManager().getResourceOrThrow(file).open()) {
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        } catch (IOException e) {
            throw new IllegalStateException("cannot read " + file, e);
        }
    }

    /** The game turns a block or property it does not know into air or the default without a word, so look at the file itself. */
    private static void checkPalette(GameTestHelper h, Identifier template) {
        ListTag palette = read(h, template).getListOrEmpty("palette");
        h.assertTrue(!palette.isEmpty(), template + " has no blocks");
        for (int i = 0; i < palette.size(); i++) {
            CompoundTag entry = palette.getCompoundOrEmpty(i);
            String name = entry.getStringOr("Name", "");
            var block = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(name));
            h.assertTrue(!name.isEmpty() && block.isPresent(), template + " holds an unknown block: " + entry);
            CompoundTag properties = entry.getCompoundOrEmpty("Properties");
            for (String key : properties.keySet()) {
                var property = block.get().getStateDefinition().getProperty(key);
                h.assertTrue(property != null && property.getValue(properties.getStringOr(key, "")).isPresent(), template + " gives " + name + " a property it does not have: " + key);
            }
        }
    }

    private static List<Identifier> templates(String ruin) {
        return List.of(Siliconics.id("ruins/" + ruin + "_1"), Siliconics.id("ruins/" + ruin + "_2"));
    }

    /** 26.2 washes away any block that does not stop movement, unless it takes fluids in itself. None of ours may go. */
    private static void fluidsLeaveBlocksStanding(GameTestHelper h) {
        List<String> washed = BuiltInRegistries.BLOCK.entrySet().stream()
                .filter(e -> e.getKey().identifier().getNamespace().equals(Siliconics.ID))
                .filter(e -> e.getValue().getStateDefinition().getPossibleStates().stream()
                        .anyMatch(s -> !s.blocksMotion() && !(s.getBlock() instanceof LiquidBlockContainer) && !(s.getBlock() instanceof LiquidBlock) && !(s.getBlock() instanceof DoorBlock)))
                .map(e -> e.getKey().identifier().getPath()).sorted().toList();
        h.assertTrue(washed.isEmpty(), "water and lava would wash away: " + washed);
        h.succeed();
    }

    private static void ruinsPlaceWithoutErrors(GameTestHelper h) {
        BlockPos corner = h.absolutePos(new BlockPos(1, 1, 1));
        for (String ruin : RUINS) {
            for (Identifier id : templates(ruin)) {
                checkPalette(h, id);
                StructureTemplate template = h.getLevel().getStructureManager().get(id).orElse(null);
                h.assertTrue(template != null, "no template " + id);
                var size = template.getSize();
                h.assertTrue(size.getX() <= 30 && size.getY() <= 15 && size.getZ() <= 30, id + " is too big for the test platform: " + size);
                h.assertTrue(template.placeInWorld(h.getLevel(), corner, corner, new StructurePlaceSettings(), h.getLevel().getRandom(), 2), id + " did not place");
                int chests = 0, scrap = 0;
                for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
                    Identifier block = BuiltInRegistries.BLOCK.getKey(h.getLevel().getBlockState(pos).getBlock());
                    if (block.getNamespace().equals(Siliconics.ID)) scrap++;
                    // Barrels are furniture and stay empty. Chests are what a player comes for.
                    if (h.getLevel().getBlockState(pos).is(Blocks.CHEST) && h.getLevel().getBlockEntity(pos) instanceof RandomizableContainer chest) {
                        chests++;
                        var key = chest.getLootTable();
                        h.assertTrue(key != null, id + " has a chest with no loot table");
                        h.assertValueEqual(key.identifier(), Siliconics.id("chests/" + ruin), "loot table of a chest in " + id);
                    }
                }
                h.assertTrue(chests > 0, id + " has no chest");
                h.assertTrue(scrap > 0, id + " has no ruin block");
                // Loot tables are taken off first, or removing a chest would spill its loot.
                for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
                    if (h.getLevel().getBlockEntity(pos) instanceof RandomizableContainer chest) chest.setLootTable(null);
                    h.getLevel().removeBlockEntity(pos);
                    h.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
        }
        h.succeed();
    }

    private static void ruinBlocksDropScrap(GameTestHelper h) {
        BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
        ItemStack pickaxe = new ItemStack(Items.IRON_PICKAXE);
        ItemStack silk = new ItemStack(Items.IRON_PICKAXE);
        silk.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        for (String name : RUIN_BLOCKS) {
            Block block = BuiltInRegistries.BLOCK.getOptional(Siliconics.id(name)).orElse(null);
            h.assertTrue(block != null, "no block " + name);
            List<ItemStack> drops = new ArrayList<>();
            for (int i = 0; i < 300; i++) drops.addAll(Block.getDrops(block.defaultBlockState(), h.getLevel(), at, null, null, pickaxe));
            Set<Identifier> items = ids(drops);
            h.assertTrue(items.contains(Identifier.withDefaultNamespace("iron_nugget")), name + " drops no iron nuggets");
            h.assertTrue(!items.contains(Siliconics.id(name)), name + " drops itself without silk touch");
            for (String scrap : List.of("copper_wire", "broken_board", "broken_drive")) {
                if (registered(scrap) && (scrap.equals("copper_wire") || name.equals("ruined_rack"))) h.assertTrue(items.contains(Siliconics.id(scrap)), name + " never drops " + scrap);
            }
            int broken = 0;
            for (ItemStack s : drops) if (BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().startsWith("broken_")) broken += s.getCount();
            h.assertTrue(broken < 100, name + " drops a broken part more than sometimes: " + broken + " in 300");
            List<ItemStack> whole = Block.getDrops(block.defaultBlockState(), h.getLevel(), at, null, null, silk);
            h.assertTrue(whole.size() == 1 && whole.getFirst().is(block.asItem()), "silk touch does not lift " + name + " whole: " + whole);
        }
        h.succeed();
    }

    private static <T> Registry<T> registry(GameTestHelper h, ResourceKey<Registry<T>> key) {
        return (Registry<T>) h.getLevel().registryAccess().lookupOrThrow(key);
    }

    private static Structure structure(GameTestHelper h, String ruin) {
        Structure s = registry(h, Registries.STRUCTURE).getValue(Siliconics.id(ruin));
        h.assertTrue(s != null, "no structure " + ruin);
        return s;
    }

    private static RandomSpreadStructurePlacement placement(GameTestHelper h, String ruin) {
        StructureSet set = registry(h, Registries.STRUCTURE_SET).getValue(Siliconics.id(ruin));
        h.assertTrue(set != null, "no structure set " + ruin);
        h.assertTrue(set.structures().size() == 1 && set.structures().getFirst().structure().value() == structure(h, ruin), "the set " + ruin + " does not place its own structure");
        h.assertTrue(set.placement() instanceof RandomSpreadStructurePlacement, ruin + " is not spread at random");
        return (RandomSpreadStructurePlacement) set.placement();
    }

    private static void generatesIn(GameTestHelper h, String ruin, ResourceKey<Biome> biome, boolean wanted) {
        Holder<Biome> holder = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        h.assertTrue(structure(h, ruin).biomes().contains(holder) == wanted, ruin + (wanted ? " does not generate in " : " must not generate in ") + biome.identifier());
    }

    private static void structuresAreRegistered(GameTestHelper h) {
        for (String ruin : RUINS) {
            h.assertTrue(placement(h, ruin).spacing() >= 32, ruin + " is more common than a pillager outpost");
            h.assertTrue(registry(h, Registries.TEMPLATE_POOL).getValue(Siliconics.id("ruins/" + ruin)) != null, "no template pool for " + ruin);
        }
        h.assertTrue(placement(h, "buried_data_centre").spacing() > placement(h, "server_room").spacing(), "the data centre is not the rarest");
        for (String ruin : List.of("office", "server_room")) {
            for (var biome : List.of(Biomes.PLAINS, Biomes.FOREST, Biomes.DESERT, Biomes.SAVANNA, Biomes.TAIGA)) generatesIn(h, ruin, biome, true);
            generatesIn(h, ruin, Biomes.OCEAN, false);
            generatesIn(h, ruin, Biomes.NETHER_WASTES, false);
        }
        generatesIn(h, "radio_hut", Biomes.WINDSWEPT_HILLS, true);
        generatesIn(h, "radio_hut", Biomes.WINDSWEPT_SAVANNA, true);
        generatesIn(h, "radio_hut", Biomes.DESERT, false);
        generatesIn(h, "buried_data_centre", Biomes.PLAINS, true);
        generatesIn(h, "buried_data_centre", Biomes.OCEAN, true);
        generatesIn(h, "buried_data_centre", Biomes.NETHER_WASTES, false);
        h.succeed();
    }

    /** The same search as /locate, run on a normal overworld generator without making a world. */
    private static void ruinsCanBeLocated(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        var biomes = MultiNoiseBiomeSource.createFromPreset(access.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        var generator = new NoiseBasedChunkGenerator(biomes, access.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD));
        LevelHeightAccessor height = LevelHeightAccessor.create(-64, 384);
        for (long seed : new long[] {1L, 8675309L}) {
            RandomState random = RandomState.create(generator.generatorSettings().value(), access.lookupOrThrow(Registries.NOISE), seed);
            for (String ruin : RUINS) {
                Structure structure = structure(h, ruin);
                RandomSpreadStructurePlacement spread = placement(h, ruin);
                BlockPos found = nearest(h, ruin, structure, spread, seed, generator, biomes, random, height);
                h.assertTrue(found != null, "no " + ruin + " within 6000 blocks with seed " + seed);
                if (ruin.equals("buried_data_centre")) h.assertTrue(found.getY() < 40, "the data centre is not underground: " + found);
            }
        }
        h.succeed();
    }

    private static @Nullable BlockPos nearest(GameTestHelper h, String ruin, Structure structure, RandomSpreadStructurePlacement spread, long seed,
                                              NoiseBasedChunkGenerator generator, MultiNoiseBiomeSource biomes, RandomState random, LevelHeightAccessor height) {
        int spacing = spread.spacing(), regions = 6000 / 16 / spacing;
        for (int r = 0; r <= regions; r++) {
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != r) continue;
                    ChunkPos chunk = spread.getPotentialStructureChunk(seed, x * spacing, z * spacing);
                    var start = structure.generate(registry(h, Registries.STRUCTURE).wrapAsHolder(structure), net.minecraft.world.level.Level.OVERWORLD,
                            h.getLevel().registryAccess(), generator, biomes, random,
                            h.getLevel().getStructureManager(), seed, chunk, 0, height, structure.biomes()::contains);
                    if (start.isValid()) return start.getBoundingBox().getCenter();
                }
            }
        }
        return null;
    }

    private static List<AdvancementHolder> ours(GameTestHelper h) {
        return h.getLevel().getServer().getAdvancements().getAllAdvancements().stream().filter(a -> a.id().getNamespace().equals(Siliconics.ID)).toList();
    }

    private static void advancementsLoad(GameTestHelper h) {
        var loaded = h.getLevel().getServer().getAdvancements();
        for (var expected : ADVANCEMENTS.entrySet()) {
            if (expected.getValue().stream().allMatch(WorldTests::registered)) h.assertTrue(loaded.get(Siliconics.id(expected.getKey())) != null, "no advancement " + expected.getKey());
        }
        for (AdvancementHolder a : ours(h)) {
            h.assertTrue(ADVANCEMENTS.containsKey(a.id().getPath()), "unexpected advancement " + a.id());
            var display = a.value().display().orElse(null);
            h.assertTrue(display != null, a.id() + " is not shown");
            for (var line : List.of(display.getTitle(), display.getDescription())) {
                h.assertTrue(line.getContents() instanceof TranslatableContents t && Language.getInstance().has(t.getKey()), a.id() + " has a line without words: " + line);
            }
            h.assertTrue(display.getIcon().item().value() != Items.AIR, a.id() + " has no icon");
            Set<Identifier> seen = new LinkedHashSet<>();
            AdvancementHolder top = a;
            while (top.value().parent().isPresent()) {
                h.assertTrue(seen.add(top.id()), a.id() + " is its own ancestor");
                Identifier parent = top.value().parent().get();
                top = loaded.get(parent);
                h.assertTrue(top != null, a.id() + " hangs from a missing advancement " + parent);
            }
            h.assertValueEqual(top.id(), Siliconics.id("root"), "the root above " + a.id());
        }
        h.succeed();
    }

    private static void milestonesCompleteAdvancements(GameTestHelper h) {
        Bench b = new Bench(h);
        var advancements = h.getLevel().getServer().getAdvancements();
        for (String id : List.of(Milestones.RAID_SURVIVED, Milestones.RELAY, Milestones.ENTANGLED_LINK, Milestones.CLEAN_ROOM)) {
            AdvancementHolder holder = advancements.get(Siliconics.id(id));
            h.assertTrue(holder != null, "no advancement " + id);
            h.assertTrue(!b.player.getAdvancements().getOrStartProgress(holder).isDone(), id + " is done before anything happened");
            Milestones.reached(b.player, "something_else");
            h.assertTrue(!b.player.getAdvancements().getOrStartProgress(holder).isDone(), id + " is done by another event");
            Milestones.reached(b.player, id);
            h.assertTrue(b.player.getAdvancements().getOrStartProgress(holder).isDone(), id + " is not done after its event");
        }
        h.succeed();
    }

    private static boolean isBroken(Identifier id) { return id.getNamespace().equals(Siliconics.ID) && id.getPath().startsWith("broken_"); }

    private static void vanillaChestsHoldBrokenParts(GameTestHelper h) {
        boolean any = BROKEN.stream().anyMatch(WorldTests::registered);
        for (String chest : VANILLA_CHESTS) {
            Set<Identifier> got = ids(roll(h, Identifier.withDefaultNamespace(chest), 300));
            for (String broken : BROKEN) {
                if (registered(broken)) h.assertTrue(got.contains(Siliconics.id(broken)), chest + " never holds " + broken);
            }
            h.assertTrue(got.stream().anyMatch(id -> id.getNamespace().equals("minecraft")), chest + " lost its own loot");
        }
        h.assertTrue(roll(h, Identifier.withDefaultNamespace("chests/igloo_chest"), 300).stream().noneMatch(s -> isBroken(BuiltInRegistries.ITEM.getKey(s.getItem()))), "broken parts turn up in an igloo");
        // While another package still owns the broken parts there is nothing to see, only that the chests roll.
        if (!any) Siliconics.LOG.warn("Broken parts are not registered, so their place in vanilla chests was not checked");
        h.succeed();
    }
}

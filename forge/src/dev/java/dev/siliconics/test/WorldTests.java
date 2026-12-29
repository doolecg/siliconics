package dev.siliconics.test;

import dev.siliconics.Siliconics;
import dev.siliconics.computer.Part;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Holder;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Registry;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.world.Milestones;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.advancements.Advancement;
import net.minecraft.init.Biomes;
import net.minecraft.init.Enchantments;
import net.minecraft.tileentity.TileEntityLockableLoot;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.template.PlacementSettings;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTable;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import org.jspecify.annotations.Nullable;

final class WorldTests {
    private WorldTests() {}

    static final List<String> RUINS = List.of("office", "server_room", "radio_hut", "buried_data_centre");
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
        SharedGameTests.add("ruinsPlaceWithoutErrors", 100, WorldTests::ruinsPlaceWithoutErrors);
        SharedGameTests.add("ruinBlocksDropScrap", 100, WorldTests::ruinBlocksDropScrap);
        SharedGameTests.add("structuresAreRegistered", 100, WorldTests::structuresAreRegistered);
        SharedGameTests.add("advancementsLoad", 100, WorldTests::advancementsLoad);
        SharedGameTests.add("milestonesCompleteAdvancements", 100, WorldTests::milestonesCompleteAdvancements);
        SharedGameTests.add("vanillaChestsHoldBrokenParts", 100, WorldTests::vanillaChestsHoldBrokenParts);
    }

    private static boolean registered(String item) { return BuiltInRegistries.ITEM.containsKey(Siliconics.id(item)); }

    private static LootTable table(GameTestHelper h, ResourceLocation id) { return h.getLevel().getLootTableManager().getLootTableFromLocation(id); }

    private static List<ItemStack> roll(GameTestHelper h, ResourceLocation id, int times) {
        LootTable table = table(h, id);
        h.assertTrue(table != LootTable.EMPTY_LOOT_TABLE, "no loot table " + id);
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < times; i++) out.addAll(table.generateLootForPools(h.getLevel().rand, new LootContext.Builder(h.getLevel()).build()));
        return out;
    }

    private static Set<ResourceLocation> ids(List<ItemStack> stacks) {
        Set<ResourceLocation> out = new LinkedHashSet<>();
        stacks.forEach(s -> out.add(BuiltInRegistries.ITEM.getKey(s.getItem())));
        return out;
    }

    private static void lootTablesLoad(GameTestHelper h) {
        for (String ruin : RUINS) {
            List<ItemStack> got = roll(h, Siliconics.id("chests/" + ruin), 200);
            h.assertTrue(!got.isEmpty(), ruin + " chests are always empty");
            Set<ResourceLocation> items = ids(got);
            for (String broken : BROKEN) {
                if (registered(broken)) h.assertTrue(items.contains(Siliconics.id(broken)), ruin + " chests never hold " + broken);
            }
            int working = 0;
            for (ItemStack s : got) {
                PartSpec part = Part.of(Levels.registryAccess(h.getLevel()), s);
                if (part == null) continue;
                h.assertTrue(part.tier() <= 2, ruin + " chests hold a part above workstation tier: " + s.getItem());
                working++;
            }
            h.assertTrue(working > 0, ruin + " chests never hold a working part");
            if (ruin.equals("office")) {
                List<ResourceLocation> starter = List.of("motherboard", "cpu_dual", "ram_4", "hdd", "psu", "cooler").stream()
                        .filter(WorldTests::registered).map(Siliconics::id).toList();
                for (int i = 0; i < 20; i++) {
                    Set<ResourceLocation> chest = ids(roll(h, Siliconics.id("chests/office"), 1));
                    h.assertTrue(chest.containsAll(starter), "an office chest is missing a starter part");
                }
            } else {
                h.assertTrue(working < got.size() / 8, ruin + " chests hold working parts too often: " + working + " of " + got.size());
            }
        }
        for (String block : RUIN_BLOCKS) {
            h.assertTrue(table(h, Siliconics.id("blocks/" + block)) != LootTable.EMPTY_LOOT_TABLE, "no loot table for " + block);
        }
        if (BROKEN.stream().anyMatch(WorldTests::registered)) h.assertTrue(!roll(h, Siliconics.id("chests/broken_parts"), 50).isEmpty(), "the table of broken parts gives nothing");
        h.succeed();
    }

    /** The class that builds the ruins is not for others to use, so it is asked by its names. */
    private static Object asked(String method, Class<?>[] of, Object on, Object... with) {
        try {
            Class<?> worldgen = Class.forName("dev.siliconics.forge.Worldgen");
            var m = (on == null ? worldgen : on.getClass()).getDeclaredMethod(method, of);
            m.setAccessible(true);
            return m.invoke(on, with);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void ruinsPlaceWithoutErrors(GameTestHelper h) {
        BlockPos corner = h.absolutePos(new BlockPos(1, 1, 1));
        for (String ruin : RUINS) for (int shape = 1; shape <= 2; shape++) {
            String id = ruin + "_" + shape;
            Template template = (Template) asked("template", new Class<?>[] {String.class}, null, id);
            BlockPos size = template.getSize();
            h.assertTrue(size.getX() <= 30 && size.getY() <= 15 && size.getZ() <= 30, id + " is too big for the test platform: " + size);
            template.addBlocksToWorld(h.getLevel(), corner, new PlacementSettings(), 2);
            int chests = 0, scrap = 0;
            for (BlockPos pos : BlockPos.getAllInBox(corner, corner.add(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
                ResourceLocation block = BuiltInRegistries.BLOCK.getKey(h.getLevel().getBlockState(pos).getBlock());
                if (block.getNamespace().equals(Siliconics.ID)) scrap++;
                // Barrels are furniture and stay empty, and here they are chests too. A chest with loot is what a player comes for.
                if (h.getLevel().getTileEntity(pos) instanceof TileEntityLockableLoot chest && chest.getLootTable() != null) {
                    chests++;
                    h.assertValueEqual(chest.getLootTable(), Siliconics.id("chests/" + ruin), "loot table of a chest in " + id);
                }
            }
            h.assertTrue(chests > 0, id + " has no chest");
            h.assertTrue(scrap > 0, id + " has no ruin block");
            // Loot tables are taken off first, or removing a chest would spill its loot.
            for (BlockPos pos : BlockPos.getAllInBox(corner, corner.add(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
                if (h.getLevel().getTileEntity(pos) instanceof TileEntityLockableLoot chest) chest.setLootTable(null, 0);
                h.getLevel().removeTileEntity(pos);
                h.getLevel().setBlockState(pos, Blocks.AIR.getDefaultState(), 2 | 16);
            }
        }
        h.succeed();
    }

    private static void ruinBlocksDropScrap(GameTestHelper h) {
        BlockPos at = h.absolutePos(new BlockPos(2, 1, 2));
        ItemStack pickaxe = Stacks.of(Items.IRON_PICKAXE);
        ItemStack silk = Stacks.of(Items.IRON_PICKAXE);
        silk.addEnchantment(Enchantments.SILK_TOUCH, 1);
        for (String name : RUIN_BLOCKS) {
            Block block = BuiltInRegistries.BLOCK.getOptional(Siliconics.id(name)).orElse(null);
            h.assertTrue(block != null, "no block " + name);
            List<ItemStack> drops = new ArrayList<>();
            for (int i = 0; i < 300; i++) drops.addAll(States.getDrops(block.getDefaultState(), h.getLevel(), at, null, null, pickaxe));
            Set<ResourceLocation> items = ids(drops);
            h.assertTrue(items.contains(Ids.vanilla("iron_nugget")), name + " drops no iron nuggets");
            h.assertTrue(!items.contains(Siliconics.id(name)), name + " drops itself without silk touch");
            for (String scrap : List.of("copper_wire", "broken_board", "broken_drive")) {
                if (registered(scrap) && (scrap.equals("copper_wire") || name.equals("ruined_rack"))) h.assertTrue(items.contains(Siliconics.id(scrap)), name + " never drops " + scrap);
            }
            int broken = 0;
            for (ItemStack s : drops) if (BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().startsWith("broken_")) broken += s.getCount();
            h.assertTrue(broken < 100, name + " drops a broken part more than sometimes: " + broken + " in 300");
            List<ItemStack> whole = States.getDrops(block.getDefaultState(), h.getLevel(), at, null, null, silk);
            h.assertTrue(whole.size() == 1 && Stacks.is(whole.getFirst(), States.asItem(block)), "silk touch does not lift " + name + " whole: " + whole);
        }
        h.succeed();
    }

    @SuppressWarnings("unchecked")
    private static Object ruin(String name) {
        try {
            var all = Class.forName("dev.siliconics.forge.Worldgen").getDeclaredField("RUINS");
            all.setAccessible(true);
            return ((List<Object>) all.get(null)).stream().filter(r -> asked("name", new Class<?>[0], r).equals(name)).findFirst().orElseThrow(() -> new Failure("no ruin " + name));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
    private static int spacing(String ruin) { return (Integer) asked("spacing", new Class<?>[0], ruin(ruin)); }
    private static void generatesIn(GameTestHelper h, String ruin, Biome biome, boolean wanted) {
        h.assertTrue(asked("likes", new Class<?>[] {Biome.class}, ruin(ruin), biome).equals(wanted), ruin + (wanted ? " does not generate in " : " must not generate in ") + biome.getRegistryName());
    }

    private static void structuresAreRegistered(GameTestHelper h) {
        for (String ruin : RUINS) h.assertTrue(spacing(ruin) >= 32, ruin + " is more common than a village");
        h.assertTrue(spacing("buried_data_centre") > spacing("server_room"), "the data centre is not the rarest");
        for (String ruin : List.of("office", "server_room")) {
            for (Biome biome : List.of(Biomes.PLAINS, Biomes.FOREST, Biomes.DESERT, Biomes.SAVANNA, Biomes.TAIGA)) generatesIn(h, ruin, biome, true);
            generatesIn(h, ruin, Biomes.OCEAN, false);
        }
        generatesIn(h, "radio_hut", Biomes.EXTREME_HILLS, true);
        generatesIn(h, "radio_hut", Biomes.MUTATED_SAVANNA, true);
        generatesIn(h, "radio_hut", Biomes.DESERT, false);
        generatesIn(h, "buried_data_centre", Biomes.PLAINS, true);
        generatesIn(h, "buried_data_centre", Biomes.OCEAN, true);
        h.succeed();
    }

    private static List<Advancement> ours(GameTestHelper h) {
        List<Advancement> out = new ArrayList<>();
        for (Advancement a : h.getLevel().getMinecraftServer().getAdvancementManager().getAdvancements()) if (a.getId().getNamespace().equals(Siliconics.ID) && !a.getId().getPath().startsWith("recipes/")) out.add(a);
        return out;
    }

    private static void advancementsLoad(GameTestHelper h) {
        var loaded = h.getLevel().getMinecraftServer().getAdvancementManager();
        for (var expected : ADVANCEMENTS.entrySet()) {
            if (expected.getValue().stream().allMatch(WorldTests::registered)) h.assertTrue(loaded.getAdvancement(Siliconics.id(expected.getKey())) != null, "no advancement " + expected.getKey());
        }
        for (Advancement a : ours(h)) {
            h.assertTrue(ADVANCEMENTS.containsKey(a.getId().getPath()), "unexpected advancement " + a.getId());
            var display = a.getDisplay();
            h.assertTrue(display != null, a.getId() + " is not shown");
            for (var line : List.of(display.getTitle(), display.getDescription())) {
                h.assertTrue(line instanceof TextComponentTranslation t && Acts.hasWords(t.getKey()), a.getId() + " has a line without words: " + line);
            }
            Advancement top = a;
            while (top.getParent() != null) top = top.getParent();
            h.assertValueEqual(top.getId(), Siliconics.id("root"), "the root above " + a.getId());
        }
        h.succeed();
    }

    private static void milestonesCompleteAdvancements(GameTestHelper h) {
        Bench b = new Bench(h);
        var advancements = h.getLevel().getMinecraftServer().getAdvancementManager();
        for (String id : List.of(Milestones.RAID_SURVIVED, Milestones.RELAY, Milestones.ENTANGLED_LINK, Milestones.CLEAN_ROOM)) {
            Advancement holder = advancements.getAdvancement(Siliconics.id(id));
            h.assertTrue(holder != null, "no advancement " + id);
            h.assertTrue(!b.player.getAdvancements().getProgress(holder).isDone(), id + " is done before anything happened");
            Milestones.reached(b.player, "something_else");
            h.assertTrue(!b.player.getAdvancements().getProgress(holder).isDone(), id + " is done by another event");
            Milestones.reached(b.player, id);
            h.assertTrue(b.player.getAdvancements().getProgress(holder).isDone(), id + " is not done after its event");
        }
        h.succeed();
    }

    private static boolean isBroken(ResourceLocation id) { return id.getNamespace().equals(Siliconics.ID) && id.getPath().startsWith("broken_"); }

    private static void vanillaChestsHoldBrokenParts(GameTestHelper h) {
        boolean any = BROKEN.stream().anyMatch(WorldTests::registered);
        for (String chest : VANILLA_CHESTS) {
            Set<ResourceLocation> got = ids(roll(h, Ids.vanilla(chest), 300));
            for (String broken : BROKEN) {
                if (registered(broken)) h.assertTrue(got.contains(Siliconics.id(broken)), chest + " never holds " + broken);
            }
            h.assertTrue(got.stream().anyMatch(id -> id.getNamespace().equals("minecraft")), chest + " lost its own loot");
        }
        h.assertTrue(roll(h, Ids.vanilla("chests/igloo_chest"), 300).stream().noneMatch(s -> isBroken(BuiltInRegistries.ITEM.getKey(s.getItem()))), "broken parts turn up in an igloo");
        // While another package still owns the broken parts there is nothing to see, only that the chests roll.
        if (!any) Siliconics.LOG.warn("Broken parts are not registered, so their place in vanilla chests was not checked");
        h.succeed();
    }
}

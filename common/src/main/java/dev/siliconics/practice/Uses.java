package dev.siliconics.practice;

import static dev.siliconics.practice.Builder.Y;
import static dev.siliconics.practice.Builder.at;
import static dev.siliconics.practice.Builder.card;
import static dev.siliconics.practice.Builder.fine;
import static dev.siliconics.practice.Builder.side;
import static dev.siliconics.practice.Builder.stack;

import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.Filter;
import dev.siliconics.automation.Mode;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.LayState;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.core.CableType;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.energy.EnergyStore;
import dev.siliconics.far.LinkEntity;
import dev.siliconics.far.Links;
import dev.siliconics.making.Lithography;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.platform.Buffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The right side of the street: twelve things to use the mod for. Every bay has a small network of its own, and counts its places from its left end. */
final class Uses {
    private final Stations s;

    Uses(Stations s) { this.s = s; }

    private static final BlockPos GEN = at(0), TOWER = at(1), SWITCH = at(3), SCREEN = at(4);

    /** A generator, a computer, a switch and a terminal, which is what most of these run on. {@code drives} go into the computer. */
    private void network(String... drives) {
        s.fuel(GEN);
        s.machine("tower_case", TOWER);
        s.parts(TOWER, "motherboard_workstation", "cpu_octo", "cooler", "psu", "ram_16", null);
        for (int i = 0; i < drives.length; i++) s.put(TOWER, Computer.SATA + i, drives[i], 1);
        s.put(TOWER, Computer.OS, "hdd", 1);
        s.put(TOWER, Computer.PCIE, "nic_10g", 1);
        s.machine("switch_24", SWITCH);
        s.machine("crafting_terminal", SCREEN);
        s.power(side(GEN, Direction.NORTH), side(TOWER, Direction.NORTH), side(SWITCH, Direction.NORTH));
        s.data(CableType.CAT6A, 11, side(TOWER, Direction.EAST), side(SWITCH, Direction.WEST));
        s.data(CableType.CAT6A, 4, side(SWITCH, Direction.NORTH), side(SCREEN, Direction.NORTH));
        s.sign(1, "small_network", 4);
    }
    /** A cable from the switch to the top of a block, which gets a port plate. */
    private void join(BlockPos block, int colour) { s.data(CableType.CAT6A, colour, side(SWITCH, Direction.UP), side(block, Direction.UP)); }
    /** The same from the back of the switch, for the far ones, so that they do not run in front of the others. */
    private void joinFar(BlockPos block, int colour) { s.data(CableType.CAT6A, colour, side(SWITCH, Direction.NORTH), side(block, Direction.UP)); }
    /** The same with a name for jobs to call it by. */
    private void host(BlockPos block, int colour, String name) {
        join(block, colour);
        s.plate(block).device().rename(name);
    }
    private CardSettings mode(Mode mode, String... samples) { return CardSettings.DEFAULT.withMode(mode).withFilter(java.util.Arrays.stream(samples).map(s::key).toList()); }
    private void job(int number, String... lines) { ((Computer) s.device(TOWER)).tasks().write(number, String.join("\n", lines)); }

    // ------------------------------------------------------------------ a computer that runs jobs
    private static final BlockPos CHEST = at(6), FURNACE = at(8), LIGHT = at(10), BUTTON = at(11);
    void jobs() {
        network("ssd");
        s.chest(CHEST);
        s.stand(Blocks.FURNACE, FURNACE);
        s.stand(Blocks.REDSTONE_LAMP, LIGHT);
        s.stand(Blocks.IRON_BLOCK, BUTTON);
        s.stand(Blocks.STONE_BUTTON, BUTTON.south());
        host(CHEST, 13, "chest1");
        host(FURNACE, 14, "furnace1");
        host(LIGHT, 1, "lamp1");
        host(BUTTON, 5, "button1");
        job(0, "# Delivery", "when signal button1 do", "  move 16 bread from store to chest1", "  if failed then", "    warn No bread left", "  end", "end");
        job(1, "# Low on bread", "every 5 seconds do", "  if bread in store < 100 then", "    signal lamp1 on", "    warn Bread runs low", "  else", "    signal lamp1 off", "  end", "end");
        job(2, "# Furnace", "every 5 seconds do", "  keep 16 raw_iron in furnace1:top", "  keep 8 coal in furnace1:north", "  move all iron_ingot from furnace1:bottom to store", "end");
        job(3, "# Torches", "every 10 seconds do", "  keep 32 torch in chest1", "end");
        job(4, "# Clear the chest", "every 90 seconds do", "  move all bread from chest1 to store", "end");
        job(5, "# Greeting", "when computer starts do", "  echo Good morning", "end");
        job(6, "# New day", "every day at 6:30 do", "  echo A new day", "end");
        job(7, "# Once a week", "every week on day 1 at 8:00 do", "  warn Look after the farm", "end");
        s.high(1, "jobs_computer", 4);
        s.sign(6, "jobs_chest", 4);
        s.sign(8, "jobs_furnace", 4);
        s.sign(10, "jobs_lamp", 4);
        s.book(12, "jobs_book", 3);
    }

    // ------------------------------------------------------------------ four furnaces on one ore chest
    void ore() {
        network("ssd");
        BlockPos in = at(6), out = at(11);
        s.chest(in);
        for (int i = 0; i < 14; i++) s.put(in, i, "minecraft:" + (i < 7 ? "raw_iron" : i < 11 ? "raw_gold" : "raw_copper"), 64);
        s.chest(out);
        join(in, 13);
        s.plate(in).fit(card("item_card", mode(Mode.IMPORT), "stack_module", "speed_module"));
        for (int x = 7; x <= 10; x++) {
            BlockPos furnace = at(x);
            s.stand(Blocks.FURNACE, furnace);
            join(furnace, 14);
            s.plate(furnace).fit(card("item_card", mode(Mode.STOCK, "raw_iron", "raw_gold", "raw_copper").withAmount(8).withOrder(CardSettings.Order.RANDOM).withSide(Optional.of(Direction.UP)), "stack_module"));
            s.plate(furnace).fit(card("item_card", mode(Mode.STOCK, "coal").withAmount(8).withSide(Optional.of(s.on(Direction.EAST)))));
            s.plate(furnace).fit(card("item_card", mode(Mode.IMPORT).withSide(Optional.of(Direction.DOWN)), "stack_module"));
        }
        joinFar(out, 10);
        s.plate(out).fit(card("item_card", mode(Mode.STOCK, "iron_ingot", "gold_ingot", "copper_ingot").withAmount(64), "stack_module"));
        s.sign(6, "ore_chest", 3);
        s.sign(8, "ore_furnaces", 4);
        s.sign(11, "ore_ingots", 4);
        s.book(12, "ore_book", 2);
    }

    // ------------------------------------------------------------------ a chest that sorts itself
    /** What goes into the barrels, one row each. The barrel for wood has tags instead. */
    private static final String[][] SORTS = {
            {"iron_ingot", "gold_ingot", "copper_ingot", "raw_iron", "raw_gold", "raw_copper"},
            {},
            {"cobblestone", "stone", "dirt", "gravel", "sand"},
            {"bread", "apple", "carrot", "potato", "wheat"},
            {"coal", "redstone", "lapis_lazuli", "diamond", "emerald"}};
    private static final int WOOD = 1;
    private static ItemStack filtered(CardSettings settings, String... tags) {
        ItemStack filter = stack("advanced_filter", 1), out = card("item_card", settings);
        new Filter(java.util.Arrays.stream(tags).map(Filter.Line::of).toList(), false, false).write(filter);
        CardItem.setModules(out, List.of(filter));
        return out;
    }
    void sorting() {
        network("ssd");
        BlockPos in = at(6);
        s.chest(in, "iron_ingot", 40, "oak_log", 64, "bread", 24, "cobblestone", 64, "diamond", 5, "raw_copper", 30, "apple", 12, "dirt", 64, "stick", 20, "redstone", 48, "string", 17, "bone", 9, "carrot", 33, "gold_ingot", 11,
                "coal", 64, "spruce_log", 32, "gravel", 40, "arrow", 26);
        join(in, 13);
        s.plate(in).fit(card("item_card", mode(Mode.IMPORT), "stack_module"));
        for (int i = 0; i < SORTS.length; i++) {
            BlockPos barrel = at(8 + 2 * i);
            s.stand(Blocks.BARREL, barrel);
            if (i < 2) join(barrel, 10); else joinFar(barrel, 10);
            // Ahead of the drive in the computer, which gets what no barrel wants.
            CardSettings store = mode(Mode.STORE, SORTS[i]).withPriority(10);
            s.plate(barrel).fit(i == WOOD ? filtered(store, "#minecraft:logs", "#minecraft:planks", "#forge:rods/wooden") : card("item_card", store));
            s.sign(8 + 2 * i, "sort_" + (i + 1), 2);
        }
        s.sign(6, "sorting_chest", 4);
        s.book(18, "sorting_book", 3);
    }

    // ------------------------------------------------------------------ a farm that picks itself
    void farm() {
        network("ssd");
        for (int x = 6; x <= 10; x++) {
            BlockPos cane = at(x);
            s.fill(Blocks.SAND, cane.below(), cane.below());
            s.fill(Blocks.WATER, cane.offset(0, -1, 1), cane.offset(0, -1, 1));
            s.fill(Blocks.SUGAR_CANE, cane, cane.above());
            s.placePlate(cane.above(2), Direction.DOWN);
            s.data(CableType.CAT6A, 13, side(SWITCH, Direction.UP), side(cane.above(), Direction.UP));
            s.plate(cane.above(2), Direction.DOWN).fit(card("world_card", mode(Mode.IMPORT, "sugar_cane")));
        }
        s.foot(7, "farm_plates", 4);
        s.foot(9, "farm_cane", 4);
        s.book(12, "farm_book", 2);
    }

    // ------------------------------------------------------------------ drives that never run out
    void endless() {
        network("ssd");
        BlockPos nas = at(5), more = at(6), chest = at(8), furnace = at(10);
        s.machine("nas_4", nas);
        String[] drives = {"water_drive", "lava_drive", "cobblestone_drive"};
        for (int i = 0; i < drives.length; i++) s.put(nas, i, drives[i], 1);
        // The lava and the cobblestone drive draw 200 W each.
        s.fuel(more);
        s.power(side(SWITCH, Direction.NORTH), side(nas, Direction.NORTH), side(more, Direction.NORTH));
        s.data(CableType.CAT6A, 5, side(nas, Direction.NORTH), side(SWITCH, Direction.NORTH));
        s.chest(chest);
        s.stand(Blocks.FURNACE, furnace);
        join(chest, 7);
        join(furnace, 14);
        s.plate(chest).fit(card("item_card", mode(Mode.STOCK, "cobblestone").withAmount(27 * 64), "stack_module"));
        s.plate(furnace).fit(card("item_card", mode(Mode.STOCK, "cobblestone").withAmount(16).withSide(Optional.of(Direction.UP))));
        s.plate(furnace).fit(card("item_card", mode(Mode.STOCK, "coal").withAmount(8).withSide(Optional.of(s.on(Direction.EAST)))));
        s.plate(furnace).fit(card("item_card", mode(Mode.IMPORT).withSide(Optional.of(Direction.DOWN))));
        s.chest(at(12), "bucket", 16);
        s.sign(5, "endless_drives", 4);
        s.sign(8, "endless_chest", 4);
        s.sign(10, "endless_furnace", 4);
        s.sign(12, "endless_buckets", 4);
        s.book(13, "endless_book", 3);
    }

    // ------------------------------------------------------------------ water from a spring
    void water() {
        // Without a drive for it, all the water has to go into the tanks.
        network();
        BlockPos spring = at(7);
        basin(6, 8);
        s.fill(Blocks.WATER, at(6), at(8));
        s.placePlate(spring.above(), Direction.DOWN);
        s.data(CableType.CAT6A, 9, side(SWITCH, Direction.UP), side(spring, Direction.UP));
        s.plate(spring.above(), Direction.DOWN).fit(card("world_card", mode(Mode.IMPORT), "speed_module"));
        for (int y = 0; y < 3; y++) for (int z = -1; z <= 0; z++) for (int x = 10; x <= 11; x++) s.machine("fluid_tank", new BlockPos(x, Y + y, z));
        s.data(CableType.CAT6A, 3, side(SWITCH, Direction.UP), side(at(10).above(1), Direction.WEST));
        s.sign(7, "water_spring", 4);
        s.high(10, "water_tanks", 4);
        s.book(12, "water_book", 2);
    }
    /** Glass round a row of open places, so that what is in them stays there and can be seen. */
    private void basin(int from, int to) {
        s.fill(Blocks.GLASS, new BlockPos(from - 1, Y, -1), new BlockPos(to + 1, Y, 1));
        s.fill(Blocks.AIR, at(from), at(to));
    }

    // ------------------------------------------------------------------ cobblestone into matter
    void matter() {
        network("ssd");
        // Water falls down the hole beside the empty place, so it never gets to the lava. The lava runs up to it and turns to cobblestone.
        BlockPos water = at(6), hole = at(7), stone = at(8), lava = at(9), condenser = at(12);
        basin(6, 9);
        s.fill(Blocks.AIR, hole.below(), hole.below());
        s.fill(Blocks.COBBLESTONE, stone, stone);
        s.fill(Blocks.WATER, water, water);
        s.fill(Blocks.LAVA, lava, lava);
        s.placePlate(stone.above(), Direction.DOWN);
        s.data(CableType.CAT6A, 7, side(SWITCH, Direction.UP), side(stone, Direction.UP));
        s.plate(stone.above(), Direction.DOWN).fit(card("world_card", mode(Mode.IMPORT, "cobblestone"), "speed_module", "speed_module", "speed_module", "speed_module"));
        s.machine("matter_condenser", condenser);
        for (int x = 11; x <= 13; x += 2) s.fuel(at(x));
        // It has no data socket, so a cable makes no plate at it.
        s.placePlate(condenser.above(), Direction.DOWN);
        host(condenser, 10, "condenser1");
        job(0, "# Use what is left over", "every 5 seconds do", "  if cobblestone in store > 1000 then", "    move 64 cobblestone from store to condenser1:top", "  end", "  move all matter_pellet from condenser1:bottom to store", "end");
        s.sign(8, "matter_stone", 4);
        s.sign(12, "matter_condenser", 4);
        s.book(14, "matter_book", 2);
    }

    // ------------------------------------------------------------------ a wall that shows what is stored
    private static final int SHOW_Y = Y + 1, SHOW_FROM = 6;
    private static final String[] SHOWN = {"iron_ingot", "gold_ingot", "diamond", "redstone", "emerald"};
    void storage() {
        network();
        BlockPos nas = at(5), end = at(12);
        s.machine("nas_8", nas);
        for (int i = 0; i < 6; i++) s.put(nas, i, "hdd_64", 1);
        s.machine("switch_8", end);
        s.power(side(SWITCH, Direction.NORTH), side(nas, Direction.NORTH), side(end, Direction.NORTH));
        s.data(CableType.CAT6A, 5, side(nas, Direction.NORTH), side(SWITCH, Direction.NORTH));
        List<LayState.Point> way = new ArrayList<>(List.of(side(end, Direction.UP)));
        for (int x = SHOW_FROM + 5; x >= SHOW_FROM; x--) way.add(new LayState.Point(new BlockPos(x, SHOW_Y, -1), Optional.empty(), 0.5));
        way.add(side(SWITCH, Direction.UP));
        s.data(CableType.CAT6A, 0, way.toArray(LayState.Point[]::new));
        s.chest(at(8), "siliconics:portable_terminal", 1);
        s.sign(5, "storage_nas", 4);
        s.sign(8, "storage_displays", 4);
        s.sign(11, "storage_wall", 4);
        s.book(14, "storage_book", 2);
    }

    // ------------------------------------------------------------------ a drive that failed
    void repair() {
        network();
        BlockPos nas = at(5), spares = at(7), monitor = at(9), bench = at(11);
        s.machine("nas_4", nas);
        for (int i = 0; i < 3; i++) s.put(nas, i, "hdd_16", 1);
        s.power(side(SWITCH, Direction.NORTH), side(nas, Direction.NORTH), side(bench, Direction.NORTH));
        s.data(CableType.CAT6A, 5, side(nas, Direction.NORTH), side(SWITCH, Direction.NORTH));
        s.chest(spares, "siliconics:hdd_16", 1);
        s.machine("warning_monitor", monitor);
        s.data(CableType.CAT6A, 0, side(monitor, Direction.NORTH), side(SWITCH, Direction.UP));
        s.machine("recovery_bench", bench);
        s.sign(5, "repair_nas", 4);
        s.sign(7, "repair_spares", 4);
        s.sign(9, "repair_monitor", 3);
        s.sign(11, "repair_bench", 4);
        s.book(12, "repair_book", 3);
    }

    // ------------------------------------------------------------------ channels
    void channels() {
        // Without a drive for items, what a card may not send on stays where it is.
        network();
        BlockPos mixed = at(6), stone = at(8), sand = at(10), other = at(12);
        for (BlockPos chest : List.of(mixed, stone, sand, other)) s.chest(chest);
        for (int slot = 0; slot < 27; slot++) s.container(mixed).setItem(slot, new net.minecraft.world.item.ItemStack(slot % 2 == 0 ? Blocks.COBBLESTONE : Blocks.SAND, 64));
        join(mixed, 0);
        join(stone, BLUE);
        join(sand, ORANGE);
        join(other, RED);
        s.plate(stone).fit(card("item_card", channel(Mode.EXPORT, "cobblestone", BLUE)));
        s.plate(sand).fit(card("item_card", channel(Mode.EXPORT, "sand", ORANGE)));
        // It asks for stone too, but no card on red gives any.
        s.plate(other).fit(card("item_card", channel(Mode.EXPORT, "cobblestone", RED)));
        s.plate(mixed).fit(card("item_card", channel(Mode.IMPORT, "cobblestone", BLUE), "stack_module", "stack_module"));
        s.plate(mixed).fit(card("item_card", channel(Mode.IMPORT, "sand", ORANGE), "stack_module", "stack_module"));
        s.sign(6, "channels_mixed", 4);
        s.sign(8, "channels_stone", 3);
        s.sign(10, "channels_sand", 3);
        s.sign(12, "channels_other", 4);
        s.book(13, "channels_book", 4);
    }
    private static final int ORANGE = 1, BLUE = 11, RED = 14;
    /** Channel 1 has the first dye, because 0 stands for all of them. */
    private CardSettings channel(Mode mode, String sample, int dye) { return mode(mode, sample).withVlan(dye + 1); }

    // ------------------------------------------------------------------ power
    void power() {
        BlockPos bank = at(5), making = at(8), bench = at(10);
        for (int x = 0; x < 3; x++) s.fuel(at(x));
        for (BlockPos part : List.of(bank, bank.east(), bank.above(), bank.east().above())) s.machine("battery_bank", part);
        // Half full, because three generators would take days to raise the level behind its window.
        Buffer charge = ((EnergyStore) s.entity(bank)).energy();
        charge.insert(charge.capacity() / 2, true);
        s.machine("lithography", making);
        s.machine("recovery_bench", bench);
        s.power(side(at(0), Direction.NORTH), side(at(1), Direction.NORTH), side(at(2), Direction.NORTH), side(bank, Direction.NORTH), side(making, Direction.NORTH), side(bench, Direction.NORTH));
        Lithography m = (Lithography) s.entity(making);
        s.put(making, Lithography.WAFER, "wafer", 64);
        s.put(making, Lithography.EXTRA, "minecraft:redstone", 64);
        s.put(making, Lithography.MASK, "mask_basic", 1);
        for (int i = 0; i < 2; i++) {
            m.upgrades().setItem(i, stack("speed_module", 1));
            m.upgrades().setItem(i + 2, stack("efficiency_module", 1));
        }
        s.sign(1, "power_generators", 4);
        s.sign(5, "power_bank", 4);
        s.sign(8, "power_modules", 4);
        s.sign(10, "power_bench", 3);
        s.book(12, "power_book", 2);
    }

    // ------------------------------------------------------------------ a chest in another dimension
    private static final BlockPos LINK = at(8), FAR_CHEST = new BlockPos(8, 60, 8);
    void nether() {
        network("ssd");
        ServerLevel there = s.level.getServer().getLevel(Level.NETHER);
        s.run("execute in minecraft:the_nether run forceload add 0 0");
        there.getChunk(0, 0);
        for (BlockPos at : BlockPos.betweenClosed(FAR_CHEST.offset(-3, -1, -3), FAR_CHEST.offset(3, 3, 3))) {
            boolean inside = Math.abs(at.getX() - FAR_CHEST.getX()) < 3 && Math.abs(at.getZ() - FAR_CHEST.getZ()) < 3 && at.getY() >= FAR_CHEST.getY() && at.getY() < FAR_CHEST.getY() + 3;
            there.setBlockAndUpdate(at, (inside ? Blocks.AIR : Blocks.POLISHED_BLACKSTONE_BRICKS).defaultBlockState());
        }
        there.setBlockAndUpdate(FAR_CHEST, Blocks.CHEST.defaultBlockState());
        Container chest = (Container) there.getBlockEntity(FAR_CHEST);
        Object[] items = {"quartz", 64, "glowstone_dust", 64, "netherite_scrap", 12, "blaze_rod", 32, "magma_cream", 16};
        for (int i = 0; i < items.length; i += 2) chest.setItem(i / 2, stack("minecraft:" + items[i], (int) items[i + 1]));
        s.machine("entangled_link", LINK);
        fine(Links.bind(s.p, (LinkEntity) s.entity(LINK), Links.targetOf(there, FAR_CHEST)));
        join(LINK, 2);
        s.plate(LINK).fit(card("item_card", mode(Mode.STORE)));
        // A window on a piece of the Nether.
        s.fill(Blocks.NETHERRACK, new BlockPos(6, Y - 1, -6), new BlockPos(10, Y + 4, -4));
        s.fill(Blocks.AIR, new BlockPos(7, Y, -5), new BlockPos(9, Y + 3, -4));
        s.fill(Blocks.GLOWSTONE, new BlockPos(7, Y + 4, -5), new BlockPos(9, Y + 4, -4));
        s.fill(Blocks.CRIMSON_NYLIUM, new BlockPos(7, Y - 1, -5), new BlockPos(9, Y - 1, -4));
        s.fill(Blocks.CRIMSON_STEM, new BlockPos(7, Y, -5), new BlockPos(7, Y + 3, -5));
        s.fill(Blocks.CRIMSON_FUNGUS, new BlockPos(9, Y, -4), new BlockPos(9, Y, -4));
        s.fill(Blocks.CRIMSON_ROOTS, new BlockPos(8, Y, -5), new BlockPos(8, Y, -5));
        s.fill(Blocks.NETHER_QUARTZ_ORE, new BlockPos(8, Y + 2, -6), new BlockPos(9, Y + 2, -6));
        s.fill(Blocks.OBSIDIAN, new BlockPos(6, Y, -3), new BlockPos(10, Y + 4, -3));
        s.fill(Blocks.GLASS, new BlockPos(7, Y, -3), new BlockPos(9, Y + 3, -3));
        s.high(8, "nether_link", 4);
        s.book(12, "nether_book", 2);
    }

    // ------------------------------------------------------------------ what needs the networks to have settled
    void fill() {
        s.into("storage");
        Nas shown = ((NasEntity) s.entity(at(5))).nas();
        fine(shown.makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5));
        s.into("repair");
        fine(((NasEntity) s.entity(at(5))).nas().makeArray(RaidLevel.RAID5, 0, 1, 2));
    }
    private void into(String bay, Object... items) {
        s.into(bay);
        s.into(s.device(TOWER).network(), items);
    }
    void stock() {
        into("jobs", "bread", 130, "raw_iron", 500, "coal", 300, "torch", 200);
        into("ore", "coal", 600);
        into("endless", "coal", 2_000);
        into("matter", "cobblestone", 900);
        into("storage", "iron_ingot", 12_000, "gold_ingot", 3_400, "diamond", 640, "redstone", 25_000, "emerald", 180, "cobblestone", 90_000, "oak_log", 5_000, "coal", 8_000);
        into("repair", "iron_ingot", 2_000, "gold_ingot", 500, "diamond", 64);
        // It fails with items on it, and nothing is lost.
        Nas nas = ((NasEntity) entityIn("repair", at(5))).nas();
        s.networks.storage().vault().drive(DriveItem.id(nas.getItem(0))).fail();
        s.into("storage");
        for (int i = 0; i < SHOWN.length + 1; i++) {
            BlockPos on = new BlockPos(SHOW_FROM + i, SHOW_Y, -1);
            s.use(stack(i < SHOWN.length ? "item_display" : "wifi_ap", 1), on, Direction.SOUTH);
        }
    }
    private Object entityIn(String bay, BlockPos at) {
        s.into(bay);
        return s.entity(at);
    }
    void show() {
        s.into("storage");
        for (int i = 0; i < SHOWN.length; i++) {
            BlockPos at = new BlockPos(SHOW_FROM + i, SHOW_Y, -1), on = s.on(at);
            Direction front = s.on(Direction.SOUTH);
            if (!(s.entity(at) instanceof CableEntity c) || !((Object) c.part(front) instanceof CablePart part)) throw new IllegalStateException("no part at " + at);
            part.use(s.p, stack("minecraft:" + SHOWN[i], 1), new BlockHitResult(Vec3.atCenterOf(on), front, on, false));
        }
    }
}

package dev.siliconics.test;

import dev.siliconics.Hooks;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Side;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.gear.Router;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.RunInfo;
import dev.siliconics.rack.Battery;
import dev.siliconics.rack.PatchMenu;
import dev.siliconics.rack.PatchPanel;
import dev.siliconics.rack.Rack;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.rack.RackLook;
import dev.siliconics.rack.RackMenu;
import dev.siliconics.rack.UnitType;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class RackTests {
    private RackTests() {}

    static void register() {
        SharedGameTests.add("rackNeedsBothBlocks", 60, RackTests::rackNeedsBothBlocks);
        SharedGameTests.add("breakingRackDropsUnitsIntact", 80, RackTests::breakingRackDropsUnitsIntact);
        SharedGameTests.add("stripFeedsAllUnits", 120, RackTests::stripFeedsAllUnits);
        SharedGameTests.add("rackLetsGoOfPlayersWhoLeft", 40, RackTests::rackLetsGoOfPlayersWhoLeft);
        SharedGameTests.add("rackShowsChargeOfBattery", 40, RackTests::rackShowsChargeOfBattery);
        SharedGameTests.add("batteryCoversPowerCut", 200, RackTests::batteryCoversPowerCut);
        SharedGameTests.add("emptyUnitKeepsSettings", 60, RackTests::emptyUnitKeepsSettings);
        SharedGameTests.add("crafterGivesBackContents", 100, RackTests::crafterGivesBackContents);
        SharedGameTests.add("unitKeepsDrivesWhenMoved", 80, RackTests::unitKeepsDrivesWhenMoved);
        SharedGameTests.add("orderWaitsForUnitTakenOut", 400, RackTests::orderWaitsForUnitTakenOut);
        SharedGameTests.add("rackKeepsCablesApart", 60, RackTests::rackKeepsCablesApart);
        SharedGameTests.add("leadsJoinUnits", 80, RackTests::leadsJoinUnits);
        SharedGameTests.add("leadsComeBack", 60, RackTests::leadsComeBack);
        SharedGameTests.add("clicksFindUnitsAndEntries", 60, RackTests::clicksFindUnitsAndEntries);
        SharedGameTests.add("serverInRackCraftsLikeTower", 120, RackTests::serverInRackCraftsLikeTower);
        SharedGameTests.add("nasInRackKeepsArray", 200, RackTests::nasInRackKeepsArray);
        SharedGameTests.add("packedNasKeepsBackups", 120, RackTests::packedNasKeepsBackups);
        SharedGameTests.add("computerWearMarksStorageDirty", 100, RackTests::computerWearMarksStorageDirty);
        SharedGameTests.add("patchPanelLinksRunToUnit", 100, RackTests::patchPanelLinksRunToUnit);
        SharedGameTests.add("fansCoolUnits", 120, RackTests::fansCoolUnits);
        SharedGameTests.add("noManageRightNoChange", 80, RackTests::noManageRightNoChange);
        SharedGameTests.add("rackHasNoFlickeringFaces", 40, RackTests::rackHasNoFlickeringFaces);
        SharedGameTests.add("rackSurvivesReload", 100, RackTests::rackSurvivesReload);
    }

    private static final BlockPos RACK = new BlockPos(8, 1, 8), RACK2 = new BlockPos(20, 1, 8),
            GEN = new BlockPos(8, 1, 3), GEN2 = new BlockPos(20, 1, 3), PC = new BlockPos(8, 1, 14), PC2 = new BlockPos(12, 1, 14);
    /** The lowest rack unit, where the tests put their power strips. */
    private static final int STRIP = 11;

    private static Bench bench(GameTestHelper h) {
        Bench b = new Bench(h);
        for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        return b;
    }
    private static RackEntity rack(Bench b, BlockPos at) { return (RackEntity) b.machine("server_rack", at, Direction.NORTH); }
    private static NetDevice fit(Bench b, RackEntity rack, ItemStack stack, int place) {
        b.fine(rack.fit(b.player, stack, place));
        return rack.covering(place).device();
    }
    private static NetDevice fit(Bench b, RackEntity rack, String item, int place) { return fit(b, rack, Bench.stack(item, 1), place); }

    private static void parts(Computer c) {
        c.setItem(Computer.BOARD, Bench.stack("motherboard_server", 1));
        c.setItem(Computer.CPU, Bench.stack("cpu_octo", 1));
        c.setItem(Computer.COOLER, Bench.stack("cooler_liquid", 1));
        c.setItem(Computer.PSU, Bench.stack("psu_gold", 1));
        c.setItem(Computer.RAM, Bench.stack("ram_16", 1));
    }
    private static Computer server(Bench b, RackEntity rack, int place) {
        Computer c = (Computer) fit(b, rack, "rack_server", place);
        parts(c);
        return c;
    }

    /** Where a cable clicks on the rack unit at this place. */
    private static LayState.Point on(Bench b, BlockPos rack, Direction side, int place) {
        double height = RackLook.TOP - (place + 0.5) * RackLook.UNIT;
        boolean upper = height >= 16;
        BlockPos block = upper ? rack.above() : rack;
        return new LayState.Point(b.h.absolutePos(block.relative(side)), Optional.of(side.getOpposite()), (height - (upper ? 16 : 0)) / 16);
    }
    private static String lay(Bench b, CableType type, BlockPos from, Direction fromSide, BlockPos rack, Direction side, int place) {
        return Laying.lay(b.player, type, -1, new LayState(b.h.getLevel().dimension(), List.of(b.point(from, fromSide), on(b, rack, side, place))));
    }

    /** A cable into the entry of its kind in the east side of a rack. */
    private static String enter(Bench b, CableType type, BlockPos from, Direction fromSide, BlockPos rack) {
        return Laying.lay(b.player, type, -1, new LayState(b.h.getLevel().dimension(), List.of(b.point(from, fromSide), b.point(type.carriesData() ? rack.above() : rack, Direction.EAST))));
    }

    /** A power strip in the rack, fed by a generator that stays full. */
    private static void power(Bench b, RackEntity rack, BlockPos at, BlockPos generator) {
        fit(b, rack, "power_strip", STRIP);
        b.machine("tower_case", generator, Direction.NORTH);
        b.fine(enter(b, CableType.POWER, generator, Direction.SOUTH, at));
        b.h.onEachTick(() -> b.energy(generator));
    }

    private static RunInfo plugged(Bench b, NetDevice d) {
        return b.networks().runs().stream().filter(r -> r.plugs().stream().anyMatch(p -> p.device() == d.id())).findFirst().orElse(null);
    }
    private static ItemStack carried(Bench b, String item) {
        ItemStack wanted = Bench.stack(item, 1);
        for (int i = 0; i < b.player.getInventory().getContainerSize(); i++) {
            ItemStack s = b.player.getInventory().getItem(i);
            if (s.is(wanted.getItem())) return s;
        }
        b.check(false, "the player has no " + item);
        return ItemStack.EMPTY;
    }
    private static long count(Bench b, ItemStack unit, String item) {
        ItemStack wanted = Bench.stack(item, 1);
        return Rack.inside(unit, b.h.getLevel().registryAccess()).stream().filter(s -> s.is(wanted.getItem())).mapToLong(ItemStack::getCount).sum();
    }
    private static void place(Bench b, ItemStack stack, BlockPos at) {
        BlockPos floor = b.h.absolutePos(at.below());
        b.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.useOn(new UseOnContext(b.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(floor.above()), Direction.UP, floor, false)));
    }
    private static boolean air(Bench b, BlockPos at) { return b.h.getLevel().getBlockState(b.h.absolutePos(at)).isAir(); }

    private static void rackNeedsBothBlocks(GameTestHelper h) {
        Bench b = bench(h);
        h.setBlock(RACK.above(), Blocks.STONE);
        place(b, Bench.stack("server_rack", 1), RACK);
        b.check(air(b, RACK), "a rack was placed under a block");
        h.setBlock(RACK.above(), Blocks.AIR);
        place(b, Bench.stack("server_rack", 1), RACK);
        b.check(!air(b, RACK) && !air(b, RACK.above()), "the rack is not two blocks tall");
        RackEntity rack = b.entity(RACK, RackEntity.class);
        for (int i = 0; i < 11; i++) fit(b, rack, "patch_panel", i);
        b.player.setGameMode(GameType.SURVIVAL);
        ItemStack wide = Bench.stack("rack_server", 1);
        b.check("siliconics.rack.no_room".equals(rack.fit(b.player, wide, 11)), "a 2 U server went into 1 U");
        b.check(wide.getCount() == 1, "a unit that did not fit was used up");
        ItemStack flat = Bench.stack("patch_panel", 2);
        b.fine(rack.fit(b.player, flat, 11));
        b.same(flat.getCount(), 1, "panels left in hand");
        b.check("siliconics.rack.no_room".equals(rack.fit(b.player, flat, 3)), "a unit went into a taken place");
        b.same(flat.getCount(), 1, "panels left after a refusal");
        b.player.setGameMode(GameType.CREATIVE);
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(RACK.south(2))));
        b.player.gameMode.destroyBlock(h.absolutePos(RACK.above()));
        b.check(air(b, RACK) && air(b, RACK.above()), "breaking the upper half left the lower one");
        h.succeed();
    }

    private static void breakingRackDropsUnitsIntact(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Computer c = server(b, rack, 0);
        c.setItem(Computer.SATA, Bench.stack("hdd", 1));
        fit(b, rack, "switch_24", 4);
        h.runAfterDelay(5, () -> {
            h.getLevel().destroyBlock(h.absolutePos(RACK), true);
            h.runAfterDelay(5, () -> {
                b.check(air(b, RACK) && air(b, RACK.above()), "half a rack is left");
                List<ItemStack> drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(RACK)).inflate(5)).stream().map(ItemEntity::getItem).toList();
                b.same(drops.stream().mapToInt(ItemStack::getCount).sum(), 3, "items dropped: " + drops);
                ItemStack server = drops.stream().filter(s -> s.is(Bench.stack("rack_server", 1).getItem())).findFirst().orElseThrow();
                b.same(count(b, server, "hdd"), 1, "drives in the dropped server");
                b.same(count(b, server, "cpu_octo"), 1, "processors in the dropped server");
                b.check(drops.stream().anyMatch(s -> s.is(Bench.stack("switch_24", 1).getItem())), "the switch did not drop");
                b.check(drops.stream().anyMatch(s -> s.is(Bench.stack("server_rack", 1).getItem())), "the rack did not drop");
                h.succeed();
            });
        });
    }

    private static void stripFeedsAllUnits(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Computer one = server(b, rack, 0), two = server(b, rack, 2);
        NetDevice sw = fit(b, rack, "switch_24", 4), nas = fit(b, rack, "nas_4", 5);
        power(b, rack, RACK, GEN);
        h.runAfterDelay(40, () -> {
            b.check(one.on() && two.on() && sw.on() && nas.on(), "not every unit is fed: " + one.on() + two.on() + sw.on() + nas.on());
            b.fine(rack.take(b.player, STRIP));
            h.runAfterDelay(30, () -> {
                b.check(!one.on() && !two.on() && !sw.on() && !nas.on(), "a unit still has power without the strip");
                h.succeed();
            });
        });
    }

    private static void goBack(Bench b, int window) {
        dev.siliconics.Packets.receive(new dev.siliconics.Packets.ToServer("back", dev.siliconics.Packets.pack(b.h.getLevel().registryAccess(), buf -> buf.writeVarInt(window))), b.player);
    }

    /** The rack keeps the window that each player may go back from. It must not keep the player once they are gone. */
    private static void rackLetsGoOfPlayersWhoLeft(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        server(b, rack, 0);
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(RACK.north(2))));
        h.runAfterDelay(3, () -> {
            for (boolean left : new boolean[] {false, true}) {
                RackMenu front = new RackMenu(2, b.player.getInventory(), rack);
                b.player.containerMenu = front;
                front.perform(b.player, RackMenu.OPEN, buf -> buf.writeVarInt(0));
                var unit = b.player.containerMenu;
                b.check(unit != front && unit != b.player.inventoryMenu, "the window of the server did not open");
                if (left) h.getLevel().getServer().getPlayerList().remove(b.player);
                b.player.containerMenu = unit;
                goBack(b, unit.containerId);
                b.check((b.player.containerMenu != unit) != left, left ? "the rack still knows a player who left" : "the way back to the rack does not work");
            }
            h.succeed();
        });
    }

    /** A battery only has the rack drawn again when one of its lights changes, and it must do so at every change. */
    private static void rackShowsChargeOfBattery(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Battery battery = (Battery) fit(b, rack, "battery_backup", 8);
        long step = battery.energy().capacity() / 50;
        java.util.Set<Integer> seen = new java.util.TreeSet<>();
        for (int i = 0; i < 100; i++) {
            if (i < 50) {
                long had = battery.energy().stored();
                while (battery.energy().stored() < Math.min(battery.energy().capacity(), had + step)) battery.powered(1_000_000);
            } else battery.source().extract(step, true);
            seen.add(battery.bars());
            b.same(sentBars(rack), battery.bars(), "lights that players were sent at " + battery.energy().stored() + " FE");
        }
        b.same(seen.size(), 4, "numbers of lights seen from empty to full");
        h.succeed();
    }
    /** What the rack last sent to players, which is not open to other code. */
    private static int sentBars(RackEntity rack) {
        try {
            var looks = RackEntity.class.getDeclaredField("looks");
            looks.setAccessible(true);
            for (Object look : (List<?>) looks.get(rack)) if (((RackLook) look).type() == UnitType.BATTERY) return ((RackLook) look).bars();
            return -1;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void batteryCoversPowerCut(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Computer c = server(b, rack, 0);
        CompoundTag charge = new CompoundTag();
        charge.putLong("energy", 100_000);
        ItemStack charged = Bench.stack("battery_backup", 1);
        charged.set(Rack.UNIT.get(), CustomData.of(charge));
        Battery battery = (Battery) fit(b, rack, charged, 8);
        b.same(battery.energy().stored(), 100_000, "energy kept in the item");
        b.same(battery.bars(), 1, "lights of a battery one seventh full");
        fit(b, rack, "power_strip", STRIP);
        TowerCase generator = (TowerCase) b.machine("tower_case", GEN, Direction.NORTH);
        b.fine(enter(b, CableType.POWER, GEN, Direction.SOUTH, RACK));
        b.energy(GEN);
        // 0 with the supply on, 1 with it cut and the battery in, 2 with the battery taken out too.
        int[] phase = {0};
        h.onEachTick(() -> {
            if (phase[0] == 0) b.energy(GEN);
            else if (phase[0] == 1) b.check(c.on(), "the server went off while the battery had energy");
        });
        h.runAfterDelay(40, () -> {
            b.check(c.on(), "the server is not running");
            b.check(battery.energy().stored() >= 100_000, "the battery gave energy while the supply was on");
            phase[0] = 1;
            long full = battery.energy().stored();
            b.drain(generator.computer());
            h.runAfterDelay(100, () -> {
                b.same(generator.computer().source() == null ? 0 : generator.computer().source().stored(), 0, "energy left in the generator");
                b.check(battery.energy().stored() < full - 100, "the battery gave nothing: " + full + " then " + battery.energy().stored());
                phase[0] = 2;
                b.fine(rack.take(b.player, 8));
                b.check(carried(b, "battery_backup").has(Rack.UNIT.get()), "the battery lost its charge");
                h.runAfterDelay(30, () -> {
                    b.check(!c.on(), "the server runs with no supply and no battery");
                    h.succeed();
                });
            });
        });
    }

    private static void emptyUnitKeepsSettings(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity from = rack(b, RACK), to = rack(b, RACK2);
        Router router = (Router) fit(b, from, "router", 0);
        Nas nas = (Nas) fit(b, from, "nas_4", 1);
        fit(b, from, "switch_24", 5);
        h.runAfterDelay(3, () -> {
            router.join(3);
            router.join(7);
            router.vlan(2, 3);
            nas.schedule(Nas.Schedule.DAILY);
            for (int place : new int[] {0, 1, 5}) b.fine(from.take(b.player, place));
            b.check(!carried(b, "switch_24").has(Rack.UNIT.get()), "a switch without settings does not stack with new ones");
            Router again = (Router) fit(b, to, carried(b, "router").copy(), 0);
            b.check(again.joins().equals(java.util.Set.of(3, 7)), "the router joins " + again.joins());
            b.same(again.vlan(2), 3, "VLAN of a port");
            b.check(((Nas) fit(b, to, carried(b, "nas_4").copy(), 1)).schedule() == Nas.Schedule.DAILY, "the NAS forgot its schedule");
            h.succeed();
        });
    }

    private static void crafterGivesBackContents(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Nas nas = (Nas) fit(b, rack, "nas_4", 0);
        nas.setItem(0, Bench.stack("hdd", 1));
        nas.setItem(1, Bench.stack("hdd", 1));
        h.setBlock(PC, Blocks.CRAFTER);
        h.runAfterDelay(3, () -> {
            b.fine(rack.take(b.player, 0));
            var crafter = b.entity(PC, net.minecraft.world.level.block.entity.CrafterBlockEntity.class);
            String[] grid = {"minecraft:netherite_scrap", "chip_elite", "minecraft:netherite_scrap", "minecraft:iron_ingot", null, "minecraft:iron_ingot",
                    "minecraft:netherite_scrap", "network_chip", "minecraft:netherite_scrap"};
            for (int i = 0; i < 9; i++) crafter.setItem(i, grid[i] == null ? carried(b, "nas_4").copy() : Bench.stack(grid[i], 1));
            h.setBlock(PC.above(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(30, () -> {
            h.assertItemEntityCountIs(Bench.stack("nas_8", 1).getItem(), PC, 6, 1);
            h.assertItemEntityCountIs(Bench.stack("hdd", 1).getItem(), PC, 6, 2);
            h.succeed();
        });
    }

    private static void unitKeepsDrivesWhenMoved(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity from = rack(b, RACK), to = rack(b, RACK2);
        Computer c = server(b, from, 0);
        c.setItem(Computer.SATA, Bench.stack("hdd", 1));
        h.runAfterDelay(3, () -> {
            var drive = dev.siliconics.computer.DriveItem.id(c.getItem(Computer.SATA));
            b.check(drive != null, "the drive was never mounted");
            b.fine(from.take(b.player, 1));
            b.check(from.covering(0) == null, "the unit is still in the rack");
            b.check(c.isEmpty(), "the parts are in two places");
            ItemStack item = carried(b, "rack_server");
            b.same(count(b, item, "hdd"), 1, "drives in the item");
            b.check(item.has(DataComponents.LORE), "the item does not say that it holds anything");
            b.same(item.getMaxStackSize(), 1, "stack size of a full unit");
            Computer again = (Computer) fit(b, to, item.copy(), 5);
            b.check(drive.equals(dev.siliconics.computer.DriveItem.id(again.getItem(Computer.SATA))), "it is not the same drive");
            b.check(!again.getItem(Computer.CPU).isEmpty(), "the processor is gone");
            // Crafting a unit that holds things gives them back.
            int before = b.player.getInventory().countItem(Bench.stack("psu_gold", 1).getItem());
            Hooks.CRAFTED.forEach(hook -> hook.accept(b.player, item));
            b.same(b.player.getInventory().countItem(Bench.stack("psu_gold", 1).getItem()) - before, 1, "power supplies handed back");
            h.succeed();
        });
    }

    /** The order stays with the machines that are left, and goes on once the server with the drive is back. */
    private static void orderWaitsForUnitTakenOut(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Computer c = server(b, rack, 0);
        c.setItem(Computer.SATA, Bench.stack("ssd", 1));
        power(b, rack, RACK, GEN);
        b.machine("fabricator", PC, Direction.SOUTH);
        b.fine(enter(b, CableType.CAT5E, PC, Direction.NORTH, RACK));
        b.fine(rack.lead(b.player, RackEntity.SOCKET, 0, CableType.CAT6A));
        var planks = b.key("minecraft:oak_planks");
        h.runAfterDelay(40, () -> {
            b.check(RecipeFiles.install(b.network(c), h.getLevel().registryAccess(), CardsTests.stick(b, "minecraft:stick", 4, true, "", List.of(), "minecraft:oak_planks", 2)), "the recipe was not installed");
            b.network(c).insert(null, 0, planks, 16, true);
            h.runAfterDelay(5, () -> {
                CardsTests.start(b, b.network(c), b.key("minecraft:stick"), 8);
                b.same(b.network(c).count(planks), 12, "planks left while the order runs");
                b.fine(rack.take(b.player, 0));
                Computer again = (Computer) fit(b, rack, carried(b, "rack_server").copy(), 5);
                b.player.getInventory().clearContent();
                b.fine(rack.lead(b.player, RackEntity.SOCKET, 5, CableType.CAT6A));
                h.runAfterDelay(240, () -> {
                    b.same(b.network(again).count(planks), 12, "planks on the drive");
                    b.same(b.network(again).count(b.key("minecraft:stick")), 8, "sticks on the drive");
                    b.check(b.network(again).jobs().jobs().isEmpty(), "the order is still open");
                    h.succeed();
                });
            });
        });
    }

    private static void rackKeepsCablesApart(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        NetDevice sw = fit(b, rack, "switch_24", 0), panel = fit(b, rack, "patch_panel", 5);
        b.machine("tower_case", PC, Direction.NORTH);
        b.machine("tower_case", PC2, Direction.NORTH);
        b.machine("tower_case", GEN, Direction.NORTH);
        says(b, lay(b, CableType.CAT5E, PC, Direction.NORTH, RACK, Direction.SOUTH, 0), "siliconics.lay.rack_unit", "a thick cable at the back of a switch");
        says(b, lay(b, CableType.POWER, GEN, Direction.SOUTH, RACK, Direction.NORTH, 5), "siliconics.lay.rack_unit", "a power cable at the panel");
        says(b, enter(b, CableType.POWER, GEN, Direction.SOUTH, RACK), "siliconics.lay.no_strip", "power for a rack without a strip");
        NetDevice strip = fit(b, rack, "power_strip", STRIP);
        b.fine(enter(b, CableType.POWER, GEN, Direction.SOUTH, RACK));
        b.fine(enter(b, CableType.CAT5E, PC, Direction.NORTH, RACK));
        b.fine(lay(b, CableType.CAT5E, PC2, Direction.NORTH, RACK, Direction.SOUTH, 5));
        b.check(plugged(b, strip) != null, "the power cable did not reach the strip");
        b.check(plugged(b, panel) != null, "the data cable did not reach the panel");
        b.check(plugged(b, sw) == null, "a cable went to the switch by itself");
        b.check(plugged(b, rack.deviceAt(Direction.NORTH, 0.15)) != null, "the data cable did not reach the sockets of the rack");
        h.succeed();
    }

    private static void says(Bench b, String problem, String wanted, String what) { b.check(wanted.equals(problem), what + ": " + problem); }

    private static void leadsJoinUnits(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Computer c = server(b, rack, 0);
        NetDevice sw = fit(b, rack, "switch_24", 4), nas = fit(b, rack, "nas_4", 5);
        fit(b, rack, "patch_panel", 8);
        power(b, rack, RACK, GEN);
        b.computer(PC);
        h.onEachTick(() -> b.energy(PC));
        says(b, rack.lead(b.player, 0, 3, CableType.CAT6A), "siliconics.lead.empty", "a lead to a free place");
        says(b, rack.lead(b.player, 0, 8, CableType.CAT6A), "siliconics.lead.panel", "a lead to the panel");
        says(b, rack.lead(b.player, 0, STRIP, CableType.CAT6A), "siliconics.lead.no_ports", "a lead to the strip");
        says(b, rack.lead(b.player, 0, 1, CableType.CAT6A), "siliconics.lay.same", "a lead from a server to itself");
        b.check(rack.lead(b.player, 0, 4, CableType.FIBRE) != null, "fibre went into a copper port");
        b.fine(rack.lead(b.player, 1, 4, CableType.CAT6A));
        b.fine(rack.lead(b.player, 6, 4, CableType.CAT6A));
        b.check(!rack.uplinked(), "the rack is joined to the room already");
        b.fine(rack.lead(b.player, 4, RackEntity.SOCKET, CableType.CAT6A));
        b.check(rack.uplinked(), "the rack is not joined to the room");
        b.check(String.valueOf(rack.lead(b.player, 5, 4, CableType.CAT6A)).startsWith("siliconics.lay.no_free_port"), "a NAS with one port took two leads");
        b.fine(enter(b, CableType.CAT5E, PC, Direction.NORTH, RACK));
        Computer tower = b.entity(PC, TowerCase.class).computer();
        h.runAfterDelay(50, () -> {
            b.check(c.on() && sw.on() && nas.on(), "a unit is off");
            b.check(b.network(c) == b.network(nas) && b.network(c) == b.network(tower), "the units and the tower are not in one network");
            h.succeed();
        });
    }

    private static void leadsComeBack(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        NetDevice sw = fit(b, rack, "switch_24", 0);
        fit(b, rack, "router", 1);
        fit(b, rack, "nas_4", 2);
        b.fine(rack.lead(b.player, 0, 1, CableType.CAT6A));
        b.fine(rack.lead(b.player, 0, 2, CableType.CAT6A));
        b.fine(rack.lead(b.player, 0, RackEntity.SOCKET, CableType.CAT6A));
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(RACK.south(2))));
        var lead = Bench.stack("rack_lead", 1).getItem();
        b.same(b.networks().graph().runsOf(sw.id()).size(), 3, "leads at the switch");
        long id = sw.id();
        reload(h, RACK.above());
        RackEntity again = (RackEntity) reload(h, RACK);
        h.runAfterDelay(5, () -> {
            b.same(b.networks().graph().runsOf(id).size(), 3, "leads after a reload");
            b.check(again.crimp(b.player, Direction.SOUTH, 2.5 / 16), "the crimper found no lead at the foot");
            b.same(b.player.getInventory().countItem(lead), 1, "leads from the crimper");
            b.check(!again.crimp(b.player, Direction.SOUTH, 2.5 / 16), "the crimper took a second lead from the foot");
            b.fine(again.take(b.player, 1));
            b.same(b.player.getInventory().countItem(lead), 2, "leads once the router is out");
            h.getLevel().destroyBlock(h.absolutePos(RACK), true);
            h.runAfterDelay(5, () -> {
                int left = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(RACK)).inflate(5)).stream().map(ItemEntity::getItem).filter(s -> s.is(lead)).mapToInt(ItemStack::getCount).sum();
                b.same(left, 1, "leads that fell out");
                h.succeed();
            });
        });
    }

    /** The same through the items, as a player clicks them. */
    private static void clicksFindUnitsAndEntries(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        NetDevice top = fit(b, rack, "switch_24", 0), bottom = fit(b, rack, "router", 11);
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(RACK.south(2))));
        ItemStack leads = Bench.stack("rack_lead", 2);
        click(b, leads, RACK.above(), Direction.SOUTH, (RackLook.TOP - RackLook.UNIT / 2 - 16) / 16);
        click(b, leads, RACK, Direction.SOUTH, (RackLook.FOOT + RackLook.UNIT / 2) / 16);
        b.same(leads.getCount(), 1, "leads left in hand");
        b.check(b.networks().graph().networkId(top.id()) == b.networks().graph().networkId(bottom.id()), "the two units are not joined");
        b.machine("tower_case", PC, Direction.NORTH);
        ItemStack cable = Bench.stack("cat5e_cable", 64);
        click(b, cable, PC, Direction.NORTH, 0.5);
        // The lower half of the side is for power, so the cable goes to the entry above it.
        click(b, cable, RACK, Direction.EAST, 0.5);
        b.check(plugged(b, rack.deviceAt(Direction.SOUTH, 0.15)) instanceof RunInfo run && run.plugs().stream().anyMatch(p -> p.cell().equals(RunInfo.cell(h.absolutePos(RACK.above().east())))),
                "the cable is not in the upper entry");
        b.check(rack.portName(Direction.SOUTH, 14.75 / 16) != null, "a place has no name");
        b.check(rack.portName(Direction.EAST, 14.75 / 16) == null, "the side names a unit");
        h.succeed();
    }
    private static void click(Bench b, ItemStack held, BlockPos at, Direction side, double y) {
        BlockPos pos = b.h.absolutePos(at);
        Vec3 where = Vec3.atCenterOf(pos).relative(side, 0.5).with(Direction.Axis.Y, pos.getY() + y);
        b.player.setItemInHand(InteractionHand.MAIN_HAND, held);
        ((dev.siliconics.block.HandTool) held.getItem()).onItemUseFirst(held, new UseOnContext(b.player, InteractionHand.MAIN_HAND, new BlockHitResult(where, side, pos, false)));
    }

    private static void serverInRackCraftsLikeTower(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Computer unit = server(b, rack, 0);
        power(b, rack, RACK, GEN);
        Computer tower = b.computer(PC);
        h.onEachTick(() -> b.energy(PC));
        b.fine(enter(b, CableType.CAT5E, PC, Direction.NORTH, RACK));
        b.fine(rack.lead(b.player, RackEntity.SOCKET, 0, CableType.CAT6A));
        h.runAfterDelay(50, () -> {
            b.check(unit.on(), "the rack server is off: " + unit.fault());
            var network = b.network(unit);
            b.check(network == b.network(tower), "the two are not in one network");
            b.check(network.all(Computer.class).contains(unit), "the network does not count the server");
            double wanted = tower.compute().operations();
            b.check(Math.abs(unit.compute().operations() - wanted) < wanted / 50, "it computes " + unit.compute().operations() + ", a tower " + wanted);
            b.check(unit.compute().ramMb() == tower.compute().ramMb(), "it has " + unit.compute().ramMb() + " MB of memory");
            h.succeed();
        });
    }

    private static void nasInRackKeepsArray(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Nas nas = (Nas) fit(b, rack, "nas_4", 0);
        for (int i = 0; i < 3; i++) nas.setItem(i, Bench.stack("hdd", 1));
        power(b, rack, RACK, GEN);
        var stone = b.key("minecraft:cobblestone");
        h.runAfterDelay(40, () -> {
            b.fine(nas.makeArray(RaidLevel.RAID5, 0, 1, 2));
            var id = nas.arrays().getFirst().id();
            h.runAfterDelay(5, () -> {
                b.same(b.network(nas).insert(null, 0, stone, 100, true), 100, "items stored");
                b.fine(rack.take(b.player, 0));
                Nas moved = (Nas) fit(b, rack, carried(b, "nas_4").copy(), 5);
                b.player.getInventory().clearContent();
                h.runAfterDelay(30, () -> {
                    b.same(moved.arrays().size(), 1, "arrays after moving the unit");
                    b.check(moved.arrays().getFirst().id().equals(id) && moved.arrays().getFirst().state() == RaidArray.State.HEALTHY, "the array did not survive");
                    b.same(b.network(moved).count(stone), 100, "items after moving the unit");
                    b.fine(rack.take(b.player, 5));
                    // The same item stands on its own as a NAS block.
                    place(b, carried(b, "nas_4").copy(), PC);
                    Nas block = b.entity(PC, NasEntity.class).nas();
                    h.onEachTick(() -> b.energy(PC));
                    h.runAfterDelay(30, () -> {
                        b.same(block.arrays().size(), 1, "arrays in the NAS block");
                        b.same(b.network(block).count(stone), 100, "items in the NAS block");
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void packedNasKeepsBackups(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Nas source = (Nas) fit(b, rack, "nas_4", 0);
        Nas target = (Nas) fit(b, rack, "nas_4", 4);
        source.setItem(0, Bench.stack("hdd", 1));
        target.setItem(0, Bench.stack("hdd", 1));
        power(b, rack, RACK, GEN);
        b.fine(rack.lead(b.player, 0, 4, CableType.CAT6A));
        h.runAfterDelay(30, () -> {
            var stone = b.key("minecraft:cobblestone");
            b.same(source.drive(0).insert(stone, 100, true), 100, "items stored on the source drive");
            source.target(target.id());
            b.fine(source.snapshot());
            var id = source.backups().getFirst().id();
            b.fine(rack.take(b.player, 4));
            Nas moved = (Nas) fit(b, rack, carried(b, "nas_4").copy(), 6);
            b.fine(rack.lead(b.player, 0, 6, CableType.CAT6A));
            h.runAfterDelay(30, () -> {
                source.target(moved.id());
                b.same(source.backups().size(), 1, "backups after moving the holder");
                b.check(source.backups().getFirst().id().equals(id), "the original backup is gone");
                h.succeed();
            });
        });
    }

    private static void computerWearMarksStorageDirty(GameTestHelper h) {
        Bench b = bench(h);
        Computer c = b.computer(PC, "hdd");
        h.runAfterDelay(10, () -> {
            var storage = b.networks().storage();
            var drive = c.bay().drives().getFirst();
            double before = drive.health();
            boolean wasDirty = storage.isDirty();
            storage.setDirty(false);
            try {
                c.work(b.network(c), b.networks().now() + 20);
                b.check(drive.health() < before, "the drive did not wear");
                b.check(storage.isDirty(), "drive wear did not mark storage dirty");
            } finally {
                if (wasDirty) storage.setDirty();
            }
            h.succeed();
        });
    }

    private static void patchPanelLinksRunToUnit(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        NetDevice sw = fit(b, rack, "switch_24", 0);
        PatchPanel panel = (PatchPanel) fit(b, rack, "patch_panel", 5);
        NetDevice pc = b.computer(PC);
        h.onEachTick(() -> b.energy(PC));
        power(b, rack, RACK, GEN);
        b.fine(lay(b, CableType.CAT5E, PC, Direction.NORTH, RACK, Direction.SOUTH, 5));
        int run = plugged(b, panel).id();
        Run landed = b.networks().graph().run(run);
        PatchMenu menu = new PatchMenu(1, b.player.getInventory(), rack, panel);
        Vec3 near = Vec3.atCenterOf(h.absolutePos(RACK.south(2)));
        b.player.setPos(near);
        b.check(!menu.perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(30).writeVarInt(1)), "a port that does not exist was linked");
        b.check(!menu.perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(13)), "a port was linked outside the rack");
        b.check(!menu.perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(6)), "a port was linked to the panel itself");
        b.check(menu.perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(1)), "the port was not linked");
        h.runAfterDelay(35, () -> {
            b.check(panel.through(0), "the cable did not reach the switch");
            b.check(plugged(b, sw) != null && plugged(b, sw).id() == run && plugged(b, panel) == null, "the run does not end at the switch");
            b.check(b.networks().graph().run(run).length() == landed.length(), "the panel added length");
            b.check(b.networks().graph().path(pc.id(), sw.id()).isPresent(), "no way from the computer to the switch");
            b.check(menu.perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(0)), "the port was not unlinked");
            b.check(!panel.through(0) && plugged(b, panel) != null && plugged(b, sw) == null, "the run did not come back");
            menu.perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(1));
            b.fine(rack.take(b.player, 0));
            b.same(panel.link(0), -1, "link to a unit that is gone");
            b.check(plugged(b, panel) != null && plugged(b, panel).id() == run, "the cable was lost with the unit");
            b.fine(rack.take(b.player, 5));
            b.check(!carried(b, "patch_panel").has(Rack.UNIT.get()), "a panel item remembers its links");
            h.succeed();
        });
    }

    private static void fansCoolUnits(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity plain = rack(b, RACK), cooled = rack(b, RACK2);
        Computer a = server(b, plain, 0), c = server(b, cooled, 0);
        fit(b, cooled, "fan_unit", 4);
        power(b, plain, RACK, GEN);
        b.same(Math.round(c.coolingWatts()), Math.round(a.coolingWatts()), "cooling from a fan without power");
        power(b, cooled, RACK2, GEN2);
        h.runAfterDelay(40, () -> {
            b.check(a.on() && c.on(), "a server is off");
            b.check(Math.abs(c.coolingWatts() - a.coolingWatts() - Rack.FAN_COOLING.get()) < 0.01, "the fan added " + (c.coolingWatts() - a.coolingWatts()) + " W of cooling");
            h.succeed();
        });
    }

    private static void noManageRightNoChange(GameTestHelper h) {
        Bench b = bench(h), stranger = new Bench(h);
        stranger.player.setGameMode(GameType.SURVIVAL);
        RackEntity rack = rack(b, RACK);
        Vec3 near = Vec3.atCenterOf(h.absolutePos(RACK.south(2)));
        stranger.player.setPos(near);
        ItemStack held = Bench.stack("switch_24", 1);
        b.check(rack.fit(stranger.player, held, 0) != null, "a stranger fitted a unit into an empty rack");
        NetDevice sw = fit(b, rack, "switch_24", 0);
        PatchPanel panel = (PatchPanel) fit(b, rack, "patch_panel", 5);
        b.check("siliconics.refused.manage".equals(rack.fit(stranger.player, held, 2)), "a stranger fitted a unit");
        b.same(held.getCount(), 1, "units left in the stranger's hand");
        b.check("siliconics.refused.manage".equals(rack.take(stranger.player, 0)), "a stranger took a unit");
        PatchMenu menu = new PatchMenu(1, stranger.player.getInventory(), rack, panel);
        b.check(!menu.perform(stranger.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(1)), "a stranger linked a port");
        RackMenu front = new RackMenu(2, stranger.player.getInventory(), rack);
        front.perform(stranger.player, RackMenu.OPEN, buf -> buf.writeVarInt(99));
        front.perform(stranger.player, RackMenu.OPEN, buf -> buf.writeVarInt(-5));
        stranger.player.gameMode.destroyBlock(h.absolutePos(RACK.above()));
        stranger.player.gameMode.destroyBlock(h.absolutePos(RACK));
        b.check(!air(b, RACK) && !air(b, RACK.above()), "a stranger broke the rack");
        b.check(rack.covering(0) != null && rack.covering(0).device() == sw && panel.link(0) == -1, "something changed");
        h.succeed();
    }

    private static void rackSurvivesReload(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        Computer c = server(b, rack, 0);
        c.setItem(Computer.SATA, Bench.stack("hdd", 1));
        CompoundTag charge = new CompoundTag();
        charge.putLong("energy", 50_000);
        ItemStack charged = Bench.stack("battery_backup", 1);
        charged.set(Rack.UNIT.get(), CustomData.of(charge));
        fit(b, rack, charged, 8);
        PatchPanel panel = (PatchPanel) fit(b, rack, "patch_panel", 5);
        NetDevice sw = fit(b, rack, "switch_24", 3);
        b.machine("tower_case", PC, Direction.NORTH);
        b.fine(lay(b, CableType.CAT5E, PC, Direction.NORTH, RACK, Direction.SOUTH, 5));
        new PatchMenu(1, b.player.getInventory(), rack, panel).perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(3));
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(RACK.south(2))));
        new PatchMenu(1, b.player.getInventory(), rack, panel).perform(b.player, PatchMenu.LINK, buf -> buf.writeVarInt(0).writeVarInt(4));
        h.runAfterDelay(10, () -> {
            b.check(panel.through(0), "the cable is not through before the reload");
            long server = c.id(), link = sw.id();
            var drive = dev.siliconics.computer.DriveItem.id(c.getItem(Computer.SATA));
            reload(h, RACK.above());
            RackEntity again = (RackEntity) reload(h, RACK);
            h.runAfterDelay(10, () -> {
                Computer loaded = (Computer) again.covering(1).device();
                b.check(loaded != c && loaded.id() == server, "the server came back as another device");
                b.check(b.networks().device(server) == loaded, "the network does not know the server");
                b.check(drive.equals(dev.siliconics.computer.DriveItem.id(loaded.getItem(Computer.SATA))), "the drive is gone");
                b.same(((Battery) again.covering(8).device()).energy().stored(), 50_000, "battery charge");
                PatchPanel back = (PatchPanel) again.covering(5).device();
                b.same(back.link(0), 3, "the link of port 1");
                b.check(back.through(0) && plugged(b, again.covering(3).device()).plugs().stream().anyMatch(p -> p.device() == link), "the cable lost its way");
                b.check(again.boxes().size() > 0, "the rack has no shape");
                h.succeed();
            });
        });
    }

    /** Two faces that look the same way, at the same depth and over each other, flicker as the player moves. */
    private static void rackHasNoFlickeringFaces(GameTestHelper h) {
        Bench b = bench(h);
        RackEntity rack = rack(b, RACK);
        int place = 0;
        for (String unit : new String[] {"rack_server", "switch_48", "patch_panel", "battery_backup", "fan_unit", "power_strip"}) {
            fit(b, rack, unit, place);
            place += UnitType.of(Bench.stack(unit, 1)).height;
        }
        // Enough leads that they need more than one way along the edge.
        for (int i = 0; i < 8; i++) b.fine(rack.lead(b.player, 2, RackEntity.SOCKET, CableType.CAT6A));
        b.fine(rack.lead(b.player, 0, 2, CableType.CAT6A));
        for (BlockPos at : new BlockPos[] {RACK, RACK.above()}) {
            List<ModelBox> boxes = ((BoxSource) h.getLevel().getBlockEntity(h.absolutePos(at))).boxes();
            for (int i = 0; i < boxes.size(); i++) for (int j = i + 1; j < boxes.size(); j++) for (Side side : Side.ALL) {
                ModelBox p = boxes.get(i), q = boxes.get(j);
                ModelBox.Face f = p.face(side), g = q.face(side);
                // The two halves hide the faces where they touch.
                if (side == (at.equals(RACK) ? Side.UP : Side.DOWN) && end(p, 1, side == Side.UP) == (side == Side.UP ? 16 : 0)) continue;
                if (f == null || g == null || f.texture().equals(g.texture())) continue;
                boolean level = Math.abs(end(p, side.axis(), side.sign() > 0) - end(q, side.axis(), side.sign() > 0)) < 0.005;
                for (int axis = 0; axis < 3; axis++) if (axis != side.axis())
                    level &= Math.min(end(p, axis, true), end(q, axis, true)) - Math.max(end(p, axis, false), end(q, axis, false)) > 0.01;
                b.check(!level, f.texture() + " and " + g.texture() + " share a plane on side " + side);
            }
        }
        h.succeed();
    }
    private static double end(ModelBox b, int axis, boolean high) {
        return switch (axis) { case 0 -> high ? b.x1() : b.x0(); case 1 -> high ? b.y1() : b.y0(); default -> high ? b.z1() : b.z0(); };
    }

    /** As a chunk that unloads and loads again does it. */
    private static BlockEntity reload(GameTestHelper h, BlockPos at) {
        BlockPos pos = h.absolutePos(at);
        var level = h.getLevel();
        BlockEntity old = level.getBlockEntity(pos);
        var saved = old.saveWithFullMetadata(level.registryAccess());
        level.removeBlockEntity(pos);
        BlockEntity loaded = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess());
        level.setBlockEntity(loaded);
        return loaded;
    }
}

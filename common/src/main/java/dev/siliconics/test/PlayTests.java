package dev.siliconics.test;

import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.MachineSetup;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.far.LinkEntity;
import dev.siliconics.far.Links;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Faces;
import dev.siliconics.pocket.WorldSocket;
import dev.siliconics.terminal.TerminalMenu;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What players do to a base at work: nothing may be lost, doubled or stuck. The tests that go through every block find new ones by themselves. */
final class PlayTests {
    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    private PlayTests() {}

    static void register() {
        for (Handing way : Handing.values()) SharedGameTests.add("cancelledOrderEnds_" + way.name().toLowerCase(java.util.Locale.ROOT), 120, h -> cancelledOrderEnds(h, way));
        SharedGameTests.add("splitGivesOrdersBack", 200, PlayTests::splitGivesOrdersBack);
        SharedGameTests.add("cutCableGivesOrdersBack", 200, PlayTests::cutCableGivesOrdersBack);
        SharedGameTests.add("ordersStayWithTheirComputer", 200, PlayTests::ordersStayWithTheirComputer);
        SharedGameTests.add("linkedChestCountsOnce", 200, PlayTests::linkedChestCountsOnce);
        SharedGameTests.add("linkToOwnInterfaceAddsNothing", 200, PlayTests::linkToOwnInterfaceAddsNothing);
        SharedGameTests.add("blownUpBaseDropsOnce", 100, PlayTests::blownUpBaseDropsOnce);
        SharedGameTests.add("orderFluidWaitsForItsOwner", 100, PlayTests::orderFluidWaitsForItsOwner);
        SharedGameTests.add("everyWindowKeepsItems", 400, h -> everyBlock(h, PlayTests::windowKeepsItems));
        SharedGameTests.add("partWindowsKeepItems", 60, PlayTests::partWindowsKeepItems);
        for (String name : List.of("terminal", "crafting_terminal", "pattern_terminal")) SharedGameTests.add("playersShareA_" + name, 300, h -> playersShareATerminal(h, name));
        SharedGameTests.add("rightsTakenAwayHoldInOpenWindows", 400, h -> everyBlock(h, PlayTests::closedToStrangers));
        SharedGameTests.add("everyMachineComesBackAsItWas", 400, h -> everyBlock(h, PlayTests::reloadKeepsAll));
    }

    // ------------------------------------------------------------------ orders
    private enum Handing { PULLED, PUSHED }

    /** What an order that was called off still had in a machine comes back through the card. The order then goes off the list by itself. */
    private static void cancelledOrderEnds(GameTestHelper h, Handing way) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.setBlock(B, Blocks.FURNACE);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        h.onEachTick(() -> b.energy(A));
        PortPlate plate = CardsTests.plate(b, B, Direction.NORTH);
        ItemStack card = CardsTests.card("machine_card", CardsTests.mode(Mode.IMPORT).withMachine(MachineSetup.DEFAULT.withPull(way == Handing.PULLED ? MachineSetup.Pull.ALWAYS : MachineSetup.Pull.NEVER)));
        CardItem.setSticks(card, List.of(CardsTests.stick(b, "minecraft:iron_ingot", 1, false, "Furnace", List.of(), "minecraft:raw_iron", 1)));
        CardsTests.fit(b, plate, card);
        Container furnace = CardsTests.chest(h, B);
        ResKey ingot = b.key("minecraft:iron_ingot");
        h.runAfterDelay(5, () -> {
            Network n = b.network(c);
            n.insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            CardsTests.start(b, n, ingot, 2);
        });
        h.runAfterDelay(30, () -> {
            b.same(CardsTests.held(furnace, Items.RAW_IRON), 2, "iron in the furnace");
            Job job = b.network(c).jobs().jobs().getFirst();
            b.networks().craft().cancel(b.network(c), job);
            furnace.setItem(0, ItemStack.EMPTY);
            if (way == Handing.PULLED) furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 2));
            else {
                Faces.Intake into = plate.intake();
                b.same(into.insert(ingot, 2, false), 2, "ingots the plate would take");
                into.insert(ingot, 2, true);
            }
        });
        h.runAfterDelay(100, () -> {
            b.same(b.network(c).count(ingot), 2, "ingots in storage");
            b.same(b.network(c).jobs().jobs().size(), 0, "orders still on the list");
            h.succeed();
        });
    }

    private static final BlockPos C = new BlockPos(14, 1, 10), D = new BlockPos(14, 1, 17);

    /** A computer with a furnace that smelts to order. */
    private static Computer smelter(Bench b, BlockPos at, BlockPos furnace) {
        Computer c = b.computer(at, "ssd");
        b.h.setBlock(furnace, Blocks.FURNACE);
        b.fine(b.cable(at, Direction.SOUTH, furnace, Direction.NORTH));
        ItemStack card = CardsTests.card("machine_card", CardsTests.mode(Mode.IMPORT));
        CardItem.setSticks(card, List.of(CardsTests.stick(b, "minecraft:iron_ingot", 1, false, "Furnace", List.of(), "minecraft:raw_iron", 1)));
        CardsTests.fit(b, CardsTests.plate(b, furnace, Direction.NORTH), card);
        b.h.onEachTick(() -> b.energy(at));
        return c;
    }

    /** Two bases are one network for a while, as through a tunnel or a dish. An order from before goes on in its own base when that ends. */
    private static void splitGivesOrdersBack(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer older = b.computer(A, "ssd"), younger = smelter(b, C, D);
        h.onEachTick(() -> b.energy(A));
        ResKey ingot = b.key("minecraft:iron_ingot");
        int bridge = b.networks().newRunId();
        h.runAfterDelay(5, () -> {
            b.network(younger).insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            CardsTests.start(b, b.network(younger), ingot, 2);
        });
        h.runAfterDelay(20, () -> b.networks().bridge(bridge, older, younger, 1));
        h.runAfterDelay(40, () -> {
            b.same(b.network(older).jobs().jobs().size(), 1, "orders while the two are one network");
            b.networks().unbridge(bridge, older, younger);
        });
        h.runAfterDelay(50, () -> {
            b.same(b.network(older).jobs().jobs().size(), 0, "orders in the other base");
            b.same(b.network(younger).jobs().jobs().size(), 1, "orders in the base that gave them");
            Container furnace = CardsTests.chest(h, D);
            furnace.setItem(0, ItemStack.EMPTY);
            furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 2));
        });
        h.runAfterDelay(100, () -> {
            b.same(b.network(younger).jobs().jobs().size(), 0, "orders at the end");
            b.same(b.network(younger).count(ingot), 2, "ingots");
            h.succeed();
        });
    }

    /** The same with a cable between the two that is cut again. */
    private static void cutCableGivesOrdersBack(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer older = b.computer(A, "ssd"), younger = smelter(b, C, D);
        for (Computer c : List.of(older, younger)) c.setItem(Computer.PCIE, Bench.stack("nic_10g", 1));
        h.onEachTick(() -> b.energy(A));
        h.runAfterDelay(10, () -> {
            b.network(younger).insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            CardsTests.start(b, b.network(younger), b.key("minecraft:iron_ingot"), 2);
        });
        h.runAfterDelay(25, () -> b.fine(b.cable(A, Direction.EAST, C, Direction.WEST)));
        h.runAfterDelay(40, () -> {
            b.same(b.network(older).jobs().jobs().size(), 1, "orders while the two are one network");
            b.networks().graph().runsOf(older.id()).stream().filter(r -> r.a().device() == younger.id() || r.b().device() == younger.id()).map(r -> r.id()).toList().forEach(id -> b.networks().cut(id, null, null, false));
        });
        h.runAfterDelay(50, () -> {
            b.same(b.network(older).jobs().jobs().size(), 0, "orders in the other base");
            b.same(b.network(younger).jobs().jobs().size(), 1, "orders in the base that gave them");
            h.succeed();
        });
    }

    /** What is joined for a while may hold the oldest device of all, as a stored world with an old machine in it does. An order stays with the computer that gave it. */
    private static void ordersStayWithTheirComputer(GameTestHelper h) {
        Bench b = new Bench(h);
        var old = b.machine("switch_8", A, Direction.NORTH);
        b.energy(A);
        Computer base = smelter(b, C, D);
        dev.siliconics.network.NetDevice[] away = {null};
        ((MachineEntity) old).devices(d -> away[0] = d);
        int bridge = b.networks().newRunId();
        b.networks().bridge(bridge, away[0], base, 1);
        h.runAfterDelay(10, () -> {
            b.network(base).insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            CardsTests.start(b, b.network(base), b.key("minecraft:iron_ingot"), 2);
        });
        h.runAfterDelay(30, () -> b.networks().unbridge(bridge, away[0], base));
        h.runAfterDelay(40, () -> {
            b.same(b.network(base).jobs().jobs().size(), 1, "orders in the base");
            h.succeed();
        });
    }

    /** One chest with a Store card on it, and one on a link that stands in for it. */
    private static void linkedChestCountsOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        c.setItem(Computer.PCIE, Bench.stack("nic_10g", 1));
        h.onEachTick(() -> b.energy(A));
        BlockPos at = A.east(7);
        h.setBlock(B, Blocks.CHEST);
        LinkEntity link = (LinkEntity) b.machine("entangled_link", at, Direction.NORTH);
        b.fine(Links.bind(b.player, link, Links.targetOf(h.getLevel(), h.absolutePos(B))));
        ResKey log = b.key("minecraft:oak_log"), planks = b.key("minecraft:oak_planks");
        Container chest = CardsTests.chest(h, B);
        chest.setItem(0, new ItemStack(Items.OAK_LOG, 10));
        h.runAfterDelay(25, () -> {
            b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
            b.fine(b.cable(A, Direction.EAST, at, Direction.WEST));
            CardsTests.fit(b, CardsTests.plate(b, B, Direction.NORTH), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
            CardsTests.fit(b, CardsTests.plate(b, at, Direction.WEST), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        });
        h.runAfterDelay(90, () -> {
            Network n = b.network(c);
            b.same(n.count(log), 10, "logs shown");
            b.same(n.extract(null, 0, log, 64, false), 10, "logs promised");
            h.succeed();
        });
    }

    /** A link that stands in for a Storage Interface on the same network, which would offer the network its own things. */
    private static void linkToOwnInterfaceAddsNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        c.setItem(Computer.PCIE, Bench.stack("nic_10g", 1));
        h.onEachTick(() -> b.energy(A));
        BlockPos at = A.east(7);
        b.machine("storage_interface", B, Direction.NORTH);
        LinkEntity link = (LinkEntity) b.machine("entangled_link", at, Direction.NORTH);
        b.fine(Links.bind(b.player, link, Links.targetOf(h.getLevel(), h.absolutePos(B))));
        ResKey log = b.key("minecraft:oak_log");
        h.runAfterDelay(25, () -> {
            b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
            b.fine(b.cable(A, Direction.EAST, at, Direction.WEST));
            b.network(c).insert(null, 0, log, 10, true);
            CardsTests.fit(b, CardsTests.plate(b, at, Direction.WEST), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        });
        h.runAfterDelay(120, () -> {
            b.same(b.network(c).count(log), 10, "logs shown");
            h.succeed();
        });
    }

    /** A computer and a plate that go in one tick, as in an explosion, while an order waits for what lies in the plate. */
    private static void blownUpBaseDropsOnce(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = smelter(b, A, B);
        ResKey ingot = b.key("minecraft:iron_ingot");
        h.runAfterDelay(5, () -> {
            b.network(c).insert(null, 0, b.key("minecraft:raw_iron"), 2, true);
            CardsTests.start(b, b.network(c), ingot, 2);
        });
        h.runAfterDelay(30, () -> {
            PortPlate plate = CardsTests.plate(b, B, Direction.NORTH);
            CardsTests.chest(h, B).clearContent();
            plate.intake().insert(ingot, 2, true);
            ItemStack ssd = c.getItem(Computer.SATA).copy();
            h.setBlock(A, Blocks.AIR);
            h.setBlock(B.north(), Blocks.AIR);
            long lie = lying(h).stream().filter(e -> e.getItem().is(Items.IRON_INGOT)).mapToLong(e -> e.getItem().getCount()).sum();
            long kept = b.networks().storage().vault().drive(DriveItem.id(ssd)).count(ingot);
            b.same(lie + kept, 2, "ingots, " + lie + " of them on the ground");
            h.succeed();
        });
    }

    /** What an order holds and cannot drop waits for its owner when the whole network goes, and comes back once. */
    private static void orderFluidWaitsForItsOwner(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Computer c = b.computer(A);
        ResKey water = ResKey.fluid("minecraft:water"), unknown = new ResKey(ResKey.Kind.ITEM, "removed_mod:old_part", "");
        h.runAfterDelay(5, () -> {
            b.network(c).jobs().add(Job.load(new Job.Saved(new ResAmount(b.key("minecraft:stone"), 1), List.of(), 0, Map.of(water, 3_000L, unknown, 7L), Map.of(), 0, false, 0, 0)));
            h.setBlock(A, Blocks.AIR);
        });
        Computer[] now = new Computer[1];
        h.runAfterDelay(10, () -> now[0] = other.computer(B, "fluid_disk", "ssd"));
        h.runAfterDelay(20, () -> {
            b.same(other.network(now[0]).count(water), 0, "water for another player");
            // No drives, so no room: what it took waits again when it goes.
            now[0] = b.computer(A);
        });
        h.runAfterDelay(30, () -> {
            b.same(b.network(now[0]).jobs().jobs().size(), 1, "orders taken by the owner's new computer");
            h.setBlock(A, Blocks.AIR);
        });
        h.runAfterDelay(40, () -> now[0] = b.computer(A, "fluid_disk", "ssd"));
        h.runAfterDelay(60, () -> {
            Network n = b.network(now[0]);
            b.same(n.count(water), 3_000, "water");
            b.same(n.count(unknown), 7, "items of a removed mod");
            b.same(n.jobs().jobs().size(), 0, "orders left");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ every block
    private static final int STEPS = 1_500;

    /** Places each machine of the mod in turn, one in a tick, and says at the end what went wrong with all of them. */
    private static void everyBlock(GameTestHelper h, BiConsumer<Trial, String> trial) {
        Bench b = new Bench(h), other = new Bench(h);
        List<String> names = Reg.entries().stream().filter(e -> e.registry == Registries.BLOCK && e.get() instanceof EntityBlock && BuiltInRegistries.ITEM.containsKey(e.id)).map(e -> e.id.getPath()).toList();
        List<String> wrong = new ArrayList<>(), tried = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            h.runAfterDelay(1 + i, () -> {
                try {
                    if (b.machine(name, A, Direction.NORTH) instanceof MachineEntity at) {
                        tried.add(name);
                        trial.accept(new Trial(h, b, other, at, new Random(name.hashCode())), name);
                    }
                } catch (RuntimeException e) {
                    wrong.add(name + ": " + e + " at " + e.getStackTrace()[0]);
                }
                for (Bench who : List.of(b, other)) {
                    who.player.closeContainer();
                    who.player.getInventory().clearContent();
                }
                h.setBlock(A, Blocks.AIR);
                lying(h).forEach(ItemEntity::discard);
            });
        }
        h.runAfterDelay(names.size() + 2, () -> {
            Siliconics.LOG.info("Tried {} machines: {}", tried.size(), tried);
            b.check(tried.size() > 30, "only " + tried.size() + " machines were tried");
            b.check(wrong.isEmpty(), wrong.size() + " of " + tried.size() + " went wrong:\n" + String.join("\n", wrong));
            h.succeed();
        });
    }
    private record Trial(GameTestHelper h, Bench b, Bench other, MachineEntity at, Random random) {}

    /** Some of what this mod makes, and things that go into machines. */
    private static List<ItemStack> goods(Random random, int count) {
        List<ItemStack> all = new ArrayList<>();
        Reg.fillTab(all::add);
        all.removeIf(s -> !s.getItem().canFitInsideContainerItems());
        for (Item i : List.of(Items.COAL, Items.LAVA_BUCKET, Items.WATER_BUCKET, Items.BUCKET, Items.IRON_INGOT, Items.COBBLESTONE, Items.QUARTZ, Items.REDSTONE)) for (int k = 0; k < 6; k++) all.add(new ItemStack(i));
        java.util.Collections.shuffle(all, random);
        return all.stream().limit(count).map(s -> s.copyWithCount(1 + random.nextInt(s.getMaxStackSize()))).toList();
    }

    private static void add(Map<String, Long> out, ItemStack s) {
        if (s.isEmpty()) return;
        out.merge(BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), (long) s.getCount(), Long::sum);
        if (!(s.getItem() instanceof CardItem)) return;
        for (ItemStack in : CardItem.modules(s)) add(out, in);
        for (ItemStack in : CardItem.sticks(s)) add(out, in);
    }
    private static Map<String, Long> carried(ServerPlayer... players) {
        Map<String, Long> out = new TreeMap<>();
        for (ServerPlayer p : players) {
            Bench.held(p).forEach(s -> add(out, s));
            add(out, p.containerMenu.getCarried());
        }
        return out;
    }
    private static List<ItemEntity> lying(GameTestHelper h) { return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(A)).inflate(12)); }

    /**
     * Two players click about in one window, and send its buttons with numbers that no real window would send. Then the block is
     * broken. All of it in one tick, so that no machine makes anything out of what it was given.
     */
    private static void windowKeepsItems(Trial t, String name) {
        if (t.at instanceof MenuProvider) keepsItems(t.h, t.b, t.other, t.random, t.at::devices, t.at::open, A);
    }
    private static void keepsItems(GameTestHelper h, Bench b, Bench other, Random random, Consumer<Consumer<NetDevice>> devices, Consumer<ServerPlayer> open, BlockPos at) {
        ServerPlayer[] players = {b.player, other.player};
        for (ServerPlayer p : players) {
            p.setGameMode(GameType.SURVIVAL);
            p.setPos(Vec3.atCenterOf(h.absolutePos(A)).add(1, 0, 1));
            List<ItemStack> goods = goods(random, 30);
            for (int i = 0; i < goods.size(); i++) p.getInventory().setItem(i, goods.get(i).copy());
        }
        devices.accept(d -> b.networks().setAccess(d.id(), Access.ownedBy(b.player.getUUID()).withPlayer(other.player.getUUID(), Set.of(Right.values()))));
        Map<String, Long> before = carried(players);
        for (int step = 0; step < STEPS; step++) {
            ServerPlayer p = players[random.nextInt(2)];
            if (p.containerMenu == p.inventoryMenu) open.accept(p);
            AbstractContainerMenu menu = p.containerMenu;
            if (menu == p.inventoryMenu) break;
            if (random.nextInt(4) > 0 && !menu.slots.isEmpty()) {
                int slot = random.nextInt(menu.slots.size());
                ContainerInput type = ContainerInput.values()[random.nextInt(ContainerInput.values().length)];
                // What a dropped stack does on the ground is not looked at here.
                if (type == ContainerInput.THROW || type == ContainerInput.CLONE) type = ContainerInput.QUICK_MOVE;
                int button = type == ContainerInput.SWAP ? random.nextInt(9) : random.nextInt(2);
                if (type != ContainerInput.QUICK_CRAFT) menu.clicked(slot, button, type, p);
            } else {
                byte[] junk = new byte[random.nextInt(24)];
                random.nextBytes(junk);
                // Small numbers mean something more often than large ones.
                for (int i = 0; i < junk.length; i++) if (random.nextBoolean()) junk[i] = (byte) random.nextInt(12);
                int action = random.nextInt(40) - 4;
                try {
                    Bench.press(p, action, buf -> buf.writeBytes(junk));
                } catch (RuntimeException e) {
                    throw new GameTestAssertException(Component.literal("button " + action + " with " + Arrays.toString(junk) + " threw " + e + " at " + e.getStackTrace()[0]), 0);
                }
            }
            if (random.nextInt(200) == 0) p.closeContainer();
        }
        for (ServerPlayer p : players) p.closeContainer();
        h.setBlock(at, Blocks.AIR);
        Map<String, Long> after = carried(players);
        lying(h).forEach(e -> add(after, e.getItem()));
        // What a cable or a part that was placed by hand gives back when it breaks.
        for (String own : List.of("siliconics:cat5e_cable", "siliconics:world_socket")) if (at != A) after.computeIfPresent(own, (k, n) -> before.get(k));
        b.check(before.equals(after), "it changed what there is: " + difference(before, after));
    }
    /** The same for a plate with cards in it and for a world port, which are parts of a cable. */
    private static void partWindowsKeepItems(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.setBlock(B, Blocks.CHEST);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        b.energy(A);
        h.runAfterDelay(10, () -> {
            PortPlate plate = CardsTests.plate(b, B, Direction.NORTH);
            b.network(c);
            keepsItems(h, b, other, new Random(4), to -> to.accept(plate.device()), p -> plate.device().open(p), B.north());
            lying(h).forEach(ItemEntity::discard);
            for (Bench who : List.of(b, other)) who.player.getInventory().clearContent();
            BlockPos at = B.east(4);
            h.setBlock(at.above(), Blocks.CHEST);
            WorldSocket port = PocketTests.port(b, at, Direction.UP);
            keepsItems(h, b, other, new Random(5), to -> to.accept(port.device()), p -> port.device().open(p), at);
            h.succeed();
        });
    }

    /** Things that nothing can be made of. */
    private static final List<Item> PLAIN = List.of(Items.ROTTEN_FLESH, Items.GHAST_TEAR, Items.POISONOUS_POTATO, Items.ENDER_PEARL, Items.BUCKET, Items.WATER_BUCKET);

    /** Two players at one terminal for some seconds, with every button it has. A bucket of water counts as a bucket and its water. */
    private static void playersShareATerminal(GameTestHelper h, String name) {
        Bench b = new Bench(h), other = new Bench(h);
        Random random = new Random(name.hashCode());
        Computer c = b.computer(A, "ssd");
        BlockPos at = A.east(6);
        MachineEntity terminal = (MachineEntity) b.machine(name, at, Direction.NORTH);
        b.fine(b.cable(A, Direction.EAST, at, Direction.SOUTH));
        h.onEachTick(() -> b.energy(A));
        ServerPlayer[] players = {b.player, other.player};
        long[] had = {0};
        java.util.function.Supplier<Map<String, Long>> all = () -> {
            Map<String, Long> out = carried(players);
            lying(h).forEach(e -> add(out, e.getItem()));
            Drive drive = b.networks().storage().vault().drive(DriveItem.id(c.getItem(Computer.SATA)));
            drive.each((key, n) -> out.merge(key.id(), n, Long::sum));
            List<ItemStack> grid = new ArrayList<>();
            for (ServerPlayer p : players) if (p.containerMenu instanceof TerminalMenu m) { for (int i = 0; i < TerminalMenu.RESULT; i++) if (m.slots.get(i).container != p.getInventory()) grid.add(m.slots.get(i).getItem()); break; }
            grid.forEach(s -> add(out, s));
            long water = out.getOrDefault("minecraft:water_bucket", 0L);
            out.remove("minecraft:water_bucket");
            out.merge("minecraft:bucket", water, Long::sum);
            out.merge("minecraft:water", water * 1_000, Long::sum);
            out.values().removeIf(n -> n == 0);
            return out;
        };
        Map<String, Long> before = new TreeMap<>();
        h.runAfterDelay(10, () -> {
            terminal.devices(d -> b.networks().setAccess(d.id(), Access.ownedBy(b.player.getUUID()).withPlayer(other.player.getUUID(), Set.of(Right.values()))));
            for (ServerPlayer p : players) {
                p.setGameMode(GameType.SURVIVAL);
                p.setPos(Vec3.atCenterOf(h.absolutePos(at)).add(1, 0, 1));
                for (int i = 0; i < 20; i++) { Item item = PLAIN.get(random.nextInt(PLAIN.size())); p.getInventory().setItem(i, new ItemStack(item, 1 + random.nextInt(item.getDefaultMaxStackSize()))); }
                terminal.open(p);
            }
            for (Item item : PLAIN) b.network(c).insert(null, 0, b.key(new ItemStack(item)), 100, true);
            b.network(c).insert(null, 0, b.key("minecraft:rotten_flesh"), 400, true);
            before.putAll(all.get());
        });
        h.onEachTick(() -> {
            if (h.getTick() <= 15 || h.getTick() > 250) return;
            for (int step = 0; step < 12; step++) {
                ServerPlayer p = players[random.nextInt(2)];
                if (p.containerMenu == p.inventoryMenu) terminal.open(p);
                AbstractContainerMenu menu = p.containerMenu;
                String what;
                switch (random.nextInt(10)) {
                    case 0, 1, 2, 3 -> {
                        int id = random.nextInt(9);
                        boolean right = random.nextBoolean(), shift = random.nextBoolean();
                        what = "a click on entry " + id + (right ? " right" : "") + (shift ? " shift" : "");
                        Bench.press(p, TerminalMenu.CLICK, buf -> { buf.writeVarInt(id); buf.writeByte(right ? 1 : 0); buf.writeBoolean(shift); });
                    }
                    case 4 -> {
                        int action = random.nextInt(40);
                        what = "button " + action;
                        // A file that is written or deleted is made of nothing, as it should be.
                        if (action == TerminalMenu.WRITE_STICK) continue;
                        byte[] junk = new byte[random.nextInt(12)];
                        for (int i = 0; i < junk.length; i++) junk[i] = (byte) random.nextInt(4);
                        Bench.press(p, action, buf -> buf.writeBytes(junk));
                    }
                    case 5 -> {
                        what = "a filled grid";
                        ResKey key = b.key(new ItemStack(PLAIN.get(random.nextInt(4))));
                        Bench.press(p, TerminalMenu.FILL, buf -> {
                            buf.writeBoolean(random.nextBoolean());
                            buf.writeVarInt(9);
                            for (int i = 0; i < 9; i++) { buf.writeVarInt(1); dev.siliconics.terminal.TerminalWire.writeKey(buf, key); }
                        });
                    }
                    default -> {
                        int slot = random.nextInt(menu.slots.size());
                        ContainerInput type = List.of(ContainerInput.PICKUP, ContainerInput.QUICK_MOVE, ContainerInput.SWAP, ContainerInput.PICKUP_ALL).get(random.nextInt(4));
                        what = type + " in slot " + slot;
                        menu.clicked(slot, type == ContainerInput.SWAP ? random.nextInt(9) : random.nextInt(2), type, p);
                    }
                }
                if (random.nextInt(100) == 0) { p.closeContainer(); terminal.open(p); }
                Map<String, Long> now = all.get();
                b.check(before.equals(now), "at tick " + h.getTick() + " after " + what + " there is a difference of " + difference(before, now));
                had[0]++;
            }
        });
        h.runAfterDelay(260, () -> {
            b.check(had[0] > 2_000, "only " + had[0] + " steps were made");
            h.succeed();
        });
    }

    private static String difference(Map<String, Long> before, Map<String, Long> after) {
        Map<String, Long> out = new TreeMap<>(after);
        before.forEach((k, n) -> out.merge(k, -n, Long::sum));
        out.values().removeIf(n -> n == 0);
        return out.toString();
    }

    /** A player has a window open when the owner takes all their rights away. What they click and send after that changes nothing. */
    private static void closedToStrangers(Trial t, String name) {
        Bench b = t.b;
        ServerPlayer guest = t.other.player;
        Random random = t.random;
        if (!(t.at instanceof MenuProvider)) return;
        guest.setGameMode(GameType.SURVIVAL);
        guest.setPos(Vec3.atCenterOf(t.h.absolutePos(A)).add(1, 0, 1));
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.setPos(guest.position());
        List<ItemStack> goods = goods(random, 36);
        for (int i = 0; i < goods.size(); i++) b.player.getInventory().setItem(i, goods.get(i).copy());
        t.at.open(b.player);
        AbstractContainerMenu owners = b.player.containerMenu;
        if (owners == b.player.inventoryMenu) return;
        for (int slot = 0; slot < owners.slots.size(); slot++) if (owners.slots.get(slot).container == b.player.getInventory()) owners.clicked(slot, 0, ContainerInput.QUICK_MOVE, b.player);
        b.player.closeContainer();
        t.at.devices(d -> b.networks().setAccess(d.id(), Access.ownedBy(b.player.getUUID()).withPlayer(guest.getUUID(), Set.of(Right.values()))));
        t.at.open(guest);
        AbstractContainerMenu menu = guest.containerMenu;
        t.at.devices(d -> b.networks().setAccess(d.id(), Access.ownedBy(b.player.getUUID())));
        var registries = t.h.getLevel().registryAccess();
        CompoundTag before = t.at.saveWithFullMetadata(registries);
        for (int step = 0; step < STEPS && guest.containerMenu == menu; step++) {
            if (random.nextBoolean() && !menu.slots.isEmpty()) {
                menu.clicked(random.nextInt(menu.slots.size()), 0, random.nextInt(3) == 0 ? ContainerInput.PICKUP : ContainerInput.QUICK_MOVE, guest);
            } else {
                byte[] junk = new byte[random.nextInt(24)];
                for (int i = 0; i < junk.length; i++) junk[i] = (byte) random.nextInt(12);
                Bench.press(guest, random.nextInt(40), buf -> buf.writeBytes(junk));
            }
        }
        guest.closeContainer();
        CompoundTag after = t.at.saveWithFullMetadata(registries);
        b.check(before.equals(after), "a stranger changed it to " + after + " from " + before);
        b.check(carried(guest).isEmpty(), "a stranger took " + carried(guest));
    }

    /** A block that is saved and loaded holds the same as before. */
    private static void reloadKeepsAll(Trial t, String name) {
        GameTestHelper h = t.h;
        Bench b = t.b;
        b.player.setGameMode(GameType.SURVIVAL);
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(A)).add(1, 0, 1));
        if (t.at instanceof Faces.Energy e && e.energyAt(null) != null) b.energy(A, 12_345);
        t.at.open(b.player);
        for (int round = 0; round < 12; round++) {
            List<ItemStack> goods = goods(t.random, 36);
            for (int i = 0; i < goods.size(); i++) b.player.getInventory().setItem(i, goods.get(i).copy());
            AbstractContainerMenu menu = b.player.containerMenu;
            if (menu == b.player.inventoryMenu) break;
            for (int slot = 0; slot < menu.slots.size(); slot++) if (menu.slots.get(slot).container == b.player.getInventory()) menu.clicked(slot, 0, ContainerInput.QUICK_MOVE, b.player);
        }
        b.player.closeContainer();
        var registries = h.getLevel().registryAccess();
        BlockPos pos = h.absolutePos(A);
        CompoundTag before = t.at.saveWithFullMetadata(registries);
        h.getLevel().removeBlockEntity(pos);
        h.getLevel().setBlockEntity(BlockEntity.loadStatic(pos, h.getBlockState(A), before.copy(), registries));
        BlockEntity again = h.getLevel().getBlockEntity(pos);
        b.networks().attach(again);
        CompoundTag after = again.saveWithFullMetadata(registries);
        b.check(before.equals(after), "it came back as " + after + " and was " + before);
    }
}

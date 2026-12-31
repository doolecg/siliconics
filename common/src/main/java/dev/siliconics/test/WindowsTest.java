package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.Fabricator;
import dev.siliconics.automation.FabricatorMenu;
import dev.siliconics.automation.FilterMenu;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.automation.PlateMenu;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.computer.PcMenu;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.OsLabel;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.VaultSave;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.nas.NasMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.practice.Builder;
import dev.siliconics.practice.Stations;
import dev.siliconics.terminal.TerminalEntity;
import dev.siliconics.terminal.TerminalMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Several players at the screens of one base at once: each opens a real screen through the block or device, clicks all slots,
 * sends buttons with random arguments, leaves with things on the cursor and breaks machines that others have open. All stacks
 * in players, containers, on the floor and on the drives are counted around each single action.
 */
final class WindowsTest {
    private static final int TOWER = -10, SWITCH = -8, NAS = -6, TAPE = -4, ROUTER = -2, SCREEN = 0, PATTERN = 1, JOBS = 2, WARNINGS = 3, SMALL = 8,
            READER = 10, FAB = 11, FAB2 = 12, CHEST = 14, FURNACE = 16, STOCK = 18, BARREL = 20;
    private static final int[] GENERATORS = {-14, -13, -12};
    /** Devices with a screen, opened with {@code device.open} as the block and the network map do. */
    private static final int[] DEVICES = {TOWER, SWITCH, NAS, TAPE, ROUTER, SCREEN, PATTERN, JOBS, WARNINGS, SMALL, READER, FAB, FAB2};
    private static final int[] CONTAINERS = {CHEST, FURNACE, STOCK, BARREL};
    private static final int[] PLATED = {CHEST, FURNACE, STOCK, BARREL};
    private static final int[] BREAKABLE = {TOWER, NAS, TAPE, ROUTER, SCREEN, PATTERN, JOBS, WARNINGS, READER, FAB, FAB2};
    private static final int SETTLE = 240, TICKS = 6_000;

    static void register(String count) {
        int crew = Integer.parseInt(count);
        SharedGameTests.alone("windows", 200_000, h -> new WindowsTest(h, crew).start());
    }

    private final GameTestHelper h;
    private final ServerLevel level;
    private final Bench owner;
    private final Stations s;
    private final List<Member> team = new ArrayList<>();
    private final long seed = Long.getLong("siliconicsSeed", System.nanoTime());
    private final Random random = new Random(seed);
    private final Map<String, Integer> did = new TreeMap<>(), screens = new TreeMap<>(), clicks = new TreeMap<>(), presses = new TreeMap<>();
    private Map<String, Long> first, last;
    /** Where every kind of thing lay when it was last counted for it, for the report of a loss. */
    private Map<String, List<String>> places;
    private String place = "";
    private boolean running;
    private int ticks;
    /** The machine that is broken now, as its place along the base, or none. */
    private Integer broken;
    private Block brokenBlock;
    private int brokenFor;

    private WindowsTest(GameTestHelper h, int crew) {
        this.h = h;
        level = h.getLevel();
        owner = new Bench(h);
        s = new Stations(owner.player);
        for (int i = 0; i < crew; i++) team.add(new Member(i));
    }

    private final class Member {
        final int id;
        Bench b = new Bench(h);
        /** The place the open screen was opened from. */
        int at;

        Member(int id) { this.id = id; }

        boolean open() { return b.player.containerMenu != b.player.inventoryMenu; }
        void stand(int x) {
            b.player.setPos(Vec3.atBottomCenterOf(pos(x).south(1 + id % 2)));
            level.getChunkSource().move(b.player);
        }
        /** Does something that may move things but never make or lose any. */
        void step(String what, Runnable action) {
            did(what);
            String context = "player " + id + " did \"" + what + "\", screen " + screen() + ", cursor before " + b.player.containerMenu.getCarried();
            Map<String, Long> was = worth();
            try {
                action.run();
            } catch (GameTestAssertException e) {
                throw e;
            } catch (RuntimeException e) {
                e.printStackTrace();
                check(false, "after " + context + ", it threw " + e);
            }
            same(was, "after " + context, false);
        }
        String screen() { return open() ? b.player.containerMenu.getClass().getSimpleName() + " at " + at : "none"; }

        void openSomething() {
            int pick = random.nextInt(DEVICES.length + CONTAINERS.length + PLATED.length + 8);
            // The terminals, the NAS and the computer have the most to click, so they come up more often.
            if (pick >= DEVICES.length + CONTAINERS.length + PLATED.length) {
                pick = -1;
                openDevice(new int[] {SCREEN, PATTERN, NAS, TOWER}[random.nextInt(4)]);
            } else if (pick < DEVICES.length) {
                openDevice(DEVICES[pick]);
            } else if (pick < DEVICES.length + CONTAINERS.length) {
                int x = CONTAINERS[pick - DEVICES.length];
                step("open the block at " + x, () -> {
                    at = x;
                    stand(x);
                    level.getBlockState(pos(x)).useWithoutItem(level, b.player, hit(pos(x), Direction.SOUTH));
                });
            } else {
                int x = PLATED[pick - DEVICES.length - CONTAINERS.length];
                step("open the plate at " + x, () -> {
                    at = x;
                    stand(x);
                    plate(x).use(b.player, ItemStack.EMPTY, hit(pos(x).above(), Direction.UP));
                });
            }
            if (open()) screens.merge(b.player.containerMenu.getClass().getSimpleName(), 1, Integer::sum);
        }
        private void openDevice(int x) {
            if (broken != null && broken == x) return;
            if (x >= GENERATORS[0] && x <= GENERATORS[2]) return;
            step("open the device at " + x, () -> {
                at = x;
                stand(x);
                device(x).open(b.player);
            });
            // A running computer shows its desktop first, so without this the parts might never come up.
            if (b.player.containerMenu instanceof PcMenu && random.nextBoolean()) step("turn to the other window", () -> Bench.press(b.player, PcMenu.TURN, buf -> {}));
        }
        /** A generator is no network screen, so it is opened as a block. */
        void openGenerator() {
            int x = GENERATORS[random.nextInt(3)];
            step("open the generator at " + x, () -> {
                at = x;
                stand(x);
                level.getBlockState(pos(x)).useWithoutItem(level, b.player, hit(pos(x), Direction.SOUTH));
            });
            if (open()) screens.merge(b.player.containerMenu.getClass().getSimpleName(), 1, Integer::sum);
        }

        void act() {
            if (!open()) {
                if (random.nextInt(12) == 0) openGenerator();
                else openSomething();
                return;
            }
            var menu = b.player.containerMenu;
            // What the game does in every tick for the player who looks.
            step("look", menu::broadcastChanges);
            if (!open() || b.player.containerMenu != menu) return;
            if (random.nextInt(200) == 0) { step("leave the game", this::leave); return; }
            if (random.nextInt(18) == 0) { step("close", b.player::closeContainer); return; }
            if (random.nextInt(5) == 0) { button(); return; }
            if (!menu.stillValid(b.player)) { step("close a screen that is no longer valid", b.player::closeContainer); return; }
            // Some screens have no slots, and the game has no click for them.
            if (menu.slots.isEmpty()) return;
            switch (random.nextInt(10)) {
                case 0, 1 -> click(slot(), random.nextInt(2), ContainerInput.PICKUP);
                case 2, 3 -> click(slot(), random.nextInt(2), ContainerInput.QUICK_MOVE);
                case 4 -> click(slot(), random.nextInt(8) == 0 ? 40 : random.nextInt(9), ContainerInput.SWAP);
                case 5 -> click(slot(), random.nextInt(2), ContainerInput.THROW);
                case 6 -> click(slot(), 0, ContainerInput.PICKUP_ALL);
                case 7 -> click(-999, random.nextInt(2), ContainerInput.PICKUP);
                default -> drag();
            }
        }
        /** Any slot but the result of a crafting grid, which uses up what is in the grid. */
        private int slot() {
            var menu = b.player.containerMenu;
            int at = random.nextInt(menu.slots.size());
            return menu instanceof TerminalMenu && at == TerminalMenu.RESULT ? 0 : at;
        }
        private String in(int slot) { var m = b.player.containerMenu; return slot >= 0 && slot < m.slots.size() ? m.getSlot(slot).getItem().toString() : "outside"; }
        private void click(int slot, int button, ContainerInput how) {
            var menu = b.player.containerMenu;
            clicks.merge(menu.getClass().getSimpleName(), 1, Integer::sum);
            step(how + " button " + button + " on slot " + slot + " holding " + in(slot), () -> menu.clicked(slot, button, how, b.player));
        }
        private void drag() {
            var menu = b.player.containerMenu;
            int way = random.nextInt(2);
            List<Integer> over = new ArrayList<>();
            for (int i = 0, n = 2 + random.nextInt(5); i < n; i++) over.add(slot());
            clicks.merge(menu.getClass().getSimpleName(), 1, Integer::sum);
            step("drag button " + way + " over slots " + over, () -> {
                menu.clicked(-999, way << 2, ContainerInput.QUICK_CRAFT, b.player);
                for (int at : over) if (at >= 0) menu.clicked(at, way << 2 | 1, ContainerInput.QUICK_CRAFT, b.player);
                menu.clicked(-999, way << 2 | 2, ContainerInput.QUICK_CRAFT, b.player);
            });
        }
        /** A button of the screen, through the path of a real packet, which drops one whose arguments are too short. */
        private void button() {
            var menu = b.player.containerMenu;
            int action = random.nextInt(30) - 4;
            // These start orders, which use things up.
            if (menu instanceof TerminalMenu && action == TerminalMenu.START || menu instanceof FabricatorMenu && action == FabricatorMenu.START) return;
            byte[] extra = new byte[random.nextInt(24)];
            for (int i = 0; i < extra.length; i++) extra[i] = (byte) (random.nextInt(5) == 0 ? random.nextInt(256) : random.nextInt(8));
            presses.merge(menu.getClass().getSimpleName(), 1, Integer::sum);
            if (menu instanceof NasMenu && random.nextInt(4) == 0) {
                var arrays = nas().arrays();
                if (!arrays.isEmpty()) {
                    UUID array = arrays.get(random.nextInt(arrays.size())).id();
                    boolean force = random.nextBoolean();
                    step("remove array, force " + force, () -> Bench.press(b.player, NasMenu.REMOVE, buf -> { buf.writeUUID(array); buf.writeBoolean(force); }));
                    return;
                }
                int levelAt = random.nextInt(5), mask = random.nextInt(256);
                step("make array " + levelAt + " of bays " + mask, () -> Bench.press(b.player, NasMenu.MAKE, buf -> { buf.writeVarInt(levelAt); buf.writeVarInt(mask); }));
                return;
            }
            if (menu instanceof TerminalMenu && random.nextInt(3) == 0) {
                int entry = random.nextInt(60), mouse = random.nextInt(2);
                boolean shift = random.nextBoolean();
                step("click entry " + entry + " of the list, button " + mouse + " shift " + shift,
                        () -> Bench.press(b.player, TerminalMenu.CLICK, buf -> { buf.writeVarInt(entry); buf.writeByte(mouse); buf.writeBoolean(shift); }));
                return;
            }
            // These two read an item from the message, which random bytes almost never make.
            if ((menu instanceof PlateMenu && action == PlateMenu.SAMPLE || menu instanceof FilterMenu && action == FilterMenu.SAMPLE) && random.nextInt(3) > 0) {
                int index = random.nextInt(12);
                ItemStack shown = b.player.getInventory().getItem(random.nextInt(36)).copy();
                step("drag a sample of " + shown + " onto " + index, () -> Bench.press(b.player, action, buf -> { buf.writeVarInt(index); ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, shown); }));
                return;
            }
            step("press action " + action + " with " + java.util.Arrays.toString(extra), () -> Bench.press(b.player, action, buf -> buf.writeBytes(extra)));
        }
        /** The connection breaks with the screen open, and the player comes back with what they had. */
        void leave() {
            var gone = b.player;
            gone.connection.onDisconnect(new DisconnectionDetails(Component.literal("test")));
            check(gone.isRemoved(), "player " + id + " is still in the world");
            check(gone.containerMenu.getCarried().isEmpty() || gone.containerMenu == gone.inventoryMenu, "player " + id + " left and the cursor still holds " + gone.containerMenu.getCarried());
            b = new Bench(h);
            b.player.setGameMode(GameType.SURVIVAL);
            for (int i = 0; i < gone.getInventory().getContainerSize(); i++) b.player.getInventory().setItem(i, gone.getInventory().removeItemNoUpdate(i));
            stand(SCREEN);
            allow();
        }
    }
    private void did(String what) { did.merge(what.replaceAll("[ ,]*(\\b(button|slot|at|entry|force|action)\\b|\\d).*", ""), 1, Integer::sum); }

    // ------------------------------------------------------------------ breaking
    private void breakOne(Member m) {
        List<Integer> watched = new ArrayList<>();
        for (Member o : team) if (o != m && o.open()) for (int x : BREAKABLE) if (o.at == x) watched.add(x);
        int x = watched.isEmpty() ? BREAKABLE[random.nextInt(BREAKABLE.length)] : watched.get(random.nextInt(watched.size()));
        if (m.open()) m.step("close", m.b.player::closeContainer);
        List<Member> looking = new ArrayList<>();
        for (Member o : team) if (o.open() && o.at == x && o.b.player.containerMenu.stillValid(o.b.player)) looking.add(o);
        did.merge("break under others' screens", looking.size(), Integer::sum);
        brokenBlock = level.getBlockState(pos(x)).getBlock();
        m.stand(x);
        m.step("break the machine at " + x, () -> {
            var inventory = m.b.player.getInventory();
            ItemStack had = inventory.getSelectedItem();
            inventory.setSelectedItem(new ItemStack(Items.DIAMOND_PICKAXE));
            check(m.b.player.gameMode.destroyBlock(pos(x)), "the machine at " + x + " could not be broken");
            inventory.setSelectedItem(had);
        });
        broken = x;
        brokenFor = 0;
        for (Member o : looking) {
            check(!o.open() || !o.b.player.containerMenu.stillValid(o.b.player), "the screen " + o.screen() + " of player " + o.id + " stays valid after its machine was broken");
        }
    }
    private void putBack(Member m) {
        int x = broken;
        ItemStack found = null;
        for (ItemEntity e : floor()) if (e.getItem().is(brokenBlock.asItem())) found = e.getItem();
        for (Member o : team) for (ItemStack stack : o.b.player.getInventory()) if (found == null && stack.is(brokenBlock.asItem())) found = stack;
        // On a cursor or in the network: try again later.
        if (found == null) return;
        ItemStack from = found;
        if (m.open()) m.step("close", m.b.player::closeContainer);
        if (from.isEmpty()) return;
        m.stand(x);
        m.step("put back the machine at " + x, () -> {
            var player = m.b.player;
            ItemStack had = player.getItemInHand(InteractionHand.MAIN_HAND);
            boolean mine = had == from;
            ItemStack one = from.split(1);
            player.setItemInHand(InteractionHand.MAIN_HAND, one);
            // So that it faces south, as the base was built, and the cables find their ports.
            player.setYRot(180);
            player.gameMode.useItemOn(player, level, one, InteractionHand.MAIN_HAND, hit(pos(x).below(), Direction.UP));
            ItemStack left = player.getItemInHand(InteractionHand.MAIN_HAND);
            player.setItemInHand(InteractionHand.MAIN_HAND, mine ? from : had);
            if (!left.isEmpty()) floorDrop(left);
        });
        check(level.getBlockState(pos(x)).is(brokenBlock), "the machine at " + x + " was not put back");
        broken = null;
        for (Member o : team) {
            check(!o.open() || o.at != x || !o.b.player.containerMenu.stillValid(o.b.player), "the old screen " + o.screen() + " of player " + o.id + " is valid again after the machine was put back");
        }
        // Before the cables: the new block belongs to whoever placed it. A device joins a tick late, and has no rights to set before.
        owner.networks().attach(level.getBlockEntity(pos(x)));
        allow();
        // Parts first: the second network port of the computer is on a card.
        if (x == TOWER || x == NAS) refit(m, x);
        relay(x);
        allow();
    }
    /** Puts parts back into a computer or NAS that was broken, so that the base goes on working: the very stacks that fell out. */
    private void refit(Member m, int x) {
        m.step("fit parts again at " + x, () -> {
            var slots = s.container(Builder.at(x));
            if (x == NAS) {
                for (int i = 0; i < 7; i++) fit(slots, i, stack -> stack.is(Bench.stack("hdd_16", 1).getItem()) && !OsLabel.on(stack));
                return;
            }
            String[] parts = {"motherboard_server", "cpu_octo", "cooler_liquid", "psu_gold", "ram_16"};
            for (int i = 0; i < parts.length; i++) {
                var item = Bench.stack(parts[i], 1).getItem();
                fit(slots, new int[] {Computer.BOARD, Computer.CPU, Computer.COOLER, Computer.PSU, Computer.RAM}[i], stack -> stack.is(item));
            }
            var card = Bench.stack("nic_10g", 1).getItem();
            fit(slots, Computer.PCIE, stack -> stack.is(card));
            fit(slots, Computer.OS, OsLabel::on);
        });
    }
    private void fit(Container into, int slot, Predicate<ItemStack> wanted) {
        if (!into.getItem(slot).isEmpty()) return;
        for (ItemEntity e : floor()) if (wanted.test(e.getItem())) { into.setItem(slot, e.getItem().split(1)); return; }
        for (Member o : team) for (ItemStack stack : o.b.player.getInventory()) if (wanted.test(stack)) { into.setItem(slot, stack.split(1)); return; }
    }
    private void floorDrop(ItemStack stack) {
        var at = Vec3.atCenterOf(pos(SCREEN).south(3));
        level.addFreshEntity(new ItemEntity(level, at.x, at.y, at.z, stack));
    }
    /** The cables of a machine dropped when it was broken, so they are laid again as the base lays them. */
    private void relay(int x) {
        var to = Builder.at(x);
        var sw = Builder.at(SWITCH);
        var small = Builder.at(SMALL);
        switch (x) {
            case TOWER -> { for (int i = 0; i < 2; i++) lay(CableType.CAT6A, 11, to, Direction.EAST, sw, Direction.WEST); }
            case NAS -> { for (int i = 0; i < 2; i++) lay(CableType.CAT6A, 5, to, Direction.WEST, sw, Direction.EAST); }
            case TAPE -> lay(CableType.CAT6A, 14, to, Direction.UP, sw, Direction.UP);
            case ROUTER -> lay(CableType.CAT6A, 1, to, Direction.UP, sw, Direction.UP);
            case SCREEN, PATTERN -> lay(CableType.CAT6A, 4, to, Direction.NORTH, sw, Direction.UP);
            case JOBS, WARNINGS -> lay(CableType.CAT6A, 0, to, Direction.NORTH, small, Direction.WEST);
            default -> lay(CableType.CAT6A, 9, small, Direction.NORTH, to, Direction.NORTH);
        }
        // Whichever generator still has a socket free.
        if (x == TOWER || x == NAS || x == TAPE || x == ROUTER) for (int generator : GENERATORS) {
            var run = device(generator);
            if (owner.networks().freePort(run, CableType.POWER).isEmpty()) continue;
            lay(CableType.POWER, -1, Builder.at(generator), Direction.UP, to, Direction.UP);
            break;
        }
    }
    private void lay(CableType type, int colour, BlockPos from, Direction fromSide, BlockPos to, Direction toSide) {
        try {
            s.data(type, colour, Builder.side(from, fromSide), Builder.side(to, toSide));
        } catch (IllegalStateException e) {
            did.merge("cable not laid again", 1, Integer::sum);
            say("cable not laid again: %s", e.getMessage());
        }
    }

    // ------------------------------------------------------------------ the places
    private BlockPos pos(int x) { return s.on(Builder.at(x)); }
    private static BlockHitResult hit(BlockPos pos, Direction side) { return new BlockHitResult(Vec3.atCenterOf(pos).relative(side, .5), side, pos, false); }
    private NetDevice device(int x) { return ((MachineEntity) level.getBlockEntity(pos(x))).deviceAt(Direction.UP, 0); }
    private PortPlate plate(int x) { return s.plate(Builder.at(x)); }
    private Nas nas() { return ((NasEntity) level.getBlockEntity(pos(NAS))).nas(); }
    private List<ItemEntity> floor() { return level.getEntitiesOfClass(ItemEntity.class, new AABB(-40, -64, -30, 40, -30, 30)); }

    private void allow() {
        for (int x : DEVICES) if (broken == null || broken != x) allow(device(x).id());
        for (int x : PLATED) allow(plate(x).device().id());
        for (int x : GENERATORS) allow(device(x).id());
    }
    private void allow(long id) {
        for (Member m : team) grant(id, m.b.player.getUUID());
        // The one who lays the cables again.
        grant(id, owner.player.getUUID());
    }
    private void grant(long id, UUID who) { owner.networks().setAccess(id, owner.networks().access(id).withPlayer(who, Set.of(Right.values()))); }

    // ------------------------------------------------------------------ counting
    private Map<String, Long> worth() {
        Map<String, Long> out = new TreeMap<>();
        Set<UUID> drives = new java.util.HashSet<>();
        for (int x : DEVICES) count(out, drives, x);
        for (int x : GENERATORS) count(out, drives, x);
        for (int x : CONTAINERS) count(out, drives, x);
        for (int x : PLATED) {
            place = "plate " + x;
            for (ItemStack stack : plate(x).contents()) add(out, drives, stack);
        }
        for (Member m : team) {
            var player = m.b.player;
            place = "player " + m.id;
            for (ItemStack stack : player.getInventory()) add(out, drives, stack);
            add(out, drives, player.containerMenu.getCarried());
            if (player.containerMenu != player.inventoryMenu) add(out, drives, player.inventoryMenu.getCarried());
        }
        for (ItemEntity e : floor()) {
            place = "floor " + e.position() + " age " + e.getAge();
            add(out, drives, e.getItem());
        }
        // What the drives hold, wherever their items are, with what failed drives and removed arrays left behind.
        VaultSave vault = owner.networks().storage().vault().save(true);
        place = "store";
        for (var d : vault.drives()) stored(out, d.contents());
        for (var a : vault.arrays()) stored(out, a.contents());
        for (var w : vault.wrecks()) stored(out, w.contents());
        return out;
    }
    /** A placed machine counts as its item, so that breaking and placing it must even out. */
    private void count(Map<String, Long> out, Set<UUID> drives, int x) {
        BlockEntity be = level.getBlockEntity(pos(x));
        if (be == null) return;
        place = "block " + x;
        add(out, drives, new ItemStack(be.getBlockState().getBlock()));
        if (be instanceof Container c) each(out, drives, c);
        if (be instanceof MachineEntity m) {
            if (m.upgrades() != null) each(out, drives, m.upgrades());
            if (!(be instanceof Container) && m.deviceAt(Direction.UP, 0) instanceof Container c) each(out, drives, c);
        }
        if (be instanceof TerminalEntity t) {
            each(out, drives, t.terminal().cards());
            if (t.terminal().grid() != null) each(out, drives, t.terminal().grid());
        }
        if (be instanceof MemoryReader r) each(out, drives, r.sticks());
        if (be instanceof Fabricator f) each(out, drives, f.stick());
    }
    private void each(Map<String, Long> out, Set<UUID> drives, Container c) { for (int i = 0; i < c.getContainerSize(); i++) add(out, drives, c.getItem(i)); }
    private void add(Map<String, Long> out, Set<UUID> drives, ItemStack stack) {
        if (stack.isEmpty()) return;
        UUID drive = DriveItem.id(stack);
        if (drive != null) check(drives.add(drive) && stack.getCount() == 1, "the drive " + drive + " is there twice, " + stack + ", after " + did);
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        // Cables come off with a broken machine and are laid again for free.
        if (id.getPath().endsWith("_cable")) return;
        String key = kind(stack);
        out.merge(key, (long) stack.getCount(), Long::sum);
        lies(key, stack.getCount());
        String outer = place;
        place += ", in " + id.getPath();
        for (ItemStack in : CardItem.modules(stack)) add(out, drives, in);
        for (ItemStack in : CardItem.sticks(stack)) add(out, drives, in);
        place = outer;
    }
    private void lies(String key, long n) { if (places != null) places.computeIfAbsent(key, k -> new ArrayList<>()).add(n + " in " + place); }
    /** The mod's own items carry figures and settings that change, so they count by kind. */
    private String kind(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("siliconics") || stack.isDamageableItem() ? id.toString() : name(owner.key(stack));
    }
    private static String name(ResKey key) { return key.id().startsWith("siliconics:") ? key.id() : key.id() + key.data(); }
    private void stored(Map<String, Long> out, Map<ResKey, Long> contents) {
        // Recipe files are copies of what is on a stick, not things.
        contents.forEach((key, n) -> { if (!RecipeFiles.is(key)) {
            out.merge(name(key), n, Long::sum);
            lies(name(key), n);
            // A stored card has its modules and sticks still in it.
            if (key.kind() != ResKey.Kind.ITEM) return;
            ItemStack one = Keys.in(level.registryAccess()).stack(key, 1);
            for (List<ItemStack> in : List.of(CardItem.modules(one), CardItem.sticks(one))) for (ItemStack each : in) {
                out.merge(kind(each), n * each.getCount(), Long::sum);
                lies(kind(each), n * each.getCount());
            }
        } });
    }
    /** @param burns whether time has passed, in which the generators may have burnt some of their coal */
    private void same(Map<String, Long> was, String when, boolean burns) {
        var before = places;
        places = before == null ? null : new TreeMap<>();
        Map<String, Long> now = worth();
        var after = places;
        places = null;
        List<String> wrong = new ArrayList<>();
        var all = new TreeSet<>(was.keySet());
        all.addAll(now.keySet());
        for (String key : all) {
            long a = was.getOrDefault(key, 0L), b = now.getOrDefault(key, 0L);
            if (burns && key.equals("minecraft:coal_block") ? b > a : a != b) wrong.add(key + ": " + a + " became " + b + (before == null ? "" : ", it lay " + before.get(key) + " and now lies " + after.get(key)));
        }
        check(wrong.isEmpty(), when + " (tick " + ticks + "), " + wrong.stream().limit(8).toList());
    }
    private void check(boolean ok, String otherwise) { owner.check(ok, "seed " + seed + ": " + otherwise); }

    // ------------------------------------------------------------------ the course of it
    private void start() {
        say("%d players, seed %d", team.size(), seed);
        h.onEachTick(this::tick);
        level.getChunkSource().move(owner.player);
        force(true);
        s.run("fill -17 -60 -4 21 -52 8 air");
        s.run("fill -17 -61 -4 21 -61 8 smooth_stone");
        s.run("fill -17 -60 -3 21 -57 -3 gray_concrete");
        s.baseAt(BlockPos.ZERO);
        h.runAfterDelay(SETTLE, () -> {
            var net = owner.network(device(TOWER));
            for (int i = 0; i < 24; i++) {
                ItemStack paper = paper(i);
                owner.same(net.insert(null, 0, owner.key(paper), 200, true), 200, "stored " + paper);
            }
            for (String item : new String[] {"emerald", "name_tag", "diamond"}) owner.same(net.insert(null, 0, owner.key("minecraft:" + item), 300, true), 300, "stored " + item);
            ItemStack card = Bench.stack("item_card", 1);
            CardItem.setModules(card, List.of(Bench.stack("stack_module", 1)));
            long modules = worth().getOrDefault("siliconics:stack_module", 0L);
            owner.same(net.insert(null, 0, owner.key(card), 1, true), 1, "stored " + card);
            owner.same(CardItem.modules(Keys.in(level.registryAccess()).stack(owner.key(card), 1)).size(), 1, "modules in the stored card");
            owner.same(worth().getOrDefault("siliconics:stack_module", 0L), modules + 1, "stack modules counted with one more in a stored card");
            for (Member m : team) {
                m.b.player.setGameMode(GameType.SURVIVAL);
                m.stand(SCREEN);
                supply(m);
            }
            allow();
            h.runAfterDelay(40, () -> {
                first = last = worth();
                running = true;
            });
        });
    }
    private static ItemStack paper(int kind) {
        ItemStack paper = new ItemStack(Items.PAPER);
        paper.set(DataComponents.CUSTOM_NAME, Component.literal("kind " + kind));
        return paper;
    }
    private void supply(Member m) {
        List<ItemStack> spare = new ArrayList<>();
        for (String item : new String[] {"hdd_16", "ssd", "sfp_transceiver", "qsfp_transceiver", "firewall_module", "backup_tape", "speed_module", "stack_module", "item_card", "ram_16", "cpu_octo", "nic_10g", "gpu",
                "hdd", "motherboard_server", "psu_gold", "cooler_liquid", "efficiency_module"}) {
            try {
                spare.add(Bench.stack(item, item.endsWith("module") || item.equals("item_card") ? 8 : 2));
            } catch (java.util.NoSuchElementException e) {
                did.merge("no item " + item, 1, Integer::sum);
            }
        }
        spare.add(Bench.stack("recipe_stick", 8));
        spare.add(s.stick("stick", 4, "", "oak_planks", 2));
        spare.add(Bench.stack("minecraft:coal_block", 16));
        spare.add(Bench.stack("minecraft:emerald", 40));
        spare.add(Bench.stack("minecraft:name_tag", 12));
        ItemStack paper = paper(m.id);
        paper.setCount(40);
        spare.add(paper);
        // The hotbar first, so that swaps move something, and empty slots for what comes in.
        for (int i = 0; i < spare.size(); i++) m.b.player.getInventory().setItem(i, spare.get(i));
        check(RecipeStick.read(spare.get(spare.size() - 5)) != null, "the written stick is blank");
    }

    private void tick() {
        if (!running) return;
        same(last, "between two actions", true);
        if (++ticks % 200 == 0) allow();
        for (Member m : List.copyOf(team)) if (random.nextInt(4) == 0) m.act();
        if (broken == null && ticks % 150 == 0) breakOne(team.get(random.nextInt(team.size())));
        else if (broken != null && ++brokenFor % 30 == 0) putBack(team.get(random.nextInt(team.size())));
        places = new TreeMap<>();
        last = worth();
        if (ticks % 1_000 == 0) say("tick %d, nothing lost or copied so far", ticks);
        if (ticks >= TICKS) finish();
    }
    private void finish() {
        running = false;
        for (Member m : team) if (m.open()) m.step("close", m.b.player::closeContainer);
        same(first, "at the end, against the start", true);
        say("did %s", did);
        say("screens opened %s", screens);
        say("clicks %s", clicks);
        say("buttons %s", presses);
        for (String menu : new String[] {"ComputerMenu", "DesktopMenu", "NasMenu", "TapeMenu", "SwitchMenu", "TerminalMenu", "JobsMenu", "WarningsMenu", "MemoryReaderMenu", "FabricatorMenu", "PlateMenu", "ChestMenu", "FurnaceMenu",
                "GeneratorMenu"}) check(screens.containsKey(menu), "no player ever had a " + menu + " open: " + screens);
        for (String what : new String[] {"leave the game", "break the machine", "put back the machine", "break under others' screens"}) check(did.getOrDefault(what, 0) > 0, "it never came to \"" + what + "\": " + did);
        force(false);
        h.succeed();
    }

    private void force(boolean forced) { for (int x = -2; x <= 1; x++) for (int z = -1; z <= 0; z++) { level.setChunkForced(x, z, forced); if (forced) level.getChunk(x, z); } }
    private static void say(String line, Object... of) { System.out.println("WINDOWS " + String.format(Locale.UK, line, of)); }
}

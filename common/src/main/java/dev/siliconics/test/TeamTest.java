package dev.siliconics.test;

import dev.siliconics.Packets;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.core.terminal.Mirror;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.network.Network;
import dev.siliconics.practice.Builder;
import dev.siliconics.practice.Stations;
import dev.siliconics.terminal.TerminalDevice;
import dev.siliconics.terminal.TerminalEntity;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalWire;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A team on one network with many kinds of things, all with a terminal open: they take, store, craft, order, throw things away,
 * lose their rights and leave the game. Everything is counted before and after each click, so a copy or a loss names the click.
 */
final class TeamTest {
    private static final int TOWER = -10, NAS = -6, SCREEN = 0, PATTERN = 1, READER = 10, IMPORT = 14, FURNACE = 16, STOCK = 18;
    private static final int KINDS = 3_000, SETTLE = 240, QUIET = 600, BAKING = 100, ROUND = 1_200, ROUNDS = 6, PATIENCE = 12_000;
    /** What the players may craft by hand, since {@link BasesTest#worth} knows what these are made of. */
    private static final Map<String, List<String>> GRIDS = Map.of(
            "oak_planks", List.of("oak_log"),
            "stick", List.of("oak_planks", "", "", "oak_planks"),
            "chest", List.of("oak_planks", "oak_planks", "oak_planks", "oak_planks", "", "oak_planks", "oak_planks", "oak_planks", "oak_planks"),
            "torch", List.of("coal", "", "", "stick"),
            "bread", List.of("wheat", "wheat", "wheat"));

    static void register(String count) {
        int crew = Integer.parseInt(count);
        SharedGameTests.alone("team", 120_000, h -> new TeamTest(h, crew).start());
    }

    private final GameTestHelper h;
    private final ServerLevel level;
    private final Bench owner;
    private final Stations s;
    private final List<Member> team = new ArrayList<>();
    private final long seed = Long.getLong("siliconicsSeed", System.nanoTime());
    private final Random random = new Random(seed);
    private final Map<String, Integer> did = new TreeMap<>();
    private Map<String, Long> before;
    /** One player in this many acts in each tick, or nobody while it is 0. */
    private int pace;
    private Bench.Clock clock;
    private boolean counting;

    private TeamTest(GameTestHelper h, int crew) {
        this.h = h;
        level = h.getLevel();
        owner = new Bench(h);
        s = new Stations(owner.player);
        for (int i = 0; i < crew; i++) team.add(new Member(i));
    }

    // ------------------------------------------------------------------ one player
    private final class Member {
        final int id;
        Bench b = new Bench(h);
        TerminalMenu menu;
        Mirror seen = new Mirror();

        Member(int id) { this.id = id; }

        boolean open() { return menu != null && b.player.containerMenu == menu; }
        void stand() {
            b.player.setPos(Vec3.atCenterOf(s.on(Builder.at(SCREEN)).south(2)));
            level.getChunkSource().move(b.player);
        }
        void allow(Set<Right> rights) {
            for (int x : new int[] {SCREEN, PATTERN}) {
                var id = terminal(x).id();
                owner.networks().setAccess(id, owner.networks().access(id).withPlayer(b.player.getUUID(), rights));
            }
        }
        void open(int x) { open(x, true); }
        /** @param read whether to keep what the screen is sent, which is the work of a client and not of the server */
        void open(int x, boolean read) {
            Mirror fresh = seen = new Mirror();
            b.player.openMenu(new SimpleMenuProvider((id, inventory, p) -> menu = new TerminalMenu(id, inventory, terminal(x),
                    (to, data) -> { if (read) TerminalWire.read(Packets.unpack(to.registryAccess(), data), fresh); }), Component.empty()));
            check(open(), "player " + id + " could not open the terminal");
        }
        void click(int slot, int button, ContainerInput how) { if (menu.stillValid(b.player)) menu.clicked(slot, button, how, b.player); }
        /** Any slot but the result, which may hold something this test cannot count. */
        int slot() {
            int at = random.nextInt(menu.slots.size() - 1);
            return at < TerminalMenu.RESULT ? at : at + 1;
        }
        Mirror.Entry any() {
            var all = List.copyOf(seen.entries());
            return all.isEmpty() ? null : all.get(random.nextInt(all.size()));
        }
        Mirror.Entry of(String item) {
            ResKey key = b.key("minecraft:" + item);
            return seen.entries().stream().filter(e -> e.key().equals(key)).findFirst().orElse(null);
        }
        void list(Mirror.Entry e) {
            int button = random.nextInt(2);
            boolean shift = random.nextBoolean();
            Bench.press(b.player, TerminalMenu.CLICK, buf -> { buf.writeVarInt(e == null ? 0 : e.id() + 1); buf.writeByte(button); buf.writeBoolean(shift); });
        }

        void act() {
            if (!open()) { did("open"); open(random.nextInt(4) == 0 ? PATTERN : SCREEN); return; }
            // Rarely, so that the terminals stay busy.
            if (random.nextInt(150) == 0) { step("leave the game", this::leave); return; }
            if (random.nextInt(100) == 0) { step("lose rights", () -> allow(Set.of(Right.VIEW))); after(20, () -> allow(Set.of(Right.values()))); return; }
            if (random.nextInt(40) == 0) { step("close", b.player::closeContainer); return; }
            String[] made = GRIDS.keySet().stream().sorted().toArray(String[]::new);
            switch (random.nextInt(12)) {
                case 0, 1 -> step("take from the list", () -> list(any()));
                case 2 -> step("take a material", () -> list(of(List.of("oak_log", "oak_planks", "wheat", "stick", "iron_ingot").get(random.nextInt(5)))));
                case 3 -> step("put down", () -> list(null));
                case 4 -> step("shift-click", () -> click(slot(), 0, ContainerInput.QUICK_MOVE));
                case 5 -> step("click", () -> click(slot(), random.nextInt(2), ContainerInput.PICKUP));
                case 6 -> step("swap with the hotbar", () -> click(slot(), random.nextInt(9), ContainerInput.SWAP));
                case 7 -> step("gather or throw", () -> {
                    int at = slot();
                    if (random.nextInt(3) > 0) click(at, 0, ContainerInput.PICKUP_ALL);
                    else if (random.nextBoolean()) click(at, random.nextInt(2), ContainerInput.THROW);
                    else click(-999, random.nextInt(2), ContainerInput.PICKUP);
                });
                case 8 -> step("drag", () -> {
                    int way = random.nextInt(2);
                    click(-999, way << 2, ContainerInput.QUICK_CRAFT);
                    for (int i = 0; i < 4; i++) click(slot(), way << 2 | 1, ContainerInput.QUICK_CRAFT);
                    click(-999, way << 2 | 2, ContainerInput.QUICK_CRAFT);
                });
                case 9 -> step("fill the grid", () -> fill(GRIDS.get(made[random.nextInt(made.length)]), random.nextInt(4) == 0));
                case 10 -> step("craft by hand", () -> {
                    if (random.nextInt(6) == 0) { Bench.press(b.player, random.nextBoolean() ? TerminalMenu.CLEAR_NETWORK : TerminalMenu.CLEAR_INVENTORY, buf -> {}); return; }
                    // Another player may have changed the grid since this screen last looked.
                    menu.broadcastChanges();
                    if (menu.slots.size() <= TerminalMenu.RESULT) return;
                    String shown = BuiltInRegistries.ITEM.getKey(menu.getSlot(TerminalMenu.RESULT).getItem().getItem()).getPath();
                    if (GRIDS.containsKey(shown)) click(TerminalMenu.RESULT, 0, random.nextBoolean() ? ContainerInput.PICKUP : ContainerInput.QUICK_MOVE);
                });
                default -> {
                    // Jobs hold things for a while, so these are counted at the end of the round.
                    did("order");
                    Mirror.Entry e = of(List.of("stick", "chest", "torch", "bread", "iron_pickaxe", "hopper").get(random.nextInt(6)));
                    int amount = 1 + random.nextInt(16);
                    if (random.nextInt(5) == 0) Bench.press(b.player, TerminalMenu.CANCEL_JOB, buf -> buf.writeVarInt(random.nextInt(300)));
                    else if (e != null && random.nextBoolean()) Bench.press(b.player, TerminalMenu.ASK, buf -> { buf.writeVarInt(e.id()); buf.writeVarLong(amount); });
                    else Bench.press(b.player, TerminalMenu.START, buf -> {});
                }
            }
        }
        private void fill(List<String> cells, boolean stacks) {
            Bench.press(b.player, TerminalMenu.FILL, buf -> {
                buf.writeBoolean(stacks);
                buf.writeVarInt(cells.size());
                for (String cell : cells) {
                    buf.writeVarInt(cell.isEmpty() ? 0 : 1);
                    if (!cell.isEmpty()) TerminalWire.writeKey(buf, b.key("minecraft:" + cell));
                }
            });
        }
        /** The connection breaks with the screen open, and the player comes back with what they had. */
        void leave() {
            var gone = b.player;
            gone.connection.onDisconnect(new DisconnectionDetails(Component.literal("test")));
            check(gone.isRemoved(), "player " + id + " is still in the world");
            b = new Bench(h);
            b.player.setGameMode(GameType.SURVIVAL);
            for (int i = 0; i < gone.getInventory().getContainerSize(); i++) b.player.getInventory().setItem(i, gone.getInventory().removeItemNoUpdate(i));
            menu = null;
            stand();
            allow(Set.of(Right.values()));
        }
        /** Does something that may move things but never make or lose any. */
        private void step(String what, Runnable action) {
            did(what);
            Map<String, Long> was = counting ? worth() : null;
            String held = counting ? describe() : "";
            action.run();
            if (counting) same(was, "after player " + id + " did \"" + what + "\" with " + held);
        }
        private String describe() { return "screen " + (menu == null ? "none" : menu.kind) + ", cursor " + (menu == null ? "" : menu.getCarried()); }
    }
    private void did(String what) { did.merge(what, 1, Integer::sum); }

    // ------------------------------------------------------------------ counting
    private TerminalDevice terminal(int x) { return ((TerminalEntity) level.getBlockEntity(s.on(Builder.at(x)))).terminal(); }
    private Network net() { return owner.network(((TowerCase) level.getBlockEntity(s.on(Builder.at(TOWER)))).computer()); }
    private AABB here() { return new AABB(-40, -64, -30, 40, -30, 30); }

    private Map<String, Long> worth() {
        Map<String, Long> out = new TreeMap<>();
        net().index().each((key, n) -> add(out, key, n));
        for (int x : new int[] {IMPORT, STOCK, FURNACE}) {
            Container c = (Container) level.getBlockEntity(s.on(Builder.at(x)));
            for (int i = 0; i < c.getContainerSize(); i++) add(out, c.getItem(i));
        }
        for (int x : new int[] {SCREEN, PATTERN}) for (Container c : List.of(terminal(x).grid(), terminal(x).cards())) for (int i = 0; i < c.getContainerSize(); i++) add(out, c.getItem(i));
        for (Member m : team) {
            for (ItemStack stack : m.b.player.getInventory()) add(out, stack);
            add(out, m.b.player.containerMenu.getCarried());
        }
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, here())) add(out, e.getItem());
        return out;
    }
    private void add(Map<String, Long> out, ItemStack stack) { if (!stack.isEmpty()) add(out, owner.key(stack), stack.getCount()); }
    private static void add(Map<String, Long> out, ResKey key, long n) {
        if (key.hasData()) { out.merge(key.id() + key.data(), n, Long::sum); return; }
        // A furnace burns some of it, so it may only fall.
        if (key.id().equals("minecraft:coal")) out.merge("coal", 4 * n, Long::sum);
        if (key.id().equals("minecraft:torch")) out.merge("coal", n, Long::sum);
        BasesTest.worth(out, key.id(), n);
    }
    private void same(Map<String, Long> was, String when) {
        Map<String, Long> now = worth();
        List<String> wrong = new ArrayList<>();
        var all = new java.util.TreeSet<>(was.keySet());
        all.addAll(now.keySet());
        for (String key : all) {
            long a = was.getOrDefault(key, 0L), b = now.getOrDefault(key, 0L);
            if (key.equals("coal") ? b > a : a != b) wrong.add(key + ": " + a + " became " + b);
        }
        check(wrong.isEmpty(), when + ", " + wrong.stream().limit(8).toList());
    }
    private void check(boolean ok, String otherwise) { owner.check(ok, "seed " + seed + ": " + otherwise); }

    // ------------------------------------------------------------------ the course of it
    private void start() {
        say("%d players, %d kinds of things, seed %d", team.size(), KINDS, seed);
        clock = new Bench.Clock(h, this::tick);
        level.getChunkSource().move(owner.player);
        force(true);
        s.run("fill -17 -60 -4 21 -52 8 air");
        s.run("fill -17 -61 -4 21 -61 8 smooth_stone");
        s.run("fill -17 -60 -3 21 -57 -3 gray_concrete");
        s.baseAt(BlockPos.ZERO);
        // The drives in the example base are too small for so many kinds.
        var nas = ((NasEntity) level.getBlockEntity(s.on(Builder.at(NAS)))).nas();
        for (int i = 0; i < 7; i++) nas.setItem(i, Bench.stack("hdd_archive", 1));
        after(SETTLE, () -> {
            owner.fine(nas.makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5));
            after(20, () -> {
                var reader = (MemoryReader) level.getBlockEntity(s.on(Builder.at(READER)));
                check(reader.install() > 0, "the reader put no recipe on the drives");
                // One furnace could not keep up with a team that carries the iron away.
                store(owner.key("minecraft:iron_ingot"), 20_000);
                BasesTest.SEEDS.forEach((name, n) -> store(owner.key("minecraft:" + name), n));
                for (int i = 0; i < KINDS; i++) {
                    ItemStack paper = new ItemStack(Items.PAPER);
                    paper.set(DataComponents.CUSTOM_NAME, Component.literal("kind " + i));
                    store(owner.key(paper), 100);
                }
                for (Member m : team) {
                    m.b.player.setGameMode(GameType.SURVIVAL);
                    m.stand();
                    m.allow(Set.of(Right.values()));
                }
                after(SETTLE, () -> measured("nobody at a terminal", QUIET, () -> opening(() -> baking(() -> {
                    for (Member m : team) m.open(SCREEN);
                    measured("the whole team at a terminal", QUIET, () -> {
                        for (Member m : team) {
                            check(m.open(), "the screen of player " + m.id + " closed");
                            check(m.seen.entries().size() >= KINDS, "player " + m.id + " sees " + m.seen.entries().size() + " kinds");
                        }
                        before = worth();
                        round(0);
                    });
                }))));
            });
        });
    }
    /** One player opens a terminal in every tick. Twice, as the game runs new code slowly at first. */
    private void opening(Runnable next) {
        opens = true;
        measured("a terminal opens in every tick, at first", QUIET, () -> measured("a terminal opens in every tick", QUIET, () -> {
            opens = false;
            next.run();
        }));
    }
    private boolean opens;

    /** One player crafts 64 breads with one click in every tick, from what the network holds. */
    private void baking(Runnable next) {
        Member m = team.getFirst();
        store(owner.key("minecraft:wheat"), 3 * 64 * (BAKING + 2));
        m.open(SCREEN);
        after(20, () -> {
            m.fill(GRIDS.get("bread"), false);
            bakes = true;
            measured("64 breads are crafted with one click in every tick", BAKING, () -> {
                bakes = false;
                check(baked >= 64 * (BAKING - 1), "only " + baked + " breads were made");
                m.b.player.closeContainer();
                next.run();
            });
        });
    }
    private boolean bakes;
    private int baked;
    private void bake(Member m) {
        m.menu.broadcastChanges();
        m.click(TerminalMenu.RESULT, 0, ContainerInput.QUICK_MOVE);
        var pockets = m.b.player.getInventory();
        for (int i = 0; i < pockets.getContainerSize(); i++) if (pockets.getItem(i).is(Items.BREAD)) baked += pockets.removeItemNoUpdate(i).getCount();
    }
    private void store(ResKey key, long n) { owner.same(net().insert(null, 0, key, n, true), n, "stored " + key); }

    /** The even rounds go at the pace of players and are timed. In the odd ones each click is counted. */
    private void round(int number) {
        if (number == ROUNDS) {
            say("done: %s", did);
            force(false);
            h.succeed();
            return;
        }
        counting = number % 2 == 1;
        pace = counting ? 4 : 10;
        measured("round " + number + (counting ? ", every click counted" : ""), ROUND, () -> {
            pace = 0;
            counting = false;
            for (Member m : team) if (m.open()) m.b.player.closeContainer();
            until("every order is done", () -> net().jobs().jobs().isEmpty() && empty(0) && empty(2), () -> after(40, () -> {
                same(before, "at the end of round " + number);
                // Room in the pockets and on the floor for the next round.
                for (Member m : team) for (int i = 0; i < m.b.player.getInventory().getContainerSize(); i++) back(m.b.player.getInventory().getItem(i));
                for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, here())) {
                    back(e.getItem());
                    if (e.getItem().isEmpty()) e.discard();
                }
                same(before, "after tidying up round " + number);
                say("round %d: nothing was lost or copied", number);
                round(number + 1);
            }));
        });
    }
    private boolean empty(int slot) { return ((Container) level.getBlockEntity(s.on(Builder.at(FURNACE)))).getItem(slot).isEmpty(); }
    private void back(ItemStack stack) { if (!stack.isEmpty()) stack.shrink((int) net().insert(null, 0, owner.key(stack), stack.getCount(), true)); }

    private void tick() {
        time();
        if (bakes) bake(team.getFirst());
        if (opens) team.get((int) (h.getTick() % team.size())).open(SCREEN, false);
        if (pace > 0) for (Member m : List.copyOf(team)) if (random.nextInt(pace) == 0) m.act();
    }

    private double total, most, networks;
    private boolean timing;
    private void time() {
        if (!timing) return;
        var server = level.getServer();
        // The tick that is running has no time yet.
        double last = server.getTickTimesNanos()[(server.getTickCount() + 99) % 100] / 1e6;
        total += last;
        most = Math.max(most, last);
        networks += owner.networks().cost() / 1e6;
    }
    private void measured(String name, int ticks, Runnable next) {
        total = most = networks = 0;
        timing = true;
        after(ticks, () -> {
            timing = false;
            say("%s: the server takes %.3f ms a tick, at most %.1f, networks %.3f", name, total / ticks, most, networks / ticks);
            next.run();
        });
    }

    private void force(boolean forced) { for (int x = -2; x <= 1; x++) for (int z = -1; z <= 0; z++) { level.setChunkForced(x, z, forced); if (forced) level.getChunk(x, z); } }
    private void after(int ticks, Runnable step) { clock.after(ticks, step); }
    private void until(String what, java.util.function.BooleanSupplier done, Runnable next) { until(what, done, next, PATIENCE); }
    private void until(String what, java.util.function.BooleanSupplier done, Runnable next, int left) {
        if (done.getAsBoolean()) { next.run(); return; }
        if (left <= 0) {
            var furnace = (Container) level.getBlockEntity(s.on(Builder.at(FURNACE)));
            check(false, "waited too long until " + what + ": " + net().jobs().jobs().stream().map(j -> j.want() + " " + j.progress() + " " + j.status(dev.siliconics.core.craft.Job.Shortage.NONE) + " " + j.batches()).toList()
                    + ", furnace " + furnace.getItem(0) + ", " + furnace.getItem(1) + ", " + furnace.getItem(2) + ", jobs stopped " + net().jobsStopped());
        }
        after(10, () -> until(what, done, next, left - 10));
    }
    private static void say(String line, Object... of) { System.out.println("TEAM " + String.format(Locale.UK, line, of)); }
}

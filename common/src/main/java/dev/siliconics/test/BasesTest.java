package dev.siliconics.test;

import dev.siliconics.automation.MemoryReader;
import dev.siliconics.comms.Comms;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.comms.Level;
import dev.siliconics.core.comms.Mail;
import dev.siliconics.core.radio.RadioSettings;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.far.DishEntity;
import dev.siliconics.far.DishEntity.Dish;
import dev.siliconics.far.MessageLinks;
import dev.siliconics.far.Relays;
import dev.siliconics.gear.Router;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.nas.NasMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.practice.Builder;
import dev.siliconics.practice.Stations;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Many bases on one server, each of another player and all at work at once: orders, cards, a furnace, mail and signals to the neighbours,
 * backups and a fire. Between the two halves the server forgets its networks and drives and reads them again.
 */
final class BasesTest {
    private static final int APART = 64, SETTLE = 240, HALF = 2_400, PATIENCE = 12_000;
    private static final int TOWER = -10, SWITCH = -8, NAS = -6, READER = 10, IMPORT = 14, FURNACE = 16, STOCK = 18;
    private static final BlockPos LEFT = new BlockPos(-3, -60, 5), RIGHT = new BlockPos(3, -60, 5);
    private static final String[] ORDERS = {"stick", "chest", "torch", "bread", "iron_ingot", "iron_pickaxe", "hopper"};
    private static final int[] AMOUNTS = {16, 1, 8, 4, 4, 1, 1};
    static final Map<String, Integer> SEEDS = Map.of("oak_log", 3_000, "raw_iron", 600, "iron_ingot", 600, "wheat", 3_000, "coal", 3_000, "cobblestone", 5_000);

    static void register(String count) {
        int bases = Integer.parseInt(count);
        if (bases < 3) throw new IllegalArgumentException("a ring takes three bases");
        SharedGameTests.alone("bases", 120_000, h -> new BasesTest(h, bases).start());
    }

    private final GameTestHelper h;
    private final ServerLevel level;
    private final List<Base> bases = new ArrayList<>();
    private Bench.Clock clock;
    private boolean active, loaded = true;
    /** What the networks took in the ticks of the work so far, in milliseconds, and the longest of them. */
    private double cost, most;
    private int worked, signals;
    /** More than one leaves out the work before them, to look for what goes wrong only now and then. */
    private int restarts = Integer.getInteger("siliconicsRestarts", 1);

    private BasesTest(GameTestHelper h, int count) {
        this.h = h;
        level = h.getLevel();
        for (int i = 0; i < count; i++) bases.add(new Base(i));
    }

    /** Adds things as what they are made of: crafting changes the items but never these. */
    static void worth(Map<String, Long> out, String id, long n) {
        switch (id) {
            case "minecraft:oak_log" -> out.merge("wood", 32 * n, Long::sum);
            case "minecraft:oak_planks" -> out.merge("wood", 8 * n, Long::sum);
            case "minecraft:stick" -> out.merge("wood", 4 * n, Long::sum);
            case "minecraft:chest" -> out.merge("wood", 64 * n, Long::sum);
            case "minecraft:torch" -> out.merge("wood", n, Long::sum);
            case "minecraft:raw_iron", "minecraft:iron_ingot" -> out.merge("iron", n, Long::sum);
            case "minecraft:iron_pickaxe" -> { out.merge("iron", 3 * n, Long::sum); out.merge("wood", 8 * n, Long::sum); }
            case "minecraft:hopper" -> { out.merge("iron", 5 * n, Long::sum); out.merge("wood", 64 * n, Long::sum); }
            case "minecraft:wheat" -> out.merge("grain", n, Long::sum);
            case "minecraft:bread" -> out.merge("grain", 3 * n, Long::sum);
            // Some of it burns.
            case "minecraft:coal" -> {}
            default -> out.merge(id, n, Long::sum);
        }
    }

    // ------------------------------------------------------------------ one base
    private final class Base {
        final int id;
        final Bench b = new Bench(h);
        final Stations s = new Stations(b.player);
        final BlockPos origin;
        /** An item only this player has. */
        final ItemStack own = new ItemStack(net.minecraft.world.item.Items.DIAMOND);
        int orders, sent, heard;
        long circulated;
        Map<String, Long> before;
        UUID backup;

        Base(int id) {
            this.id = id;
            origin = new BlockPos(0, 0, id * APART);
            own.set(DataComponents.CUSTOM_NAME, Component.literal("base " + id));
        }

        void build() {
            level.getChunkSource().move(b.player);
            int z = origin.getZ();
            s.run("fill -17 -60 %d 21 -52 %d air".formatted(z - 4, z + 8));
            s.run("fill -17 -61 %d 21 -61 %d smooth_stone".formatted(z - 4, z + 8));
            s.run("fill -17 -60 %d 21 -57 %d gray_concrete".formatted(z - 3, z - 3));
            s.baseAt(origin);
            for (int slot = Computer.PCIE + 1; slot < Computer.M2; slot++) tower().setItem(slot, Bench.stack("radio_card_basic", 1));
            for (BlockPos at : List.of(LEFT, RIGHT)) {
                s.machine("dish", at);
                s.data(CableType.CAT5E, 6, Builder.side(at, Direction.NORTH), Builder.side(Builder.at(SWITCH), Direction.UP));
            }
        }
        void stock() {
            b.fine(nas().makeArray(RaidLevel.RAID6, 0, 1, 2, 3, 4, 5));
            b.fine(nas().spare(6, true));
        }
        void seed() {
            check(((MemoryReader) level.getBlockEntity(s.on(Builder.at(READER)))).install() > 0, "the reader put no recipe on the drives");
            SEEDS.forEach((name, n) -> b.same(net().insert(null, 0, b.key("minecraft:" + name), n, true), n, "seeded " + name));
            b.same(net().insert(null, 0, b.key(own), 100 + id, true), 100 + id, "seeded diamonds");
            tower().rename("Base " + id);
            tower().os().mail().signalLevel(Level.EVERYONE);
            tower().tasks().write(0, "when message ping do\nsend " + before().tower().address() + " pong\nend");
            tower().tasks().write(1, "when message pong do\necho pong heard\nend");
            nas().target(s.device(Builder.at(-4)).id());
        }

        void check(boolean ok, String otherwise) { b.check(ok, "base " + id + ": " + otherwise); }
        Computer tower() { return ((TowerCase) level.getBlockEntity(s.on(Builder.at(TOWER)))).computer(); }
        Nas nas() { return ((NasEntity) level.getBlockEntity(s.on(Builder.at(NAS)))).nas(); }
        Network net() { return b.network(tower()); }
        Container container(int x) { return (Container) level.getBlockEntity(s.on(Builder.at(x))); }
        Dish dish(BlockPos at) { return ((DishEntity) level.getBlockEntity(s.on(at))).dish(); }
        Base next() { return bases.get((id + 1) % bases.size()); }
        Base before() { return bases.get((id + bases.size() - 1) % bases.size()); }

        void order() {
            int which = (orders + id) % ORDERS.length;
            CardsTests.start(b, net(), b.key("minecraft:" + ORDERS[which]), AMOUNTS[which]);
            orders++;
        }
        void mail() {
            var why = Comms.mail(tower(), b.player, next().tower().address(), "from " + id + " number " + sent);
            check(why == null, "mail " + sent + " was refused: " + why);
            sent++;
        }
        /** What the stock card filled goes back to the import chest. */
        void circulate() {
            Container from = container(STOCK), to = container(IMPORT);
            for (int i = 0; i < from.getContainerSize(); i++) {
                if (from.getItem(i).isEmpty()) continue;
                for (int j = 0; j < to.getContainerSize(); j++) {
                    if (!to.getItem(j).isEmpty()) continue;
                    ItemStack moved = from.removeItem(i, 8);
                    circulated += moved.getCount();
                    to.setItem(j, moved);
                    return;
                }
            }
        }
        /** No order is open and nothing lies in the furnace. */
        boolean idle() { return net().jobs().jobs().isEmpty() && container(FURNACE).getItem(0).isEmpty() && container(FURNACE).getItem(2).isEmpty(); }

        /** All there is, in what it is made of: crafting changes the items but never these. */
        Map<String, Long> worth() {
            Map<String, Long> out = new TreeMap<>();
            net().index().each((key, n) -> add(out, key, n));
            for (int x : new int[] {IMPORT, STOCK, FURNACE}) {
                Container c = container(x);
                // The coal in a furnace is burnt sooner or later.
                for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty() && (x != FURNACE || i != 1)) add(out, b.key(c.getItem(i)), c.getItem(i).getCount());
            }
            return out;
        }
        private void add(Map<String, Long> out, ResKey key, long n) {
            if (key.equals(b.key(own))) { out.merge("own diamonds", n, Long::sum); return; }
            BasesTest.worth(out, key.id(), n);
        }
        void sameAs(Map<String, Long> wanted, String when) { check(worth().equals(wanted), when + " there is " + worth() + " and not " + wanted); }
        List<Mail> mails() { return tower().os().mail().mails(); }
    }

    // ------------------------------------------------------------------ the course of it
    private void start() {
        clock = new Bench.Clock(h, this::tick);
        force(true);
        bases.forEach(Base::build);
        after(SETTLE, () -> {
            bases.forEach(Base::stock);
            after(20, () -> {
                bases.forEach(Base::seed);
                bases.forEach(a -> a.before = a.worth());
                link();
            });
        });
    }

    private void link() {
        for (Base a : bases) {
            Base c = a.next();
            a.b.fine(MessageLinks.ask(a.b.player, a.dish(RIGHT), Router.address(c.dish(LEFT).id())));
            var open = MessageLinks.open(c.tower());
            c.check(open.size() == 1, open.size() + " requests of a neighbour");
            c.check(MessageLinks.answer(a.b.player, c.tower(), open.getFirst().id(), true) != null, "the one who asked could agree for it");
            c.b.fine(MessageLinks.answer(c.b.player, c.tower(), open.getFirst().id(), true));
        }
        // Rights count only for players who are not in creative mode.
        for (Base a : bases) a.b.player.setGameMode(GameType.SURVIVAL);
        after(100, () -> {
            linked("after linking");
            strangers();
            if (restarts > 1) unload();
            else work("first half", this::fire);
        });
    }
    private void linked(String when) {
        for (Base a : bases) for (BlockPos at : List.of(LEFT, RIGHT)) a.check(a.dish(at).status() == Dish.Status.LINKED, when + " a dish says " + a.dish(at).status());
    }

    /** Everyone tries the base of a neighbour, and then their own. */
    private void strangers() {
        for (Base a : bases) {
            var thief = a.before().b.player;
            for (Base c : bases) if (c != a) {
                for (Right right : Right.values()) a.check(!c.b.networks().allows(c.b.player, a.tower().id(), right), "player " + c.id + " has the right to " + right);
                a.b.same(a.net().count(c.b.key(c.own)), 0, "diamonds of base " + c.id + " in base " + a.id);
                a.check(a.net() != c.net(), "it is one network with base " + c.id);
            }
            BlockPos nas = a.s.on(Builder.at(NAS)), tower = a.s.on(Builder.at(TOWER));
            use(thief, nas);
            a.check(!(thief.containerMenu instanceof NasMenu), "a stranger opened the NAS");
            thief.gameMode.destroyBlock(tower);
            a.check(level.getBlockEntity(tower) instanceof TowerCase, "a stranger broke the computer");
            thief.setItemInHand(InteractionHand.MAIN_HAND, Bench.stack("cat5e_cable", 64));
            String why = dev.siliconics.cable.Laying.lay(thief, CableType.CAT5E, -1, new dev.siliconics.cable.LayState(level.dimension(),
                    List.of(new dev.siliconics.cable.LayState.Point(tower.above(), java.util.Optional.of(Direction.DOWN), 0.5), new dev.siliconics.cable.LayState.Point(nas.above(), java.util.Optional.of(Direction.DOWN), 0.5))));
            a.check("siliconics.refused.rewire".equals(why), "a stranger who lays a cable is told " + why);
            use(a.b.player, nas);
            a.check(a.b.player.containerMenu instanceof NasMenu, "its owner cannot open the NAS");
            a.b.player.closeContainer();
        }
        say("strangers were kept out of every base");
    }
    private void use(net.minecraft.server.level.ServerPlayer who, BlockPos at) {
        who.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        who.setPos(Vec3.atCenterOf(at.south(2)));
        who.gameMode.useItemOn(who, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(Direction.SOUTH, .5), Direction.SOUTH, at, false));
    }

    private void work(String name, Runnable next) {
        worked = 0;
        cost = most = 0;
        active = true;
        after(HALF, () -> {
            active = false;
            until(name + ": every order is done", () -> bases.stream().allMatch(Base::idle), () -> after(40, () -> {
                for (Base a : bases) {
                    a.sameAs(a.before, "after the " + name);
                    List<Mail> got = a.mails();
                    a.b.same(got.size(), a.before().sent, "mails in base " + a.id);
                    for (Mail m : got) a.check(m.owner().equals(a.before().b.player.getUUID()) && m.computer().equals("Base " + a.before().id), "it got mail of " + m.computer());
                    // One sender fills at most a quarter of an inbox, so it is emptied as its owner would.
                    for (Mail m : List.copyOf(got)) a.check(a.tower().os().mail().delete(m.id()), "a mail could not be deleted");
                    long pongs = a.tower().tasks().log().stream().filter(e -> e.text().getString().equals("pong heard")).count();
                    a.check(pongs > 0, "nobody answered its signals");
                    a.check(a.circulated > 0, "its cards moved nothing");
                    a.check(a.tower().on() && a.nas().on(), "something is off");
                }
                linked("after the " + name);
                say("%s: %d orders, %d mails and %d signals, %d items through the cards, %.3f ms a tick, at most %.3f", name, sum(a -> a.orders), sum(a -> a.sent), signals, sum(a -> a.circulated), cost / HALF, most);
                for (Base a : bases) a.sent = 0;
                next.run();
            }));
        });
    }
    private interface Count { long of(Base a); }
    private long sum(Count what) { return bases.stream().mapToLong(what::of).sum(); }

    private void tick() {
        if (!active || !loaded) return;
        worked++;
        double ms = bases.getFirst().b.networks().cost() / 1e6;
        cost += ms;
        most = Math.max(most, ms);
        for (Base a : bases) {
            // Not all in the same tick, as on a real server.
            int t = worked + 7 * a.id;
            if (t % 40 == 0) a.circulate();
            if (t % 100 == 0) a.order();
            if (t % 120 == 0) a.mail();
            if (t % 150 == 0) {
                var why = Comms.signal(a.tower(), a.next().tower().address(), "ping");
                a.check(why == null, "a signal was refused: " + why);
                signals++;
            }
        }
    }

    /** Every other base loses all its drives in lava, right after a backup. */
    private void fire() {
        List<Base> burnt = bases.stream().filter(a -> a.id % 2 == 0).toList();
        long began = h.getTick();
        for (Base a : burnt) a.b.fine(a.nas().snapshot());
        until("the tapes are written", () -> burnt.stream().allMatch(a -> a.nas().progress() == 0 && !a.nas().backups().isEmpty()), () -> {
            say("tapes were written in %d ticks", h.getTick() - began);
            for (Base a : burnt) {
                a.backup = a.nas().backups().getLast().id();
                for (int i = 0; i < 7; i++) {
                    ItemEntity drive = new ItemEntity(level, a.origin.getX() + 0.5, -58, a.origin.getZ() + 6.5, a.nas().removeItem(i, 1));
                    level.addFreshEntity(drive);
                    drive.hurtServer(level, level.damageSources().lava(), 1_000);
                    a.check(!drive.isAlive(), "a drive outlived the lava");
                }
                for (int i = 0; i < 7; i++) a.nas().setItem(i, Bench.stack("hdd_16", 1));
            }
            after(20, () -> {
                for (Base a : burnt) {
                    a.b.same(a.net().count(a.b.key(a.own)), 0, "diamonds after the fire in base " + a.id);
                    a.stock();
                }
                after(20, () -> {
                    for (Base a : burnt) a.nas().restore(a.backup);
                    reading("the tapes are read", () -> burnt.stream().allMatch(a -> a.nas().progress() == 0), () -> {
                        for (Base a : burnt) {
                            a.check(a.nas().note().isEmpty(), "the restore said " + a.nas().note());
                            a.sameAs(a.before, "after the restore");
                            a.nas().restore(a.backup);
                        }
                        reading("the tapes are read again", () -> burnt.stream().allMatch(a -> a.nas().progress() == 0), () -> {
                            for (Base a : bases) a.sameAs(a.before, "after a second restore");
                            say("%d bases lost all drives and got everything back, once", burnt.size());
                            unload();
                        });
                    });
                });
            });
        });
    }

    // ------------------------------------------------------------------ the restart
    private void force(boolean forced) {
        each((x, z) -> level.setChunkForced(x, z, forced));
        if (forced) each(level::getChunk);
    }
    private interface At { void at(int x, int z); }
    private void each(At what) { for (Base a : bases) for (int x = -2; x <= 1; x++) for (int z = -1; z <= 0; z++) what.at(x, a.origin.getZ() / 16 + z); }

    /** The first chunk of a base that is still loaded, and every ticket that could be why, or nothing. */
    private String held() {
        ChunkPos[] first = {null};
        each((x, z) -> { if (first[0] == null && level.getChunkSource().getChunkNow(x, z) != null) first[0] = new ChunkPos(x, z); });
        if (first[0] == null) return "";
        var tickets = level.getChunkSource().getDataStorage().computeIfAbsent(TicketStorage.TYPE);
        List<String> why = new ArrayList<>();
        // A ticket reaches chunks as far off as its level is under that of one that is let go.
        for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
            int cx = first[0].x() + x, cz = first[0].z() + z;
            var there = tickets.getTickets(ChunkPos.pack(cx, cz));
            if (!there.isEmpty()) why.add(cx + ", " + cz + " " + there);
        }
        return first[0] + " by " + why.size() + " chunks with tickets: " + why.stream().limit(12).toList() + ", players in " + level.players().stream().map(p -> p.chunkPosition() + "/" + p.getLastSectionPos().chunk()).toList();
    }
    /** The devices of the bases that are still at work, and the networks that have nothing left in them. */
    private List<String> live() {
        Networks n = bases.getFirst().b.networks();
        BlockPos last = bases.getLast().origin;
        List<String> out = new ArrayList<>();
        for (NetDevice d : n.loaded()) if (Math.abs(d.pos().getX()) < 64 && d.pos().getZ() > -64 && d.pos().getZ() < last.getZ() + 64) out.add(d.kind() + " " + d.pos());
        for (Network net : n.running()) if (net.devices().stream().noneMatch(d -> n.device(d.id()) == d)) out.add("network " + net.id);
        return out;
    }
    private void unload() {
        loaded = false;
        // Whoever stands in a base keeps it loaded.
        for (Base a : bases) {
            a.b.player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(16, 2, 30))));
            level.getChunkSource().move(a.b.player);
        }
        // A computer with a dish keeps its chunks loaded, so that mail arrives with nobody near.
        for (Base a : bases) a.check(Relays.loading(level.getServer(), GlobalPos.of(level.dimension(), a.tower().pos())), "its relay keeps no chunks loaded");
        CommsTests.setting("radio.relaysPerPlayer", 0);
        for (Base a : bases) Relays.release(level.getServer(), GlobalPos.of(level.dimension(), a.tower().pos()));
        force(false);
        long began = h.getTick();
        Bench b = bases.getFirst().b;
        // Out of reach first, and out of memory a little later. Other tests may have left machines at the edge of what is loaded.
        until("all chunks are unloaded", () -> held().isEmpty() && live().isEmpty(), () -> {
            say("the bases were unloaded in %d ticks", h.getTick() - began);
            CommsTests.setting("radio.relaysPerPlayer", RadioSettings.DEFAULT.relaysPerPlayer());
            level.getChunkSource().save(true);
            after(10, () -> {
                SoakTest.restart(b);
                force(true);
                loaded = true;
                after(SETTLE, () -> {
                    for (Base a : bases) {
                        a.sameAs(a.before, "after the restart");
                        a.check(a.nas().arrays().getFirst().state() == RaidArray.State.HEALTHY, "after the restart its array is " + a.nas().arrays().getFirst().state());
                    }
                    linked("after the restart");
                    strangers();
                    say("all is there after the restart");
                    if (--restarts > 0) { unload(); return; }
                    work("second half", () -> {
                        force(false);
                        h.succeed();
                    });
                });
            });
        });
    }

    // ------------------------------------------------------------------ helpers
    private void after(int ticks, Runnable step) { clock.after(ticks, step); }
    /** A job that has just begun has made no progress either. */
    private void reading(String what, BooleanSupplier done, Runnable next) { after(20, () -> until(what, done, next)); }
    private void until(String what, BooleanSupplier done, Runnable next) { until(what, done, next, PATIENCE); }
    private void until(String what, BooleanSupplier done, Runnable next, int left) {
        if (done.getAsBoolean()) { next.run(); return; }
        h.assertTrue(left > 0, "waited too long until " + what + (loaded ? "" : ", held is " + held() + ", live are " + live().stream().limit(8).toList()));
        after(10, () -> until(what, done, next, left - 10));
    }
    private static void say(String line, Object... of) { System.out.println("BASES " + String.format(Locale.UK, line, of)); }
}

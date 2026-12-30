package dev.siliconics.test;

import dev.siliconics.Config;
import dev.siliconics.automation.Crontab;
import dev.siliconics.comms.Comms;
import dev.siliconics.comms.CommsData;
import dev.siliconics.comms.CommsMap;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.computer.OsDrives;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.comms.Level;
import dev.siliconics.core.comms.Mail;
import dev.siliconics.core.comms.Refusal;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.far.DishEntity;
import dev.siliconics.far.DishEntity.Dish;
import dev.siliconics.far.DishMenu;
import dev.siliconics.far.Dishes;
import dev.siliconics.far.LinkEntity;
import dev.siliconics.far.Links;
import dev.siliconics.far.MessageLinks;
import dev.siliconics.gear.Router;
import dev.siliconics.mc.DimensionDataStorage;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.NbtOps;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.NetDevice;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;

/** Mail and signals between computers, and the links that carry nothing else. */
final class CommsTests {
    private static final BlockPos A = new BlockPos(4, 1, 6), B = new BlockPos(20, 1, 6);
    private static final String LISTEN = "when message restock do\necho got it\nend";

    private CommsTests() {}

    static void register() {
        SharedGameTests.add("commsMailGoesOverRelays", 100, CommsTests::mailGoesOverRelays);
        SharedGameTests.add("commsMailGoesOverAQuantumLink", 400, CommsTests::mailGoesOverAQuantumLink);
        SharedGameTests.add("commsMailReachesWhatIsNotLoaded", 100, CommsTests::mailReachesWhatIsNotLoaded);
        SharedGameTests.add("commsSignalRunsOnceAfterLoading", 100, CommsTests::signalRunsOnceAfterLoading);
        SharedGameTests.add("commsJobsMailAndSignal", 100, CommsTests::jobsMailAndSignal);
        SharedGameTests.add("commsStrangerCannotStartJobs", 60, CommsTests::strangerCannotStartJobs);
        SharedGameTests.add("commsSignalsToEachOtherStop", 400, CommsTests::signalsToEachOtherStop);
        SharedGameTests.add("commsRelayWithoutPowerBreaksTheWay", 300, CommsTests::relayWithoutPowerBreaksTheWay);
        SharedGameTests.add("commsGeneratorUnloadsFirst", 300, CommsTests::generatorUnloadsFirst);
        SharedGameTests.add("commsLinkedBasesSendInTheirOwnName", 60, CommsTests::linkedBasesSendInTheirOwnName);
        SharedGameTests.add("commsDishRequestsGiveNothingAway", 100, CommsTests::dishRequestsGiveNothingAway);
        SharedGameTests.add("commsMessageLinkSharesNothing", 200, CommsTests::messageLinkSharesNothing);
        SharedGameTests.add("commsMessageLinkOfEntangledLinks", 300, CommsTests::messageLinkOfEntangledLinks);
        SharedGameTests.add("commsBlockingStopsAWaitingSignal", 100, CommsTests::blockingStopsAWaitingSignal);
        SharedGameTests.add("commsWordIsDroppedWithItsListener", 100, CommsTests::wordIsDroppedWithItsListener);
        SharedGameTests.add("commsLevelsAndRights", 60, CommsTests::levelsAndRights);
        SharedGameTests.add("commsCodesAreRemoved", 40, CommsTests::codesAreRemoved);
        SharedGameTests.add("commsMailMovesWithTheDrive", 60, CommsTests::mailMovesWithTheDrive);
        SharedGameTests.add("commsScreenActs", 60, CommsTests::commsScreenActs);
        SharedGameTests.add("commsOldScreenSendsNothing", 40, CommsTests::oldScreenSendsNothing);
        SharedGameTests.add("commsOperatorsRunComms", 60, CommsTests::operatorsRunComms);
        SharedGameTests.add("commsOwnerIsToldOfMail", 80, CommsTests::ownerIsToldOfMail);
        SharedGameTests.add("commsSurviveRestart", 60, CommsTests::commsSurviveRestart);
        SharedGameTests.add("commsMessagesAreLoggedWhenAsked", 40, CommsTests::messagesAreLoggedWhenAsked);
    }

    // ------------------------------------------------------------------ helpers
    private static MinecraftServer server(Bench b) { return b.h.getLevel().getMinecraftServer(); }
    @SuppressWarnings("unchecked")
    private static <T> void setting(String path, T value) { Config.all().stream().filter(o -> o.path.equals(path)).forEach(o -> ((Config.Option<T>) o).bind(() -> value)); }

    /** A computer with a radio card, and a dish four blocks south of it. */
    private record Base(Computer computer, Dish dish) {}
    private static Base base(Bench b, BlockPos at, String... drives) {
        Computer c = b.computer(at, drives);
        c.setInventorySlotContents(Computer.PCIE, Bench.stack("radio_card_basic", 1));
        BlockPos mast = at.south(4);
        Dish d = ((DishEntity) b.machine("dish", mast, EnumFacing.NORTH)).dish();
        b.fine(b.cable(at, EnumFacing.SOUTH, mast, EnumFacing.NORTH));
        return new Base(c, d);
    }
    /** Two computers of one player with a cable between them. */
    private static Computer[] pair(Bench b) {
        Computer[] out = {b.computer(A), b.computer(B)};
        b.fine(b.cable(A, EnumFacing.EAST, B, EnumFacing.WEST));
        return out;
    }

    /** Rights count only for players who are not in creative mode. Cables are laid before, because they would need the items. */
    private static void survival(Bench... all) { for (Bench b : all) b.player.setGameType(GameType.SURVIVAL); }

    private static void sent(Bench b, Refusal why) { b.check(why == null, "not sent: " + why); }
    private static void refused(Bench b, Refusal why, Refusal wanted) { b.check(why == wanted, "wanted " + wanted + ", got " + why); }
    private static List<Mail> mails(Computer c) { return c.os().mail().mails(); }
    private static long said(Computer c, String text) { return c.tasks().log().stream().filter(e -> e.text().getString().equals(text)).count(); }

    /** Stands for a quantum processor in the network of a computer. */
    private static NetDevice qubits(Bench b, Computer computer) {
        NetDevice qpu = new NetDevice(computer.host, 1) {
            @Override public String kind() { return "siliconics.device.computer"; }
            @Override public Compute compute() { return new Compute(0, 0, 1, 4); }
        };
        b.networks().attach(qpu);
        b.networks().bridge(b.networks().newRunId(), computer, qpu, 100);
        return qpu;
    }

    private static DesktopMenu open(Bench b, Bench who, Computer c, DesktopMenu.App app) {
        Acts.move(who.player, Positions.atCenterOf(c.pos().north()));
        DesktopMenu menu = new DesktopMenu(1, who.player.inventory, c);
        who.player.openContainer = menu;
        Bench.press(who.player, DesktopMenu.OPEN, buf -> buf.writeEnum(app));
        return menu;
    }
    /** What the client of a player sees of a menu. */
    private static DesktopMenu seen(Bench who, DesktopMenu from) {
        DesktopMenu out = new DesktopMenu(1, who.player.inventory, (RegistryFriendlyByteBuf) null);
        out.read(copy(who, from));
        return out;
    }
    private static RegistryFriendlyByteBuf copy(Bench who, dev.siliconics.menu.SyncedMenu from) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), Entities.registryAccess(who.player));
        try {
            // Only the menu itself sends its view, to a player who has a game.
            var write = dev.siliconics.menu.SyncedMenu.class.getDeclaredMethod("write", RegistryFriendlyByteBuf.class);
            write.setAccessible(true);
            write.invoke(from, buf);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return buf;
    }
    private static void press(Bench who, Computer c, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        UUID disk = c.os().id();
        Bench.press(who.player, action, buf -> { buf.writeUUID(disk); extra.accept(buf); });
    }

    // ------------------------------------------------------------------ the way
    private static void mailGoesOverRelays(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, A), c = base(b, B);
        h.runAfterDelay(25, () -> {
            refused(b, Comms.mail(a.computer, b.player, c.computer.address(), "hello"), Refusal.NO_ROUTE);
            b.check(Comms.near(a.computer, b.player.getUniqueID()).isEmpty(), "a computer without a way there is listed");
            b.fine(Dishes.pair(b.player, a.dish, c.dish.id()));
            c.computer.rename("Iron Farm");
            List<Comms.Near> near = Comms.near(a.computer, b.player.getUniqueID());
            b.check(near.equals(List.of(new Comms.Near("Iron Farm", c.computer.address(), true))), "the list is " + near);
            sent(b, Comms.mail(a.computer, b.player, c.computer.address(), "hello"));
            Mail m = mails(c.computer).getFirst();
            b.check(m.text().equals("hello") && m.job() == 0 && m.owner().equals(b.player.getUniqueID()) && m.address().equals(a.computer.address()), "the mail is " + m);
            refused(b, Comms.mail(a.computer, b.player, "10.255.255.255", "hello"), Refusal.NO_COMPUTER);
            refused(b, Comms.mail(a.computer, b.player, "somewhere", "hello"), Refusal.NO_CONTACT);
            b.fine(Dishes.unpair(b.player, a.dish));
            refused(b, Comms.mail(a.computer, b.player, c.computer.address(), "again"), Refusal.NO_ROUTE);
            h.succeed();
        });
    }

    private static void mailGoesOverAQuantumLink(GameTestHelper h) {
        Bench b = new Bench(h);
        WorldServer nether = Servers.getLevel(server(b), Levels.NETHER);
        BlockPos here = h.absolutePos(BlockPos.ORIGIN), there = new BlockPos(here.getX() + 16_000, 100, here.getZ());
        ChunkPos chunk = new ChunkPos(there);
        Acts.force(nether, chunk, true);
        nether.getChunk(there);
        Computer a = b.computer(A), far = ((TowerCase) place(b, nether, "tower_case", there)).computer();
        for (int i = 0; i < Computer.M2; i++) if (!a.getStackInSlot(i).isEmpty()) far.setInventorySlotContents(i, a.getStackInSlot(i).copy());
        far.setInventorySlotContents(Computer.OS, Bench.stack("hdd", 1));
        ((TowerCase) far.host).energyAt(null).insert(Long.MAX_VALUE / 4, true);
        LinkEntity near = (LinkEntity) b.machine("entangled_link", A.south(4), EnumFacing.NORTH), other = (LinkEntity) place(b, nether, "entangled_link", there.east(2));
        b.fine(b.cable(A, EnumFacing.SOUTH, A.south(4), EnumFacing.NORTH));
        b.networks().bridge(b.networks().newRunId(), far, other.device(), 100);
        NetDevice[] qpu = {null};
        h.runAfterDelay(25, () -> {
            b.check(far.on(), "the far computer does not run");
            refused(b, Comms.mail(a, b.player, far.address(), "hello"), Refusal.NEEDS_QUANTUM);
            b.fine(Links.bind(b.player, near, Links.targetOf(nether, there.east(2))));
            refused(b, Comms.mail(a, b.player, far.address(), "hello"), Refusal.NO_ROUTE);
            qpu[0] = qubits(b, a);
        });
        h.runAfterDelay(80, () -> {
            sent(b, Comms.mail(a, b.player, far.address(), "hello"));
            b.same(mails(far).size(), 1, "mails in the other dimension");
            b.networks().remove(qpu[0]);
        });
        h.runAfterDelay(300, () -> {
            refused(b, Comms.mail(a, b.player, far.address(), "again"), Refusal.NO_ROUTE);
            Acts.force(nether, chunk, false);
            h.succeed();
        });
    }
    private static TileEntity place(Bench b, WorldServer level, String block, BlockPos at) {
        var kind = ((ItemBlock) Bench.stack(block, 1).getItem()).getBlock();
        level.setBlockState(at, kind.getDefaultState(), 3);
        kind.onBlockPlacedBy(level, at, level.getBlockState(at), b.player, ItemStack.EMPTY);
        var made = level.getTileEntity(at);
        b.networks().attach(made);
        return made;
    }

    private static void mailReachesWhatIsNotLoaded(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, A), c = base(b, B);
        h.runAfterDelay(25, () -> b.fine(Dishes.pair(b.player, a.dish, c.dish.id())));
        h.runAfterDelay(50, () -> {
            // What happens when the chunk unloads.
            b.networks().detach(c.dish);
            b.networks().detach(c.computer);
        });
        h.runAfterDelay(80, () -> {
            b.check(!b.networks().loaded().contains(c.computer), "it is still loaded");
            sent(b, Comms.mail(a.computer, b.player, c.computer.address(), "hello"));
            b.same(OsDrives.of(server(b)).disks().at(c.computer.address()).mail().unread(), 1, "unread mails");
            // Switched off by a player before it went, it takes none.
            b.networks().attach(c.computer);
            c.computer.switched(false);
            b.networks().detach(c.computer);
            refused(b, Comms.mail(a.computer, b.player, c.computer.address(), "again"), Refusal.IS_OFF);
            h.succeed();
        });
    }

    private static void relayWithoutPowerBreaksTheWay(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, A), c = base(b, B);
        h.runAfterDelay(25, () -> b.fine(Dishes.pair(b.player, a.dish, c.dish.id())));
        h.runAfterDelay(50, () -> {
            sent(b, Comms.mail(a.computer, b.player, c.computer.address(), "hello"));
            b.drain(c.computer);
        });
        h.runAfterDelay(80, () -> {
            b.check(!c.computer.on(), "it still has power");
            b.check(CommsMap.on(b.networks(), c.computer.id()), "a flicker counts at once");
        });
        h.runAfterDelay(250, () -> {
            refused(b, CommsMap.route(b.networks(), a.computer.id(), c.computer.id()), Refusal.NO_ROUTE);
            b.check(!CommsMap.on(b.networks(), c.computer.id()), "it still counts as on");
            h.succeed();
        });
    }

    private static void generatorUnloadsFirst(GameTestHelper h) {
        Bench b = new Bench(h);
        Base a = base(b, A), c = base(b, B);
        // Any other block of the base will do: what counts is that one of them has gone out of sight.
        BlockPos shed = B.east(4);
        NetDevice other = ((TowerCase) b.machine("tower_case", shed, EnumFacing.NORTH)).computer();
        b.fine(b.cable(dev.siliconics.core.CableType.POWER, -1, B, EnumFacing.EAST, shed, EnumFacing.WEST));
        h.runAfterDelay(25, () -> b.fine(Dishes.pair(b.player, a.dish, c.dish.id())));
        h.runAfterDelay(50, () -> {
            b.networks().detach(other);
            b.drain(c.computer);
        });
        h.runAfterDelay(260, () -> {
            b.check(!c.computer.on(), "it still has power");
            sent(b, Comms.mail(a.computer, b.player, c.computer.address(), "hello"));
            // Once all of the base is there to see, the power cut is believed.
            b.networks().attach(other);
        });
        h.runAfterDelay(290, () -> {
            refused(b, Comms.mail(a.computer, b.player, c.computer.address(), "hello"), Refusal.NO_ROUTE);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ jobs
    private static void signalRunsOnceAfterLoading(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        int[] runs = {0};
        c[1].tasks().write(0, "when message restock do\nsend " + c[0].address() + " done\nend");
        c[0].tasks().write(0, "when message done do\necho done\nend");
        h.runAfterDelay(25, () -> b.networks().detach(c[1]));
        h.runAfterDelay(30, () -> {
            for (int i = 0; i < 10; i++) sent(b, Comms.signal(c[0], c[1].address(), "restock"));
            refused(b, Comms.signal(c[0], c[1].address(), "other"), Refusal.NO_LISTENER);
            b.same(c[1].os().mail().waiting().size(), 1, "words that wait");
        });
        h.runAfterDelay(50, () -> {
            b.same(said(c[0], "done"), 0, "runs while it is not loaded");
            b.networks().attach(c[1]);
        });
        // Every run answers, and the owner's limit of messages shows how many answers there were.
        for (int t = 51; t < 90; t++) h.runAfterDelay(t, () -> { if (c[1].tasks().state(0) == Crontab.State.RUNNING) runs[0]++; });
        h.runAfterDelay(90, () -> {
            b.check(c[1].os().mail().waiting().isEmpty(), "the word still waits");
            b.same(said(c[0], "done"), 1, "answers");
            b.check(runs[0] <= 2, "it ran for " + runs[0] + " ticks, so more than once");
            h.succeed();
        });
    }

    private static void jobsMailAndSignal(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        c[0].rename("Main base");
        c[0].os().mail().contacts().put("ironfarm", c[1].address());
        c[1].tasks().write(0, LISTEN);
        c[1].tasks().write(3, LISTEN);
        c[0].tasks().write(0, "every day do\nmail ironfarm Out of coal\nsend ironfarm restock\nsend ironfarm nothing\nif failed then\necho nobody listens\nend\nmail elsewhere hello\nend");
        h.runAfterDelay(25, () -> c[0].tasks().run(0));
        h.runAfterDelay(60, () -> {
            Mail m = mails(c[1]).getFirst();
            b.check(m.text().equals("Out of coal") && m.job() == 1 && m.computer().equals("Main base") && m.player().equals("bench"), "the mail is " + m);
            b.check(c[1].tasks().state(0) == Crontab.State.DONE && c[1].tasks().state(3) == Crontab.State.DONE, "not every job that listens ran");
            b.same(said(c[0], "nobody listens"), 1, "times the failure was seen");
            b.check(c[0].tasks().state(0) == Crontab.State.FAILED, "a contact that does not exist is no failure");
            h.succeed();
        });
    }

    private static void signalsToEachOtherStop(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        c[0].tasks().write(0, "when message ping do\nsend " + c[1].address() + " pong\nend");
        c[1].tasks().write(0, "when message pong do\nsend " + c[0].address() + " ping\nend");
        h.runAfterDelay(25, () -> sent(b, Comms.signal(c[0], c[1].address(), "pong")));
        h.runAfterDelay(390, () -> {
            b.check(c[0].tasks().state(0) == Crontab.State.FAILED || c[1].tasks().state(0) == Crontab.State.FAILED, "they still signal each other: " + c[0].tasks().state(0) + " " + c[1].tasks().state(0));
            h.succeed();
        });
    }

    private static void blockingStopsAWaitingSignal(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Computer one = other.computer(A), two = b.computer(B);
        b.networks().bridge(b.networks().newRunId(), one, two, 1);
        two.tasks().write(0, LISTEN);
        two.os().mail().signalLevel(Level.EVERYONE);
        h.runAfterDelay(25, () -> {
            b.networks().detach(two);
            sent(b, Comms.signal(one, two.address(), "restock"));
            two.os().mail().blocked().put(other.player.getUniqueID(), "bench");
            refused(b, Comms.signal(one, two.address(), "restock"), Refusal.NOT_ACCEPTED);
            refused(b, Comms.mail(one, other.player, two.address(), "why"), Refusal.NOT_ACCEPTED);
            b.networks().attach(two);
        });
        h.runAfterDelay(60, () -> {
            b.check(two.os().mail().waiting().isEmpty(), "the word still waits");
            b.same(said(two, "got it"), 0, "runs for a blocked player");
            h.succeed();
        });
    }

    private static void wordIsDroppedWithItsListener(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        c[1].tasks().write(0, LISTEN);
        Runnable send = () -> {
            sent(b, Comms.signal(c[0], c[1].address(), "restock"));
            b.same(c[1].os().mail().waiting().size(), 1, "words that wait");
        };
        h.runAfterDelay(25, () -> {
            send.run();
            c[1].tasks().write(0, "when message other do\necho wrong\nend");
            b.check(c[1].os().mail().waiting().isEmpty(), "the word waits for a job that is gone");
            c[1].tasks().write(0, LISTEN);
            send.run();
            c[1].switched(false);
            b.check(c[1].os().mail().waiting().isEmpty(), "the word waits for a computer that was switched off");
            c[1].switched(true);
        });
        h.runAfterDelay(40, () -> {
            send.run();
            OsDisk disk = c[1].os();
            c[1].decrStackSize(Computer.OS, 1);
            b.check(disk.mail().waiting().isEmpty(), "the word waits on a drive that was taken out");
            b.same(said(c[1], "got it"), 0, "runs");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ who gets through
    private static void strangerCannotStartJobs(GameTestHelper h) {
        Bench b = new Bench(h), stranger = new Bench(h);
        Computer mine = b.computer(A), theirs = stranger.computer(B);
        b.networks().bridge(b.networks().newRunId(), mine, theirs, 1);
        mine.tasks().write(0, LISTEN);
        h.runAfterDelay(25, () -> {
            refused(b, Comms.signal(theirs, mine.address(), "restock"), Refusal.NOT_ACCEPTED);
            sent(b, Comms.mail(theirs, stranger.player, mine.address(), "let me in"));
            mine.os().mail().signalLevel(Level.EVERYONE);
            setting("comms.signalsBetweenOwners", false);
            Refusal off = Comms.signal(theirs, mine.address(), "restock");
            setting("comms.signalsBetweenOwners", true);
            refused(b, off, Refusal.NOT_ACCEPTED);
            sent(b, Comms.signal(theirs, mine.address(), "restock"));
            h.succeed();
        });
    }

    private static void levelsAndRights(GameTestHelper h) {
        Bench b = new Bench(h), guest = new Bench(h);
        Computer mine = b.computer(A), theirs = guest.computer(B);
        b.networks().bridge(b.networks().newRunId(), mine, theirs, 1);
        h.runAfterDelay(25, () -> {
            var box = mine.os().mail();
            box.mailLevel(Level.OWNER);
            refused(b, Comms.mail(theirs, guest.player, mine.address(), "a"), Refusal.NOT_ACCEPTED);
            sent(b, Comms.mail(theirs, b.player, mine.address(), "typed by the owner at another computer"));
            box.mailLevel(Level.USERS);
            refused(b, Comms.mail(theirs, guest.player, mine.address(), "b"), Refusal.NOT_ACCEPTED);
            b.networks().setAccess(mine.id(), b.networks().access(mine.id()).withPlayer(guest.player.getUniqueID(), java.util.Set.of(dev.siliconics.core.security.Right.VIEW)));
            sent(b, Comms.mail(theirs, guest.player, mine.address(), "c"));
            box.mailLevel(Level.ADMIN);
            refused(b, Comms.mail(theirs, b.player, mine.address(), "d"), Refusal.NOT_ACCEPTED);
            var ops = server(b).getPlayerList();
            ops.addOp(guest.player.getGameProfile());
            Refusal op = Comms.mail(theirs, guest.player, mine.address(), "e");
            ops.removeOp(guest.player.getGameProfile());
            sent(b, op);
            // A full inbox of unread mail takes no more.
            setting("comms.inboxSize", 3);
            box.mailLevel(Level.EVERYONE);
            Refusal full = Comms.mail(theirs, b.player, mine.address(), "f");
            setting("comms.inboxSize", 100);
            refused(b, full, Refusal.INBOX_FULL);
            b.same(mails(mine).size(), 3, "mails");
            h.succeed();
        });
    }

    private static void linkedBasesSendInTheirOwnName(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Computer one = b.computer(A), two = other.computer(B), third = b.computer(A.south(6));
        // One network, whose rights are those of the first computer.
        b.networks().bridge(b.networks().newRunId(), one, two, 1);
        b.fine(b.cable(A, EnumFacing.SOUTH, A.south(6), EnumFacing.NORTH));
        one.setInventorySlotContents(Computer.PCIE, Bench.stack("nic_10g", 1));
        one.switched(true);
        h.runAfterDelay(25, () -> {
            sent(b, Comms.mail(one, 1, two.address(), "from one"));
            sent(b, Comms.mail(two, 2, one.address(), "from two"));
            b.check(mails(two).getFirst().owner().equals(b.player.getUniqueID()), "the first computer sends for somebody else");
            b.check(mails(one).getFirst().owner().equals(other.player.getUniqueID()), "the second computer sends for whoever owns the network");
            h.succeed();
        });
    }

    private static void codesAreRemoved(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        h.runAfterDelay(25, () -> {
            sent(b, Comms.mail(c[0], b.player, c[1].address(), " \u00a7cred \u00a7kx\u0007\r end "));
            sent(b, Comms.mail(c[0], 1, c[1].address(), "\u00a74" + "a".repeat(300)));
            b.check(mails(c[1]).get(0).text().equals("cred kx end"), "the text is '" + mails(c[1]).get(0).text() + "'");
            b.same(mails(c[1]).get(1).text().length(), 256, "letters of a long mail");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ links for messages only
    private static void dishRequestsGiveNothingAway(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Base mine = base(b, A), theirs = base(other, B);
        survival(b, other);
        h.runAfterDelay(25, () -> {
            b.check(MessageLinks.ask(b.player, mine.dish, "nonsense") != null, "a word was taken for an address");
            b.check(MessageLinks.ask(other.player, mine.dish, Router.address(theirs.dish.id())) != null, "asked from a dish of somebody else");
            // Wrong, not a dish, and right: the answer and the screen are the same.
            for (String address : List.of("10.255.255.254", mine.computer.address(), Router.address(theirs.dish.id()))) {
                b.fine(MessageLinks.ask(b.player, mine.dish, address));
                DishMenu menu = dishScreen(b, mine.dish);
                b.check(menu.asked.equals(address) && menu.stranger == null && menu.partner == null && menu.choices.isEmpty(), "the screen says more for " + address);
            }
            b.same(MessageLinks.open(theirs.computer).size(), 1, "requests at the other base");
            b.check(MessageLinks.open(mine.computer).isEmpty(), "the one who asks sees a request");
            b.check(MessageLinks.answer(b.player, theirs.computer, MessageLinks.open(theirs.computer).getFirst().id(), true) != null, "the one who asks agreed");
            h.succeed();
        });
    }
    private static DishMenu dishScreen(Bench who, Dish dish) {
        DishMenu out = new DishMenu(1, who.player.inventory, new RegistryFriendlyByteBuf(Unpooled.buffer().writeLong(0), Entities.registryAccess(who.player)));
        out.read(copy(who, (dev.siliconics.menu.SyncedMenu) ((DishEntity) dish.host).createMenu(1, who.player.inventory, who.player)));
        return out;
    }

    private static void messageLinkSharesNothing(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Base mine = base(b, A, "ssd"), theirs = base(other, B, "ssd");
        survival(b, other);
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(25, () -> {
            b.network(mine.computer).insert(null, 0, stone, 50, true);
            b.fine(MessageLinks.ask(b.player, mine.dish, Router.address(theirs.dish.id())));
            b.fine(MessageLinks.answer(other.player, theirs.computer, MessageLinks.open(theirs.computer).getFirst().id(), true));
        });
        h.runAfterDelay(70, () -> {
            sent(b, Comms.mail(mine.computer, b.player, theirs.computer.address(), "hello"));
            sent(b, Comms.mail(theirs.computer, other.player, mine.computer.address(), "hello"));
            b.check(mine.computer.network() != theirs.computer.network(), "the bases are one network");
            b.check(Comms.near(mine.computer, b.player.getUniqueID()).equals(List.of(new Comms.Near("", theirs.computer.address(), false))), "the list is " + Comms.near(mine.computer, b.player.getUniqueID()));
            b.same(b.network(theirs.computer).count(stone), 0, "stone seen by the other base");
            b.check(!b.networks().allows(other.player, mine.computer.id(), dev.siliconics.core.security.Right.VIEW), "the other player got rights");
            b.check(mine.dish.status() == Dish.Status.LINKED, "the dish says " + mine.dish.status());
            b.same(h.getBlockState(A.south(4)).getValue(dev.siliconics.far.DishBlock.TURN), 0, "the dish turned to the other base");
            DishMenu menu = dishScreen(b, mine.dish);
            b.check(menu.partner == null && menu.stranger != null && menu.stranger.address().equals(Router.address(theirs.dish.id())), "the screen shows " + menu.partner + " " + menu.stranger);
            b.check(Dishes.pair(b.player, mine.dish, theirs.dish.id()) != null, "a dish has two partners");
            // The other side can end it.
            b.fine(Dishes.unpair(other.player, theirs.dish));
            refused(b, Comms.mail(mine.computer, b.player, theirs.computer.address(), "again"), Refusal.NO_ROUTE);
            h.succeed();
        });
    }

    private static void messageLinkOfEntangledLinks(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Computer mine = b.computer(A), theirs = other.computer(B);
        LinkEntity near = (LinkEntity) b.machine("entangled_link", A.south(4), EnumFacing.NORTH), far = (LinkEntity) other.machine("entangled_link", B.south(4), EnumFacing.NORTH);
        b.fine(b.cable(A, EnumFacing.SOUTH, A.south(4), EnumFacing.NORTH));
        other.fine(other.cable(B, EnumFacing.SOUTH, B.south(4), EnumFacing.NORTH));
        survival(b, other);
        NetDevice[] qpu = {null};
        h.runAfterDelay(25, () -> {
            String said = Links.bind(b.player, near, Links.targetOf(h.getLevel(), h.absolutePos(B.south(4))));
            b.check("siliconics.comms.ask.sent".equals(said), "the tool says " + said);
            b.check(Links.bound(server(b), near.at()) == null, "bound without asking");
            b.fine(MessageLinks.answer(other.player, theirs, MessageLinks.open(theirs).getFirst().id(), true));
            refused(b, Comms.mail(mine, b.player, theirs.address(), "hello"), Refusal.NO_ROUTE);
            qpu[0] = qubits(b, mine);
        });
        h.runAfterDelay(80, () -> {
            sent(b, Comms.mail(mine, b.player, theirs.address(), "hello"));
            b.check(mine.network() != theirs.network(), "the bases are one network");
            h.setBlock(B.south(4), Blocks.AIR);
        });
        h.runAfterDelay(110, () -> {
            refused(b, Comms.mail(mine, b.player, theirs.address(), "again"), Refusal.NO_ROUTE);
            b.check(MessageLinks.partner(server(b), near.device().id()) == 0, "it still has a partner");
            b.networks().remove(qpu[0]);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the drive and the screens
    private static void mailMovesWithTheDrive(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        Computer third = b.computer(A.south(6));
        third.decrStackSize(Computer.OS, 1);
        h.runAfterDelay(25, () -> {
            String address = c[1].address();
            c[1].os().mail().contacts().put("home", c[0].address());
            sent(b, Comms.mail(c[0], b.player, address, "hello"));
            ItemStack drive = c[1].decrStackSize(Computer.OS, 1);
            refused(b, Comms.mail(c[0], b.player, address, "again"), Refusal.IS_OFF);
            b.same(Stacks.get(drive, dev.siliconics.computer.Hardware.OS_LABEL.get()).mails(), 1, "mails on the label");
            third.setInventorySlotContents(Computer.OS, drive);
            b.check(mails(third).size() == 1 && third.os().mail().contacts().containsKey("home"), "the mail did not go with the drive");
            refused(b, Comms.mail(c[0], b.player, address, "again"), Refusal.NO_ROUTE);
            h.succeed();
        });
    }

    private static void commsScreenActs(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        other.player.setGameType(GameType.SURVIVAL);
        Computer mine = b.computer(A), theirs = other.computer(B);
        b.networks().bridge(b.networks().newRunId(), mine, theirs, 1);
        h.runAfterDelay(25, () -> {
            DesktopMenu menu = open(b, b, mine, DesktopMenu.App.COMMS);
            b.check(seen(b, menu).near.equals(List.of(new Comms.Near("", theirs.address(), true))), "the list is " + seen(b, menu).near);
            theirs.os().mail().mailLevel(Level.OWNER);
            b.check(Comms.near(mine, b.player.getUniqueID()).isEmpty(), "a computer that takes no mail from this player is listed");
            b.same(Comms.near(mine, other.player.getUniqueID()).size(), 1, "computers its owner sees");
            theirs.os().mail().mailLevel(Level.EVERYONE);
            press(b, mine, DesktopMenu.CONTACT, buf -> { buf.writeUtf("Iron Farm"); buf.writeUtf(theirs.address()); });
            b.check(theirs.address().equals(mine.os().mail().contacts().get("iron-farm")), "contacts: " + mine.os().mail().contacts());
            press(b, mine, DesktopMenu.CONTACT, buf -> { buf.writeUtf("10.0.0.1"); buf.writeUtf(theirs.address()); });
            b.same(mine.os().mail().contacts().size(), 1, "contacts after one that looks like an address");
            press(b, mine, DesktopMenu.MAIL, buf -> { buf.writeUtf("iron-farm"); buf.writeUtf("hello there"); });
            b.check(mails(theirs).getFirst().text().equals("hello there"), "the mail did not arrive");
            b.check(seen(b, menu).answeredWell, "the screen says " + seen(b, menu).answer.getString());
            sent(b, Comms.mail(theirs, other.player, mine.address(), "spam"));
            DesktopMenu view = seen(b, menu);
            b.check(view.unread == 1 && view.letters.size() == 1 && view.letters.getFirst().from().equals("bench") && view.reading == null, "the inbox shows " + view.letters);
            long id = view.letters.getFirst().id();
            press(b, mine, DesktopMenu.READ, buf -> buf.writeVarLong(id));
            view = seen(b, menu);
            b.check(view.unread == 0 && view.reading.mail().text().equals("spam") && !view.reading.own(), "the open mail is " + view.reading);
            press(b, mine, DesktopMenu.BLOCK, buf -> buf.writeVarLong(id));
            b.check(mine.os().mail().blocked().containsKey(other.player.getUniqueID()), "the sender is not blocked");
            press(b, mine, DesktopMenu.DELETE, buf -> buf.writeVarLong(id));
            b.check(mails(mine).isEmpty(), "the mail is still there");
            press(b, mine, DesktopMenu.LEVEL, buf -> { buf.writeBoolean(true); buf.writeEnum(Level.USERS); });
            press(b, mine, DesktopMenu.LEVEL, buf -> { buf.writeBoolean(false); buf.writeEnum(Level.ADMIN); });
            b.check(mine.os().mail().signalLevel() == Level.USERS && mine.os().mail().mailLevel() == Level.EVERYONE, "levels: " + mine.os().mail().signalLevel() + " " + mine.os().mail().mailLevel());
            press(b, mine, DesktopMenu.UNBLOCK, buf -> buf.writeUUID(other.player.getUniqueID()));
            b.check(mine.os().mail().blocked().isEmpty(), "the sender is still blocked");
            // Somebody who may only look changes nothing, not even whether a mail was read.
            b.networks().setAccess(mine.id(), b.networks().access(mine.id()).withPlayer(other.player.getUniqueID(), java.util.Set.of(dev.siliconics.core.security.Right.VIEW)));
            sent(b, Comms.mail(theirs, other.player, mine.address(), "again"));
            long next = mails(mine).getFirst().id();
            DesktopMenu guest = open(b, other, mine, DesktopMenu.App.COMMS);
            press(other, mine, DesktopMenu.READ, buf -> buf.writeVarLong(next));
            press(other, mine, DesktopMenu.DELETE, buf -> buf.writeVarLong(next));
            press(other, mine, DesktopMenu.MAIL, buf -> { buf.writeUtf("iron-farm"); buf.writeUtf("as somebody else"); });
            b.check(seen(other, guest).reading.mail().text().equals("again"), "a guest cannot read");
            b.check(mine.os().mail().unread() == 1 && mails(theirs).size() == 1, "a guest changed something");
            h.succeed();
        });
    }

    private static void oldScreenSendsNothing(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        h.runAfterDelay(25, () -> {
            open(b, b, c[0], DesktopMenu.App.COMMS);
            UUID before = c[0].os().id();
            c[0].setInventorySlotContents(Computer.OS, Bench.stack("ssd", 1));
            Bench.press(b.player, DesktopMenu.MAIL, buf -> { buf.writeUUID(before); buf.writeUtf(c[1].address()); buf.writeUtf("hello"); });
            Bench.press(b.player, DesktopMenu.CONTACT, buf -> { buf.writeUUID(before); buf.writeUtf("home"); buf.writeUtf(c[1].address()); });
            b.check(mails(c[1]).isEmpty() && c[0].os().mail().contacts().isEmpty(), "a screen of the old drive changed the new one");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ operators
    private static void operatorsRunComms(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        MinecraftServer server = server(b);
        Consumer<String> run = command -> Servers.getCommands(server).performPrefixedCommand(Servers.createCommandSourceStack(server), "siliconics comms " + command);
        h.runAfterDelay(25, () -> {
            run.accept("announce Restart at noon");
            DesktopMenu menu = open(b, b, c[1], DesktopMenu.App.COMMS);
            DesktopMenu.Letter first = seen(b, menu).letters.getFirst();
            b.check(first.id() < 0 && !first.read(), "the announcement is " + first);
            press(b, c[1], DesktopMenu.READ, buf -> buf.writeVarLong(first.id()));
            b.check(seen(b, menu).reading.mail().text().equals("Restart at noon") && seen(b, menu).unread == 0, "it cannot be read");
            press(b, c[1], DesktopMenu.DELETE, buf -> buf.writeVarLong(first.id()));
            b.check(seen(b, menu).letters.stream().noneMatch(l -> l.id() == first.id()), "it cannot be put away");
            // Every inbox on the server shows it, also those of the tests that run beside this one.
            dev.siliconics.comms.CommsData.of(server).announcements().clear();

            // Everybody in these tests has the same name, so the player is named by where they stand.
            Acts.move(b.player, Positions.atCenterOf(h.absolutePos(A)));
            String me = "@a[x=" + b.player.getPosition().getX() + ",y=" + b.player.getPosition().getY() + ",z=" + b.player.getPosition().getZ() + ",r=1]";
            run.accept("mute " + me + " 5");
            refused(b, Comms.mail(c[0], b.player, c[1].address(), "hello"), Refusal.MUTED);
            refused(b, Comms.mail(c[0], 1, c[1].address(), "hello"), Refusal.MUTED);
            run.accept("unmute " + me);
            sent(b, Comms.mail(c[0], b.player, c[1].address(), "hello"));

            setting("comms.mode", Comms.Mode.OPERATORS);
            Refusal players = Comms.mail(c[0], b.player, c[1].address(), "hello");
            setting("comms.mode", Comms.Mode.OFF);
            Refusal off = Comms.mail(c[0], b.player, c[1].address(), "hello");
            DesktopMenu.App hidden = seen(b, menu).app;
            setting("comms.mode", Comms.Mode.EVERYONE);
            refused(b, players, Refusal.OPERATORS_ONLY);
            refused(b, off, Refusal.COMMS_OFF);
            b.check(hidden == DesktopMenu.App.HOME, "the program is still there: " + hidden);
            b.same(mails(c[1]).size(), 1, "mails kept");
        });
        Base one = base(b, A.south(10)), two = base(b, B.south(10));
        h.runAfterDelay(50, () -> {
            b.fine(Dishes.pair(b.player, one.dish, two.dish.id()));
            int id = MessageLinks.list(server).stream().filter(l -> l.a().id() == one.dish.id() || l.b().id() == one.dish.id()).findFirst().orElseThrow().id();
            run.accept("cut " + id);
            b.check(Dishes.partner(server, one.dish.id()) == 0 && Dishes.partner(server, two.dish.id()) == 0, "the link was not cut");
            h.succeed();
        });
    }

    private static void ownerIsToldOfMail(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        h.runAfterDelay(25, () -> { for (int i = 0; i < 3; i++) sent(b, Comms.mail(c[0], b.player, c[1].address(), "hello")); });
        h.runAfterDelay(50, () -> {
            // Told once for all three, and not again within the minute.
            b.same(Comms.untold(server(b), c[1].os()), 0, "mails the owner was not told of");
            sent(b, Comms.mail(c[0], b.player, c[1].address(), "hello"));
        });
        h.runAfterDelay(75, () -> {
            b.same(Comms.untold(server(b), c[1].os()), 1, "mails the owner was not told of after another");
            h.succeed();
        });
    }

    private static void commsSurviveRestart(GameTestHelper h) {
        Bench b = new Bench(h), other = new Bench(h);
        Base a = base(b, A), c = base(other, B);
        h.runAfterDelay(25, () -> {
            b.fine(MessageLinks.ask(b.player, a.dish, Router.address(c.dish.id())));
            b.fine(MessageLinks.answer(other.player, c.computer, MessageLinks.open(c.computer).getFirst().id(), true));
        });
        h.runAfterDelay(50, () -> {
            var box = c.computer.os().mail();
            sent(b, Comms.mail(a.computer, b.player, c.computer.address(), "hello"));
            box.contacts().put("home", a.computer.address());
            box.blocked().put(b.player.getUniqueID(), "bench");
            box.signalLevel(Level.USERS);
            c.computer.tasks().write(2, LISTEN);
            box.signal(2, "restock", b.player.getUniqueID());
            box.heard().add(4L);
            var saved = OsDrives.CODEC.encodeStart(NbtOps.INSTANCE, OsDrives.of(server(b))).getOrThrow();
            var back = OsDrives.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().disks().at(c.computer.id()).mail();
            b.check(back.mails().equals(box.mails()) && back.contacts().equals(box.contacts()) && back.blocked().equals(box.blocked()) && back.waiting().equals(box.waiting())
                    && back.signalLevel() == Level.USERS && back.mailLevel() == Level.EVERYONE && back.heard().equals(box.heard()), "the drive came back changed");
            var overworld = Servers.overworld(server(b));
            Levels.getDataStorage(overworld).save();
            dev.siliconics.platform.Platform.GET.waitForSaves();
            var files = Acts.files(dev.siliconics.Saves.folder(server(b)));
            CommsData read = CommsData.of(files), now = CommsData.of(server(b));
            b.check(read.link(a.dish.id()) != null && read.link(a.dish.id()).equals(now.link(a.dish.id())), "the link was not saved");
            b.check(read.served(c.dish.id()) != null && read.served(c.dish.id()).equals(now.served(c.dish.id())), "the radio card was not saved");
            h.succeed();
        });
    }

    private static void messagesAreLoggedWhenAsked(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer[] c = pair(b);
        Path file = Servers.getServerDirectory(server(b)).resolve("logs").resolve("siliconics-comms.log");
        h.runAfterDelay(25, () -> {
            String unseen = "unseen " + UUID.randomUUID(), seen = "seen " + UUID.randomUUID();
            sent(b, Comms.mail(c[0], b.player, c[1].address(), unseen));
            setting("comms.log", true);
            Refusal why = Comms.mail(c[0], b.player, c[1].address(), seen + "\nsecond line");
            setting("comms.log", false);
            sent(b, why);
            try {
                String all = Files.readString(file);
                b.check(!all.contains(unseen), "a message from before the log is in it");
                b.check(all.lines().anyMatch(l -> l.contains(seen) && l.contains(c[0].address()) && l.contains(c[1].address()) && l.endsWith("second line")), "the message is not in the log on a line of its own");
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            h.succeed();
        });
    }
}

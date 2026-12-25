package dev.siliconics.test;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Packets;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.security.Hack;
import dev.siliconics.core.security.Right;
import dev.siliconics.pocket.WorldBay;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.QuantumMenu;
import dev.siliconics.security.HackMenu;
import dev.siliconics.security.Hacks;
import dev.siliconics.security.Security;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.wifi.AccessPoint;
import dev.siliconics.wifi.DisplayPart;
import dev.siliconics.wifi.PortableTerminalItem;
import dev.siliconics.wifi.Wifi;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class WifiTests {
    private WifiTests() {}

    static void register() {
        SharedGameTests.add("outOfRangeDisconnects", 100, WifiTests::outOfRangeDisconnects);
        SharedGameTests.add("rangeModuleReachesFurther", 100, WifiTests::rangeModuleReachesFurther);
        SharedGameTests.add("unpoweredPointIsDeaf", 120, WifiTests::unpoweredPointIsDeaf);
        SharedGameTests.add("portableKeepsGrid", 100, WifiTests::portableKeepsGrid);
        SharedGameTests.add("portableUsesEnergy", 200, WifiTests::portableUsesEnergy);
        SharedGameTests.add("portableActionNeedsRange", 100, WifiTests::portableActionNeedsRange);
        SharedGameTests.add("otherNetworkRefused", 100, WifiTests::otherNetworkRefused);
        SharedGameTests.add("displayClickTakesItem", 100, WifiTests::displayClickTakesItem);
        SharedGameTests.add("displayShowsChangedCount", 160, WifiTests::displayShowsChangedCount);
        SharedGameTests.add("displayInsertNeedsRight", 100, WifiTests::displayInsertNeedsRight);
        SharedGameTests.add("displayDoubleClickInsertsAll", 100, WifiTests::displayDoubleClickInsertsAll);
        SharedGameTests.add("displayHoldsFluid", 100, WifiTests::displayHoldsFluid);
        SharedGameTests.add("displayLeavesTheOtherHandAlone", 100, WifiTests::displayLeavesTheOtherHandAlone);
        SharedGameTests.add("wifiPartsSurviveASave", 100, WifiTests::wifiPartsSurviveASave);
        SharedGameTests.add("wifiHackEndsOutOfRange", 100, WifiTests::wifiHackEndsOutOfRange);
        SharedGameTests.add("remoteTerminalOpensAnywhere", 500, WifiTests::remoteTerminalOpensAnywhere);
        SharedGameTests.add("remoteTerminalUsesWifiFirst", 300, WifiTests::remoteTerminalUsesWifiFirst);
        SharedGameTests.add("remoteTerminalClosesWithoutQubits", 400, WifiTests::remoteTerminalClosesWithoutQubits);
        SharedGameTests.add("remoteTerminalNeedsTheRight", 300, WifiTests::remoteTerminalNeedsTheRight);
        SharedGameTests.add("remoteSwitchNeedsTheRight", 300, WifiTests::remoteSwitchNeedsTheRight);
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), THROUGH = new BlockPos(5, 1, 13), FAR = new BlockPos(5, 1, 16);
    private static final Side UP = Side.ALL[Direction.UP.ordinal()];

    // ------------------------------------------------------------------ helpers
    /** A computer with a drive, a cable to a second one, and whatever is fastened on top of the cable between them. */
    static final class Site {
        final GameTestHelper h;
        final Bench b;
        final Computer computer;

        Site(GameTestHelper h) {
            this.h = h;
            b = new Bench(h);
            computer = b.computer(A, "ssd");
            b.computer(FAR);
            b.fine(b.cable(A, Direction.SOUTH, FAR, Direction.NORTH));
            // Cables are free to lay in creative mode. Everything after this is as a player in survival would find it.
            b.player.setGameMode(GameType.SURVIVAL);
        }

        /** Fastens a part on top of the cable and runs {@code then} once it has power. */
        void part(dev.siliconics.cable.PartKind kind, Runnable then) {
            h.runAfterDelay(2, () -> {
                CableEntity cable = cable();
                int run = cable.strands().getFirst().run();
                b.fine(Laying.place(b.player, h.absolutePos(THROUGH), Direction.UP, kind, new ItemStack(kind.item().get()), run));
                h.runAfterDelay(30, then);
            });
        }

        CableEntity cable() {
            CableEntity cable = b.bundle(THROUGH);
            b.check(cable != null, "there is no cable");
            return cable;
        }
        AccessPoint point() { return (AccessPoint) cable().part(UP); }
        DisplayPart display() { return (DisplayPart) cable().part(UP); }

        long count(String item) { return b.network(computer).count(b.key(item)); }
        void put(String item, long amount) { b.same(b.network(computer).insert(null, 0, b.key(item), amount, true), amount, "stored " + item); }
        void grant(ServerPlayer who, Set<Right> rights) {
            b.networks().setAccess(computer.id(), b.networks().access(computer.id()).withPlayer(who.getUUID(), rights));
        }

        /** Looks down at the part on the cable and clicks it with what is held. */
        void click(ServerPlayer who, boolean sneaking) {
            BlockPos at = h.absolutePos(THROUGH);
            Vec3 spot = new Vec3(at.getX() + 0.5, at.getY() + 0.97, at.getZ() + 0.5);
            who.setPos(spot.x, spot.y + 0.5, spot.z);
            who.lookAt(EntityAnchorArgument.Anchor.EYES, spot);
            who.setShiftKeyDown(sneaking);
            who.gameMode.useItemOn(who, h.getLevel(), who.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(spot, Direction.UP, at, false));
            who.setShiftKeyDown(false);
        }
        void click(ServerPlayer who) { click(who, false); }
        void click(ServerPlayer who, ItemStack holding) {
            who.setItemInHand(InteractionHand.MAIN_HAND, holding);
            click(who);
        }

        /** A charged portable terminal in the player's hand, linked by using it on the access point. */
        ItemStack linked(ServerPlayer who) {
            ItemStack portable = new ItemStack(Wifi.PORTABLE.get());
            PortableTerminalItem.setEnergy(portable, Wifi.capacity());
            click(who, portable);
            return portable;
        }

        /** Stands so many blocks south of the access point. */
        void stand(ServerPlayer who, double blocks) { who.setPos(Vec3.atCenterOf(h.absolutePos(THROUGH)).add(0, 0, blocks)); }
    }

    /** Uses the held item in the air, as a right click on nothing does. */
    private static void use(ServerPlayer who) { who.gameMode.useItem(who, who.level(), who.getMainHandItem(), InteractionHand.MAIN_HAND); }

    private static TerminalMenu open(Site s, ServerPlayer who) {
        use(who);
        s.b.check(who.containerMenu instanceof TerminalMenu, "the portable terminal did not open");
        return (TerminalMenu) who.containerMenu;
    }

    private static boolean isOpen(ServerPlayer who) { return who.containerMenu instanceof TerminalMenu; }

    /** What the game does each tick for an open screen. */
    private static void tick(ServerPlayer who) {
        var menu = who.containerMenu;
        if (menu == who.inventoryMenu) return;
        if (menu.stillValid(who)) menu.broadcastChanges();
        else who.closeContainer();
    }

    private static void send(Site s, TerminalMenu menu, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(s.h.getLevel().registryAccess(), buf -> {
            buf.writeVarInt(menu.containerId);
            buf.writeVarInt(action);
            extra.accept(buf);
        })), s.b.player);
    }

    private static int slotOf(TerminalMenu menu, ItemStack stack) {
        for (int i = 0; i < menu.slots.size(); i++) if (menu.slots.get(i).getItem() == stack) return i;
        return -1;
    }

    private record Guest(ServerPlayer player, EmbeddedChannel wire) {
        /** How many of these messages the player has had. */
        int told(String key) {
            int n = 0;
            wire.flushOutbound();
            for (Object o : wire.outboundMessages()) {
                if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) n++;
            }
            return n;
        }
    }

    private static Guest guest(Site s) {
        var server = s.h.getLevel().getServer();
        String name = "w" + UUID.randomUUID().toString().substring(0, 8);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(server, s.h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel wire = new EmbeddedChannel(connection);
        SharedGameTests.mockConnection.accept(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return new Guest(player, wire);
    }

    // ------------------------------------------------------------------ portable terminal
    private static void outOfRangeDisconnects(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            Guest g = guest(s);
            ServerPlayer p = g.player();
            s.grant(p, EnumSet.of(Right.VIEW, Right.TAKE, Right.INSERT));
            ItemStack portable = s.linked(p);
            s.stand(p, 15);
            TerminalMenu menu = open(s, p);
            tick(p);
            s.b.check(isOpen(p), "it closed inside the range");
            menu.setCarried(new ItemStack(Items.STICK, 5));
            menu.clicked(TerminalMenu.gridSlot(0), 0, ContainerInput.PICKUP, p);
            menu.setCarried(new ItemStack(Items.APPLE, 3));
            s.stand(p, 20);
            tick(p);
            s.b.check(!isOpen(p), "it stayed open out of range");
            s.b.same(g.told("siliconics.portable.no_signal"), 1, "messages about the signal");
            s.b.same(p.getInventory().countItem(Items.APPLE), 3, "apples on the pointer came back");
            use(p);
            s.b.check(!isOpen(p), "it opened out of range");
            s.stand(p, 15);
            s.b.same(open(s, p).getSlot(TerminalMenu.gridSlot(0)).getItem().getCount(), 5, "sticks still in the grid");
            h.succeed();
        });
    }

    private static void rangeModuleReachesFurther(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            ServerPlayer p = s.b.player;
            ItemStack portable = s.linked(p);
            AccessPoint point = s.point();
            s.stand(p, 20);
            use(p);
            s.b.check(!isOpen(p), "20 blocks is beyond the base range");

            s.click(p, new ItemStack(Wifi.RANGE_MODULE.get(), 6));
            s.b.same(point.modules(), 1, "modules fitted");
            s.b.same(p.getMainHandItem().getCount(), 5, "modules left in hand");
            p.setItemInHand(InteractionHand.MAIN_HAND, portable);
            s.stand(p, 20);
            open(s, p);
            p.closeContainer();

            s.click(p, new ItemStack(Wifi.RANGE_MODULE.get(), 6));
            for (int i = 0; i < 5; i++) s.click(p);
            s.b.same(point.modules(), 4, "modules at most");
            s.b.same(point.range(), 48, "range with four modules");
            s.b.same(p.getMainHandItem().getCount(), 3, "modules refused stay in hand");

            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            s.click(p, true);
            s.b.same(point.modules(), 3, "modules after taking one out");
            s.b.same(p.getInventory().countItem(Wifi.RANGE_MODULE.get()), 1, "the module taken out");

            p.getInventory().clearContent();
            s.cable().remove(point, false, true);
            int dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(h.absolutePos(THROUGH)).inflate(2))
                    .stream().filter(e -> e.getItem().is(Wifi.RANGE_MODULE.get())).mapToInt(e -> e.getItem().getCount()).sum();
            s.b.same(dropped, 3, "modules dropped with the access point");
            h.succeed();
        });
    }

    private static void unpoweredPointIsDeaf(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            ServerPlayer p = s.b.player;
            s.linked(p);
            open(s, p);
            s.b.drain(s.computer);
            s.b.drain(((dev.siliconics.computer.TowerCase) s.b.entity(FAR, BlockEntity.class)).computer());
            h.runAfterDelay(30, () -> {
                s.b.check(s.point().device().network() == null, "the access point runs without power");
                tick(p);
                s.b.check(!isOpen(p), "the screen stayed open without a powered access point");
                use(p);
                s.b.check(!isOpen(p), "a dead access point answered");
                h.succeed();
            });
        });
    }

    private static void portableKeepsGrid(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            ServerPlayer p = s.b.player;
            ItemStack portable = s.linked(p);
            s.put("minecraft:stick", 3);
            TerminalMenu menu = open(s, p);
            menu.setCarried(new ItemStack(Items.DIAMOND, 7));
            menu.clicked(TerminalMenu.gridSlot(4), 0, ContainerInput.PICKUP, p);
            s.b.check(menu.getCarried().isEmpty(), "the grid did not take the diamonds");

            // The terminal cannot be moved, dropped or put inside itself while it is what the screen works from.
            int own = slotOf(menu, portable);
            s.b.check(own >= 0, "the terminal is not among the slots");
            menu.clicked(own, 0, ContainerInput.PICKUP, p);
            s.b.check(menu.getCarried().isEmpty(), "the open terminal was picked up");
            menu.clicked(own, 0, ContainerInput.QUICK_MOVE, p);
            menu.clicked(own, 0, ContainerInput.THROW, p);
            menu.clicked(TerminalMenu.gridSlot(0), p.getInventory().getSelectedSlot(), ContainerInput.SWAP, p);
            s.b.check(p.getMainHandItem() == portable && menu.getSlot(TerminalMenu.gridSlot(0)).getItem().isEmpty(), "the open terminal was moved");
            p.closeContainer();
            s.b.same(s.count("minecraft:diamond"), 0, "diamonds in storage");
            TerminalMenu again = open(s, p);
            s.b.same(again.getSlot(TerminalMenu.gridSlot(4)).getItem().getCount(), 7, "diamonds still in the grid");

            // A forged recipe made of the terminal itself. It is last, as a fill puts the grid away first.
            send(s, again, TerminalMenu.FILL, buf -> {
                buf.writeBoolean(false);
                buf.writeVarInt(1);
                buf.writeVarInt(1);
                ResKey opener = s.b.key(portable);
                buf.writeEnum(opener.kind());
                buf.writeUtf(opener.id());
                buf.writeByteArray(opener.data().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            });
            s.b.check(p.getMainHandItem() == portable && !portable.isEmpty(), "the recipe fill took the open terminal");

            h.succeed();
        });
    }

    private static void portableUsesEnergy(GameTestHelper h) {
        Site s = new Site(h);
        boolean[] ticking = {false};
        h.onEachTick(() -> { if (ticking[0]) tick(s.b.player); });
        s.part(Wifi.ACCESS_POINT, () -> {
            ServerPlayer p = s.b.player;
            ItemStack portable = s.linked(p);
            PortableTerminalItem.setEnergy(portable, 1_000);
            open(s, p);
            ticking[0] = true;
            h.runAfterDelay(30, () -> {
                int left = PortableTerminalItem.energy(portable);
                s.b.check(left <= 850 && left >= 700, "after 30 ticks of 5 FE, and a little back from the access point: " + left);
                PortableTerminalItem.setEnergy(portable, 0);
            });
            h.runAfterDelay(55, () -> {
                s.b.check(!isOpen(p), "a flat terminal stayed open");
                int back = PortableTerminalItem.energy(portable);
                s.b.check(back > 0 && back <= 60, "charge from standing by the access point: " + back);
                s.stand(p, 30);
                PortableTerminalItem.setEnergy(portable, 0);
            });
            h.runAfterDelay(100, () -> {
                s.b.same(PortableTerminalItem.energy(portable), 0, "charge out of range");
                use(p);
                s.b.check(!isOpen(p), "a flat terminal opened");
                h.succeed();
            });
        });
    }

    private static void portableActionNeedsRange(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            ServerPlayer p = s.b.player;
            s.linked(p);
            s.put("minecraft:stone", 200);
            TerminalMenu menu = open(s, p);
            tick(p);
            Consumer<RegistryFriendlyByteBuf> takeStone = buf -> { buf.writeVarInt(1); buf.writeByte(0); buf.writeBoolean(false); };
            send(s, menu, TerminalMenu.CLICK, takeStone);
            s.b.same(menu.getCarried().getCount(), 64, "stone taken in range");
            menu.clicked(TerminalMenu.gridSlot(0), 0, ContainerInput.PICKUP, p);

            // The player has walked off, and the screen has not yet been closed.
            s.stand(p, 30);
            send(s, menu, TerminalMenu.CLICK, takeStone);
            s.b.check(menu.getCarried().isEmpty(), "stone taken out of range");
            send(s, menu, TerminalMenu.CLEAR_NETWORK, buf -> {});
            send(s, menu, TerminalMenu.CLEAR_INVENTORY, buf -> {});
            menu.clicked(TerminalMenu.gridSlot(0), 0, ContainerInput.PICKUP, p);
            menu.clicked(TerminalMenu.gridSlot(0), 0, ContainerInput.QUICK_MOVE, p);
            s.b.same(s.count("minecraft:stone"), 136, "stone in storage after forged actions");
            s.b.same(menu.getSlot(TerminalMenu.gridSlot(0)).getItem().getCount(), 64, "stone in the grid after forged actions");
            s.b.same(p.getInventory().countItem(Items.STONE), 0, "stone in the inventory after forged actions");
            h.succeed();
        });
    }

    private static void otherNetworkRefused(GameTestHelper h) {
        Site s = new Site(h);
        // A terminal block on a network of its own, out of cable reach of the access point's network.
        BlockPos other = new BlockPos(20, 1, 10), screen = new BlockPos(20, 1, 14);
        s.b.computer(other, "ssd");
        s.b.machine("crafting_terminal", screen, Direction.SOUTH);
        s.b.player.setGameMode(GameType.CREATIVE);
        s.b.fine(s.b.cable(other, Direction.SOUTH, screen, Direction.NORTH));
        s.b.player.setGameMode(GameType.SURVIVAL);
        s.part(Wifi.ACCESS_POINT, () -> {
            Guest g = guest(s);
            ServerPlayer p = g.player();
            ItemStack portable = new ItemStack(Wifi.PORTABLE.get());
            PortableTerminalItem.setEnergy(portable, Wifi.capacity());
            p.setItemInHand(InteractionHand.MAIN_HAND, portable);
            s.stand(p, 2);
            use(p);
            s.b.check(!isOpen(p), "a terminal that is linked to nothing opened");

            BlockPos at = h.absolutePos(screen);
            var click = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
            var owner = s.b.networks().access(dev(h, screen).id());
            s.b.networks().setAccess(dev(h, screen).id(), owner.withPlayer(p.getUUID(), EnumSet.noneOf(Right.class)));
            p.gameMode.useItemOn(p, h.getLevel(), portable, InteractionHand.MAIN_HAND, click);
            s.b.same(g.told("siliconics.refused.view"), 1, "refusals to link");
            use(p);
            s.b.check(!isOpen(p), "it linked without the right to view");

            s.b.networks().setAccess(dev(h, screen).id(), owner.withPlayer(p.getUUID(), EnumSet.of(Right.VIEW)));
            p.gameMode.useItemOn(p, h.getLevel(), portable, InteractionHand.MAIN_HAND, click);
            s.b.check(!isOpen(p), "linking opened the terminal block");
            s.b.same(g.told("siliconics.wifi.linked"), 1, "links");
            s.stand(p, 2);
            use(p);
            s.b.check(!isOpen(p), "an access point of another network served it");
            s.b.same(g.told("siliconics.portable.no_signal"), 1, "messages about the signal");
            h.succeed();
        });
    }

    private static dev.siliconics.network.NetDevice dev(GameTestHelper h, BlockPos pos) {
        return ((dev.siliconics.terminal.TerminalEntity) h.getBlockEntity(pos, BlockEntity.class)).terminal();
    }

    // ------------------------------------------------------------------ a portable terminal and a quantum computer
    /** A running quantum computer with stone in storage, and a portable terminal that was linked at an access point beside it. */
    private static final class Home {
        final Bench b;
        final Cryostat computer;
        private boolean open;

        Home(GameTestHelper h) {
            b = new Bench(h);
            computer = PocketTests.served(b, "ssd");
            h.onEachTick(() -> { if (open) tick(b.player); });
        }
        void ready(Runnable then) {
            BlockPos cell = PocketTests.HOST.south();
            b.h.runAfterDelay(5, () -> {
                int run = b.bundle(cell).strands().getFirst().run();
                b.fine(Laying.place(b.player, b.h.absolutePos(cell), Direction.UP, Wifi.ACCESS_POINT, new ItemStack(Wifi.ACCESS_POINT.item().get()), run));
            });
            b.h.runAfterDelay(PocketTests.START, () -> {
                b.check(computer.started(), "the computer did not start");
                b.same(b.network(PocketTests.host(b)).insert(null, 0, b.key("minecraft:stone"), 200, true), 200, "stone stored");
                then.run();
            });
        }
        /** Links a charged terminal at the access point, which puts this player beside it. */
        void link(ServerPlayer who) {
            ItemStack portable = new ItemStack(Wifi.PORTABLE.get());
            PortableTerminalItem.setEnergy(portable, Wifi.capacity());
            who.setItemInHand(InteractionHand.MAIN_HAND, portable);
            BlockPos at = b.h.absolutePos(PocketTests.HOST.south());
            Vec3 spot = new Vec3(at.getX() + .5, at.getY() + .97, at.getZ() + .5);
            who.setPos(spot.add(0, .5, 0));
            who.lookAt(EntityAnchorArgument.Anchor.EYES, spot);
            who.gameMode.useItemOn(who, b.h.getLevel(), portable, InteractionHand.MAIN_HAND, new BlockHitResult(spot, Direction.UP, at, false));
        }
        static void away(ServerPlayer who) { who.setPos(who.position().add(0, 200, 0)); }
        void press(ServerPlayer who) {
            Vec3 was = who.position();
            who.setPos(Vec3.atCenterOf(computer.getBlockPos()));
            who.containerMenu = computer.createMenu(1, who.getInventory(), who);
            Bench.press(who, QuantumMenu.REMOTE, buf -> {});
            who.containerMenu = who.inventoryMenu;
            who.setPos(was);
        }
        void takesStone(String where) {
            use(b.player);
            b.check(isOpen(b.player), "it did not open " + where);
            tick(b.player);
            Bench.press(b.player, TerminalMenu.CLICK, buf -> { buf.writeVarInt(1); buf.writeByte(0); buf.writeBoolean(false); });
            b.same(b.player.containerMenu.getCarried().getCount(), 64, "stone taken " + where);
            b.player.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    private static void remoteTerminalOpensAnywhere(GameTestHelper h) {
        Home s = new Home(h);
        ServerPlayer p = s.b.player;
        s.ready(() -> {
            s.link(p);
            s.b.told("wifi.linked");
            Home.away(p);
            use(p);
            s.b.check(!isOpen(p), "it opened with the switch off");
            s.b.told("portable.no_signal");
            s.press(p);
            s.b.check(s.computer.remote(), "the switch does nothing");
            s.takesStone("far above");
            s.open = true;
            h.runAfterDelay(2, () -> s.b.same(s.computer.qubits(), 248, "free qubits while it is open"));
            h.runAfterDelay(60, () -> {
                s.b.check(isOpen(p), "it closed by itself");
                s.b.same(s.computer.qubits(), 248, "free qubits after a while");
                s.open = false;
                p.closeContainer();
                h.runAfterDelay(45, () -> {
                    s.b.same(s.computer.qubits(), 256, "free qubits once it is closed");
                    ServerLevel nether = h.getLevel().getServer().getLevel(Level.NETHER);
                    p.teleportTo(nether, 0, 200, 0, Set.of(), 0, 0, true);
                    s.b.check(p.level() == nether, "the player is not in the Nether");
                    s.takesStone("in the Nether");
                    p.closeContainer();
                    h.succeed();
                });
            });
        });
    }

    private static void remoteTerminalUsesWifiFirst(GameTestHelper h) {
        Home s = new Home(h);
        s.ready(() -> {
            s.link(s.b.player);
            s.press(s.b.player);
            s.takesStone("beside the access point");
            s.open = true;
            h.runAfterDelay(5, () -> {
                s.b.check(isOpen(s.b.player), "it closed by itself");
                s.b.same(s.computer.qubits(), 256, "free qubits");
                h.succeed();
            });
        });
    }

    private static void remoteTerminalClosesWithoutQubits(GameTestHelper h) {
        Home s = new Home(h);
        ServerPlayer p = s.b.player;
        WorldLoader l = PocketTests.loader(s.b, "world_disk");
        PocketTests.port(s.b, PocketTests.PAD, Direction.DOWN);
        // With this and the terminal only the last qubit is free, so the terminal is the newest loan and has to go.
        h.onEachTick(() -> LendingTests.lend(s.computer, "other", 247));
        s.ready(() -> {
            PocketTests.stored(s.b, l);
            s.link(p);
            s.press(p);
            Home.away(p);
            use(p);
            s.b.check(isOpen(p), "it did not open");
            p.containerMenu.setCarried(new ItemStack(Items.APPLE, 3));
            s.open = true;
            h.runAfterDelay(5, () -> {
                s.b.check(isOpen(p), "it closed too soon");
                s.b.same(s.computer.qubits(), 1, "free qubits");
                s.b.check(l.send(p), "the loader kept the disk: " + l.said());
                h.runAfterDelay(10, () -> {
                    s.b.check(s.computer.worlds().status(0) == WorldBay.Status.RUNNING, "the world does not run: " + s.computer.worlds().status(0));
                    s.b.check(!isOpen(p), "it stayed open without qubits");
                    s.b.told("portable.no_qubits");
                    s.b.same(p.getInventory().countItem(Items.APPLE), 3, "apples that were on the pointer");
                    h.succeed();
                });
            });
        });
    }

    private static void remoteTerminalNeedsTheRight(GameTestHelper h) {
        Home s = new Home(h);
        Bench guest = new Bench(h);
        boolean[] linked = {false};
        h.onEachTick(() -> {
            if (!linked[0]) return;
            use(guest.player);
            s.b.check(!isOpen(guest.player), "it opened without the right to look");
            s.b.same(s.computer.qubits(), 256, "free qubits");
        });
        s.ready(() -> {
            s.press(s.b.player);
            long id = PocketTests.host(s.b).id();
            s.b.networks().setAccess(id, s.b.networks().access(id).withPlayer(guest.player.getUUID(), EnumSet.of(Right.VIEW)));
            s.link(guest.player);
            guest.told("wifi.linked");
            Home.away(guest.player);
            s.b.networks().setAccess(id, s.b.networks().access(id).withPlayer(guest.player.getUUID(), EnumSet.noneOf(Right.class)));
            linked[0] = true;
            h.runAfterDelay(20, () -> {
                guest.told("refused.view");
                h.succeed();
            });
        });
    }

    private static void remoteSwitchNeedsTheRight(GameTestHelper h) {
        Home s = new Home(h);
        Bench guest = new Bench(h);
        s.ready(() -> {
            s.press(guest.player);
            s.b.check(!s.computer.remote(), "a stranger pressed the switch");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ item display
    private static void displayClickTakesItem(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.DISPLAY, () -> {
            ServerPlayer p = s.b.player;
            s.put("minecraft:stone", 100);
            s.click(p, new ItemStack(Items.STONE, 1));
            s.b.check(s.display().item().is(Items.STONE), "the display was not set");
            s.b.same(p.getMainHandItem().getCount(), 1, "setting took the item");
            s.b.same(s.display().count(), 100, "count after setting");

            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            s.click(p);
            s.b.same(p.getMainHandItem().getCount(), 64, "a stack taken");
            s.b.same(s.count("minecraft:stone"), 36, "left after a stack");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            s.click(p, true);
            s.b.same(p.getMainHandItem().getCount(), 1, "one taken");
            s.b.same(s.count("minecraft:stone"), 35, "left after one");
            h.runAfterDelay(20, () -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE, 10));
                s.click(p);
                s.b.check(p.getMainHandItem().isEmpty(), "the held stack was not stored");
                s.b.same(s.count("minecraft:stone"), 45, "after storing the held stack");

                // A click with something else shows that instead, and stores nothing.
                s.click(p, new ItemStack(Items.DIRT, 4));
                s.b.check(s.display().item().is(Items.DIRT), "the display was not set again");
                s.b.same(p.getMainHandItem().getCount(), 4, "dirt kept");
                h.succeed();
            });
        });
    }

    private static void displayShowsChangedCount(GameTestHelper h) {
        Site s = new Site(h);
        long[] seen = {0};
        int[] changes = {0}, ticks = {-1};
        h.onEachTick(() -> {
            if (ticks[0] < 0 || ticks[0] >= 40) return;
            ticks[0]++;
            s.put("minecraft:stone", 1);
            if (s.display().count() != seen[0]) { seen[0] = s.display().count(); changes[0]++; }
        });
        s.part(Wifi.DISPLAY, () -> {
            s.click(s.b.player, new ItemStack(Items.STONE));
            s.b.same(s.display().count(), 0, "count of nothing");
            h.runAfterDelay(12, () -> s.put("minecraft:stone", 5));
            h.runAfterDelay(26, () -> {
                s.b.same(s.display().count(), 5, "count after storing");
                seen[0] = s.display().count();
                ticks[0] = 0;
                h.runAfterDelay(65, () -> {
                    s.b.check(changes[0] >= 3 && changes[0] <= 5, "updates in 40 ticks of change: " + changes[0]);
                    s.b.same(s.display().count(), 45, "count once the changes stop");
                    h.succeed();
                });
            });
        });
    }

    private static void displayInsertNeedsRight(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.DISPLAY, () -> {
            s.put("minecraft:stone", 100);
            s.click(s.b.player, new ItemStack(Items.STONE));
            Guest g = guest(s);
            ServerPlayer p = g.player();
            s.grant(p, EnumSet.of(Right.VIEW));
            s.click(p, new ItemStack(Items.STONE, 10));
            s.b.same(p.getMainHandItem().getCount(), 10, "stored without the right to insert");
            s.click(p, new ItemStack(Items.DIRT, 1));
            s.b.check(s.display().item().is(Items.STONE), "set without the right to rewire");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            s.click(p);
            s.b.check(p.getMainHandItem().isEmpty(), "taken without the right to take");
            s.b.same(s.count("minecraft:stone"), 100, "stone in storage");
            s.b.same(g.told("siliconics.refused.insert"), 1, "insert refusals");
            s.b.same(g.told("siliconics.refused.rewire"), 1, "rewire refusals");
            s.b.same(g.told("siliconics.refused.take"), 1, "take refusals");

            s.grant(p, EnumSet.of(Right.VIEW, Right.INSERT));
            s.click(p, new ItemStack(Items.STONE, 10));
            s.b.same(s.count("minecraft:stone"), 110, "stored with the right");
            h.succeed();
        });
    }

    private static void displayDoubleClickInsertsAll(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.DISPLAY, () -> {
            ServerPlayer p = s.b.player;
            s.click(p, new ItemStack(Items.STONE));
            p.getInventory().clearContent();
            p.getInventory().setItem(9, new ItemStack(Items.STONE, 64));
            p.getInventory().setItem(20, new ItemStack(Items.STONE, 30));
            p.getInventory().setItem(21, new ItemStack(Items.DIRT, 12));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE, 16));
            s.click(p);
            s.b.same(s.count("minecraft:stone"), 16, "after one click");
            h.runAfterDelay(3, () -> {
                s.click(p);
                s.b.same(s.count("minecraft:stone"), 110, "after the second click");
                s.b.same(p.getInventory().countItem(Items.DIRT), 12, "dirt is left alone");
                h.runAfterDelay(20, () -> {
                    s.click(p);
                    s.b.same(p.getMainHandItem().getCount(), 64, "a later click takes a stack again");
                    h.succeed();
                });
            });
        });
    }

    private static void displayHoldsFluid(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.DISPLAY, () -> {
            ServerPlayer p = s.b.player;
            ResKey water = dev.siliconics.Keys.in(h.getLevel().registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY);
            s.click(p, new ItemStack(Items.WATER_BUCKET));
            s.b.check(s.display().fluid() == Fluids.WATER, "the display does not show water");
            s.b.check(p.getMainHandItem().is(Items.WATER_BUCKET), "setting emptied the bucket");
            s.click(p);
            s.b.check(p.getMainHandItem().is(Items.BUCKET), "the bucket was not emptied");
            s.b.same(s.b.network(s.computer).count(water), 1_000, "water stored");
            h.runAfterDelay(20, () -> {
                s.b.same(s.display().count(), 1_000, "water shown");
                s.click(p);
                s.b.check(p.getMainHandItem().is(Items.WATER_BUCKET), "the bucket was not filled");
                s.b.same(s.b.network(s.computer).count(water), 0, "water left");
                h.succeed();
            });
        });
    }

    private static void displayLeavesTheOtherHandAlone(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.DISPLAY, () -> {
            ServerPlayer p = s.b.player;
            s.click(p, new ItemStack(Items.WATER_BUCKET));
            p.setItemInHand(InteractionHand.MAIN_HAND, Bench.stack("config_stick", 1));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.WATER_BUCKET));
            s.click(p);
            BlockPos at = h.absolutePos(THROUGH);
            p.gameMode.useItemOn(p, h.getLevel(), p.getOffhandItem(), InteractionHand.OFF_HAND, new BlockHitResult(new Vec3(at.getX() + 0.5, at.getY() + 0.97, at.getZ() + 0.5), Direction.UP, at, false));
            s.b.check(p.getMainHandItem().is(Bench.stack("config_stick", 1).getItem()), "the tool is gone");
            s.b.check(p.getOffhandItem().is(Items.BUCKET), "the bucket is not in the hand it was used with");
            h.succeed();
        });
    }

    private static void wifiPartsSurviveASave(GameTestHelper h) {
        Site s = new Site(h);
        s.part(Wifi.ACCESS_POINT, () -> {
            ServerPlayer p = s.b.player;
            s.click(p, new ItemStack(Wifi.RANGE_MODULE.get(), 2));
            s.click(p);
            var registries = h.getLevel().registryAccess();
            BlockEntity cable = s.cable();
            CableEntity again = (CableEntity) BlockEntity.loadStatic(cable.getBlockPos(), cable.getBlockState(), cable.saveWithFullMetadata(registries), registries);
            s.b.same(((AccessPoint) again.part(UP)).modules(), 2, "modules after loading");

            s.cable().remove(s.point(), false, false);
            int run = s.cable().strands().getFirst().run();
            s.b.fine(Laying.place(p, h.absolutePos(THROUGH), Direction.UP, Wifi.DISPLAY, new ItemStack(Wifi.DISPLAY.item().get()), run));
            h.runAfterDelay(30, () -> {
                ItemStack named = new ItemStack(Items.DIAMOND_SWORD);
                named.setDamageValue(9);
                s.click(p, named);
                BlockEntity now = s.cable();
                CableEntity loaded = (CableEntity) BlockEntity.loadStatic(now.getBlockPos(), now.getBlockState(), now.saveWithFullMetadata(registries), registries);
                ItemStack shown = ((DisplayPart) loaded.part(UP)).item();
                s.b.check(ItemStack.isSameItemSameComponents(shown, named), "the display forgot what it shows: " + shown);
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ breaking in
    private static void wifiHackEndsOutOfRange(GameTestHelper h) {
        Site s = new Site(h);
        Hacks.ENABLED.bind(() -> true);
        s.part(Wifi.ACCESS_POINT, () -> {
            ServerPlayer hacker = guest(s).player();
            hacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Security.INTRUSION_KIT.item().get()));
            s.stand(hacker, 10);
            use(hacker);
            s.b.check(hacker.containerMenu instanceof HackMenu, "no break-in started");
            h.runAfterDelay(5, () -> {
                s.b.check(Hacks.state(hacker).phase() != Hack.Phase.ENDED, "it ended inside the range");
                // Still within the range of a kit, but beyond this access point's.
                s.stand(hacker, 20);
            });
            h.runAfterDelay(10, () -> {
                s.b.check(Hacks.state(hacker).phase() == Hack.Phase.ENDED, "it went on out of Wi-Fi range");
                h.succeed();
            });
        });
    }
}

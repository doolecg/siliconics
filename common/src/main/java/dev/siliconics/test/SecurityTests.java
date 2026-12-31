package dev.siliconics.test;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Packets;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.PcMenu;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Hack;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.Network;
import dev.siliconics.network.Firewall;
import dev.siliconics.network.NetDevice;
import dev.siliconics.security.AccessMenu;
import dev.siliconics.security.HackMenu;
import dev.siliconics.security.Hacks;
import dev.siliconics.security.Protection;
import dev.siliconics.security.Security;
import dev.siliconics.security.SecurityData;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.File;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.Services;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class SecurityTests {
    private SecurityTests() {}

    static void register() {
        SharedGameTests.add("viewRefused", 60, SecurityTests::viewRefused);
        SharedGameTests.add("rewireRefused", 80, SecurityTests::rewireRefused);
        SharedGameTests.add("olderNetworkTakesNothingOver", 60, SecurityTests::olderNetworkTakesNothingOver);
        SharedGameTests.add("drivesNeedRightsOfTheirOwner", 80, SecurityTests::drivesNeedRightsOfTheirOwner);
        SharedGameTests.add("unprotectedBlocksCanBeBroken", 40, SecurityTests::unprotectedBlocksCanBeBroken);
        SharedGameTests.add("insertRefused", 40, h -> refused(h, Right.INSERT));
        SharedGameTests.add("takeRefused", 40, h -> refused(h, Right.TAKE));
        SharedGameTests.add("craftRefused", 40, h -> refused(h, Right.CRAFT));
        SharedGameTests.add("manageRefused", 40, SecurityTests::manageRefused);
        SharedGameTests.add("forgedPacketRefused", 60, SecurityTests::forgedPacketRefused);
        SharedGameTests.add("ownerCannotLockSelfOut", 40, SecurityTests::ownerCannotLockSelfOut);
        SharedGameTests.add("teamRightApplies", 40, SecurityTests::teamRightApplies);
        SharedGameTests.add("offlinePlayerAddedByName", 40, SecurityTests::offlinePlayerAddedByName);
        SharedGameTests.add("operatorsMayOpenRights", 40, SecurityTests::operatorsMayOpenRights);
        SharedGameTests.add("accessKeyOpensRights", 40, SecurityTests::accessKeyOpensRights);
        SharedGameTests.add("securityLogKeepsFiftyAndIsSaved", 60, SecurityTests::securityLogKeepsFiftyAndIsSaved);
        SharedGameTests.add("offByDefault", 40, SecurityTests::offByDefault);
        SharedGameTests.add("firewallAddsTime", 1300, SecurityTests::firewallAddsTime);
        SharedGameTests.add("theftRateCapped", 900, SecurityTests::theftRateCapped);
        SharedGameTests.add("slowdownEnds", 800, SecurityTests::slowdownEnds);
        SharedGameTests.add("cuttingCableEndsHack", 60, SecurityTests::cuttingCableEndsHack);
        SharedGameTests.add("removingKitEndsHack", 60, SecurityTests::removingKitEndsHack);
        SharedGameTests.add("leavingOrUnloadingEndsHack", 80, SecurityTests::leavingOrUnloadingEndsHack);
        SharedGameTests.add("offlineOwnerSafe", 60, SecurityTests::offlineOwnerSafe);
        SharedGameTests.add("defendersAreAlerted", 700, SecurityTests::defendersAreAlerted);
        SharedGameTests.add("remoteHackWorks", 700, SecurityTests::remoteHackWorks);
    }

    /** Two computers, and the cells of the cable between them that tests work on. */
    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17), CELL = new BlockPos(5, 1, 13);
    private static final BlockPos NEXT = CELL.south(), FAR_CELL = CELL.south(2);

    // ------------------------------------------------------------------ helpers
    /** A second player, in survival, with a name of their own so that teams and name lookups tell them apart. */
    static ServerPlayer join(GameTestHelper h) { return join(h, new EmbeddedChannel[1]); }
    private static ServerPlayer join(GameTestHelper h, EmbeddedChannel[] wire) {
        var server = h.getLevel().getServer();
        String name = "g" + UUID.randomUUID().toString().substring(0, 8);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        wire[0] = new EmbeddedChannel(connection);
        SharedGameTests.mockConnection.accept(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atCenterOf(h.absolutePos(new BlockPos(9, 1, 13))));
        // As in Bench: the game would keep the chunks at the middle of the world loaded for them.
        if (System.getProperty("siliconicsBases") != null) h.getLevel().getChunkSource().move(player);
        return player;
    }

    private static void grant(Bench b, Computer c, ServerPlayer who, Set<Right> rights) {
        b.networks().setAccess(c.id(), b.networks().access(c.id()).withPlayer(who.getUUID(), rights));
    }
    private static Set<Right> allBut(Right missing) { return EnumSet.complementOf(EnumSet.of(missing)); }

    /** Stands a player over the first thing in a cable block and looks down at it. */
    private static void aim(Bench b, ServerPlayer player, BlockPos pos) {
        CableEntity c = b.bundle(pos);
        b.check(c != null, "there is no cable at " + pos);
        var bounds = c.strands().getFirst().boxes().getFirst().bounds();
        BlockPos at = c.getBlockPos();
        Vec3 aim = new Vec3(at.getX() + (bounds.x0() + bounds.x1()) / 32, at.getY() + (bounds.y0() + bounds.y1()) / 32, at.getZ() + (bounds.z0() + bounds.z1()) / 32);
        player.setPos(aim.x, aim.y + 1, aim.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, aim);
    }

    /** Uses the held item on the top of a block, the way a click does. */
    private static void use(Bench b, ServerPlayer player, ItemStack stack, BlockPos pos) {
        BlockPos at = b.h.absolutePos(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(player, b.h.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    // ------------------------------------------------------------------ rights in the framework
    private static void viewRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        ServerPlayer guest = join(h);
        h.runAfterDelay(5, () -> {
            TowerCase tower = b.entity(A, TowerCase.class);
            grant(b, c, guest, allBut(Right.VIEW));
            tower.open(guest);
            b.check(!(guest.containerMenu instanceof PcMenu), "the computer opened without the right to view it");
            grant(b, c, guest, Set.of(Right.VIEW));
            tower.open(guest);
            b.check(guest.containerMenu instanceof PcMenu, "the right to view did not open it");
            b.check(guest.containerMenu.stillValid(guest), "the screen closes although the right is there");
            grant(b, c, guest, Set.of(Right.TAKE));
            b.check(!guest.containerMenu.stillValid(guest), "the screen stayed open after the right was taken away");
            h.succeed();
        });
    }

    private static void rewireRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        ServerPlayer guest = join(h);
        h.runAfterDelay(5, () -> {
            grant(b, c, guest, allBut(Right.REWIRE));
            CableEntity cable = b.bundle(CELL);

            use(b, guest, new ItemStack(Cables.CONDUIT.get(), 4), CELL);
            b.check(!cable.conduit(), "a conduit went round cables without the right to rewire");
            cable.conduit(true);
            aim(b, guest, CELL);
            guest.gameMode.destroyBlock(cable.getBlockPos());
            b.check(cable.conduit(), "the conduit was taken off without the right to rewire");
            cable.conduit(false);
            cable.cover(Blocks.STONE.defaultBlockState());
            guest.gameMode.destroyBlock(cable.getBlockPos());
            b.check(cable.cover() != null, "the cover was taken off without the right to rewire");
            cable.uncover(true, false);
            aim(b, guest, CELL);
            guest.gameMode.destroyBlock(cable.getBlockPos());
            b.check(b.bundle(CELL) != null, "the cable was broken without the right to rewire");

            BlockPos tower = h.absolutePos(A);
            guest.gameMode.destroyBlock(tower);
            b.check(h.getLevel().getBlockEntity(tower) instanceof TowerCase, "the computer was broken without the right to rewire");

            grant(b, c, guest, Set.of(Right.REWIRE));
            use(b, guest, new ItemStack(Cables.CONDUIT.get(), 4), CELL);
            b.check(cable.conduit(), "the right to rewire did not allow a conduit");
            guest.gameMode.destroyBlock(tower);
            b.check(!(h.getLevel().getBlockEntity(tower) instanceof TowerCase), "the right to rewire did not allow breaking the computer");
            h.succeed();
        });
    }

    /** The rights of the older network hold for both, so a guest cannot bring theirs. A younger one they may connect. */
    private static void olderNetworkTakesNothingOver(GameTestHelper h) {
        Bench guest = new Bench(h), b = new Bench(h);
        Computer theirs = guest.computer(A), c = b.computer(B);
        h.runAfterDelay(5, () -> {
            grant(b, c, guest.player, Set.of(Right.REWIRE));
            b.check("siliconics.refused.older".equals(guest.cable(A, Direction.SOUTH, B, Direction.NORTH)), "a guest handed the network over");
            b.same(b.networks().graph().runsOf(c.id()).size(), 0, "cables at the computer");
            grant(b, c, guest.player, Set.of(Right.REWIRE, Right.MANAGE));
            guest.fine(guest.cable(A, Direction.SOUTH, B, Direction.NORTH));
            b.check(b.networks().access(c.id()).owner().equals(guest.player.getUUID()), "the older network did not take over with a manager's leave");
            h.succeed();
        });
    }

    private static void drivesNeedRightsOfTheirOwner(GameTestHelper h) {
        Bench b = new Bench(h), guest = new Bench(h);
        Computer c = b.computer(A);
        Computer theirs = guest.computer(B, "ssd");
        h.runAfterDelay(5, () -> {
            grant(b, c, guest.player, Set.of(Right.REWIRE, Right.INSERT));
            guest.fine(guest.cable(A, Direction.SOUTH, B, Direction.NORTH));
            h.runAfterDelay(5, () -> {
                Network n = b.network(c);
                b.check(n == b.network(theirs), "the two are not one network");
                b.same(n.insert(null, 0, b.key("minecraft:dirt"), 8, true), 0, "dirt put on the drives of a guest");
                b.check(n.shut(theirs) && !n.shut(c), "the drives of the guest are not reported");
                grant(b, c, guest.player, Set.of(Right.REWIRE, Right.INSERT, Right.TAKE));
                h.runAfterDelay(5, () -> {
                    b.same(b.network(c).insert(null, 0, b.key("minecraft:dirt"), 8, true), 8, "dirt put on the drives of a member");
                    h.succeed();
                });
            });
        });
    }

    private static void unprotectedBlocksCanBeBroken(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        ServerPlayer guest = join(h);
        h.runAfterDelay(5, () -> {
            boolean before = Protection.PROTECT.get();
            Protection.PROTECT.bind(() -> false);
            aim(b, guest, CELL);
            guest.gameMode.destroyBlock(h.absolutePos(CELL));
            guest.gameMode.destroyBlock(h.absolutePos(A));
            Protection.PROTECT.bind(() -> before);
            b.check(b.bundle(CELL) == null, "the cable stayed although blocks are not protected");
            b.check(!(h.getLevel().getBlockEntity(h.absolutePos(A)) instanceof TowerCase), "the computer stayed although blocks are not protected");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the rights screen
    /** Sends what a player's game sends when a button of an open screen is pressed, true or forged. */
    private static void press(ServerPlayer player, int containerId, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(player.registryAccess(), buf -> { buf.writeVarInt(containerId); buf.writeVarInt(action); extra.accept(buf); })), player);
    }
    private static void press(ServerPlayer player, int action, Consumer<RegistryFriendlyByteBuf> extra) { press(player, player.containerMenu.containerId, action, extra); }

    private static void toggle(ServerPlayer manager, int type, String key, Right right) {
        press(manager, AccessMenu.TOGGLE, buf -> { buf.writeByte(type); buf.writeUtf(key); buf.writeByte(right.ordinal()); });
    }
    private static void toggle(ServerPlayer manager, ServerPlayer target, Right right) { toggle(manager, AccessMenu.PLAYER, target.getUUID().toString(), right); }
    private static void add(ServerPlayer manager, String name) { press(manager, AccessMenu.ADD, buf -> buf.writeUtf(name)); }
    private static void remove(ServerPlayer manager, int type, String key) { press(manager, AccessMenu.REMOVE, buf -> { buf.writeByte(type); buf.writeUtf(key); }); }

    /** A computer owned by a second player, who has its rights screen open. */
    private static ServerPlayer ownerAtScreen(Bench b, Computer c) {
        ServerPlayer owner = join(b.h);
        b.networks().setAccess(c.id(), Access.ownedBy(owner.getUUID()));
        b.check(AccessMenu.open(owner, c), "the owner was refused their own rights screen");
        b.check(owner.containerMenu instanceof AccessMenu, "no rights screen opened");
        return owner;
    }

    private static void refused(GameTestHelper h, Right missing) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            ServerPlayer owner = ownerAtScreen(b, c), guest = join(h);
            add(owner, guest.getScoreboardName());
            for (Right r : Right.values()) if (r != missing && r != Right.VIEW) toggle(owner, guest, r);
            for (Right r : Right.values()) b.check(b.networks().allows(guest, c.id(), r) == (r != missing), "wrong answer for " + r + " without " + missing);
            toggle(owner, guest, missing);
            b.check(b.networks().allows(guest, c.id(), missing), "the screen could not grant " + missing);
            toggle(owner, guest, missing);
            b.check(!b.networks().allows(guest, c.id(), missing), "the screen could not take " + missing + " away");
            h.succeed();
        });
    }

    private static void manageRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        ServerPlayer guest = join(h);
        h.runAfterDelay(5, () -> {
            grant(b, c, guest, allBut(Right.MANAGE));
            b.check(!AccessMenu.open(guest, c) && !(guest.containerMenu instanceof AccessMenu), "the rights screen opened without the right to manage");
            b.entity(A, TowerCase.class).open(guest);
            boolean on = c.switched();
            press(guest, PcMenu.POWER, buf -> {});
            b.check(c.switched() == on, "the computer was switched without the right to manage");
            grant(b, c, guest, Set.of(Right.MANAGE));
            b.check(AccessMenu.open(guest, c), "the right to manage did not open the rights screen");
            h.succeed();
        });
    }

    private static void forgedPacketRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            ServerPlayer owner = ownerAtScreen(b, c), guest = join(h);
            Access before = b.networks().access(c.id());
            // With no screen open, and with the number of someone else's screen.
            for (int id : new int[] {0, 1, owner.containerMenu.containerId}) {
                press(guest, id, AccessMenu.TOGGLE, buf -> { buf.writeByte(AccessMenu.EVERYONE); buf.writeUtf(""); buf.writeByte(Right.TAKE.ordinal()); });
                press(guest, id, AccessMenu.ADD, buf -> buf.writeUtf(guest.getScoreboardName()));
            }
            b.check(b.networks().access(c.id()).equals(before), "a player without a screen changed the rights");
            // A screen that was opened with the right, used after the right has gone.
            grant(b, c, guest, Set.of(Right.MANAGE));
            b.check(AccessMenu.open(guest, c), "not opened");
            grant(b, c, guest, Set.of(Right.VIEW));
            Access lost = b.networks().access(c.id());
            toggle(guest, guest, Right.MANAGE);
            toggle(guest, AccessMenu.EVERYONE, "", Right.TAKE);
            add(guest, owner.getScoreboardName());
            remove(guest, AccessMenu.PLAYER, guest.getUUID().toString());
            b.check(b.networks().access(c.id()).equals(lost), "a screen changed the rights after its right was taken away");
            // Nonsense must be dropped and must not stop the server.
            press(owner, 99, buf -> {});
            press(owner, AccessMenu.TOGGLE, buf -> { buf.writeByte(77); buf.writeUtf("x"); buf.writeByte(77); });
            press(owner, AccessMenu.TOGGLE, buf -> { buf.writeByte(AccessMenu.PLAYER); buf.writeUtf("not an id"); buf.writeByte(0); });
            press(owner, AccessMenu.REMOVE, buf -> { buf.writeByte(AccessMenu.PLAYER); buf.writeUtf("not an id"); });
            press(owner, AccessMenu.REMOVE, buf -> {});
            b.check(b.networks().access(c.id()).equals(lost), "nonsense changed the rights");
            h.succeed();
        });
    }

    private static void ownerCannotLockSelfOut(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            ServerPlayer owner = ownerAtScreen(b, c), friend = join(h);
            add(owner, owner.getScoreboardName());
            for (Right r : Right.values()) toggle(owner, owner, r);
            grant(b, c, friend, Set.of(Right.MANAGE));
            b.check(AccessMenu.open(friend, c), "not opened");
            for (Right r : Right.values()) toggle(friend, owner, r);
            remove(friend, AccessMenu.PLAYER, owner.getUUID().toString());
            remove(friend, AccessMenu.OWNER, owner.getUUID().toString());
            for (Right r : Right.values()) b.check(b.networks().allows(owner, c.id(), r), "the owner lost " + r);
            b.check(b.networks().access(c.id()).owner().equals(owner.getUUID()), "the owner changed");
            b.check(!b.networks().access(c.id()).players().containsKey(owner.getUUID()), "the owner was given a grant of their own");
            h.succeed();
        });
    }

    private static void teamRightApplies(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            ServerPlayer owner = ownerAtScreen(b, c), member = join(h), other = join(h);
            var board = h.getLevel().getServer().getScoreboard();
            var team = board.addPlayerTeam("t" + member.getScoreboardName());
            board.addPlayerToTeam(member.getScoreboardName(), team);
            toggle(owner, AccessMenu.TEAM, team.getName(), Right.TAKE);
            b.check(b.networks().allows(member, c.id(), Right.TAKE), "the team right does not reach its member");
            b.check(!b.networks().allows(member, c.id(), Right.INSERT), "the team got more than was given");
            b.check(!b.networks().allows(other, c.id(), Right.TAKE), "someone outside the team has its right");
            board.removePlayerFromTeam(member.getScoreboardName(), team);
            b.check(!b.networks().allows(member, c.id(), Right.TAKE), "leaving the team kept the right");
            board.removePlayerTeam(team);
            // A grant for a team that is gone can still be cleared.
            toggle(owner, AccessMenu.TEAM, "t" + member.getScoreboardName(), Right.TAKE);
            b.check(b.networks().access(c.id()).teams().isEmpty(), "the grant of a removed team stayed");
            h.succeed();
        });
    }

    /** The game test server of this version keeps no names of players, which every other server does. */
    private static void nameCache(MinecraftServer server) {
        if (server.getProfileCache() != null) return;
        try {
            var services = MinecraftServer.class.getDeclaredField("services");
            services.setAccessible(true);
            Services old = (Services) services.get(server);
            File file = server.getWorldPath(LevelResource.ROOT).resolve("usercache.json").toFile();
            services.set(server, new Services(old.sessionService(), old.servicesKeySet(), old.profileRepository(), new GameProfileCache(old.profileRepository(), file)));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void offlinePlayerAddedByName(GameTestHelper h) {
        nameCache(h.getLevel().getServer());
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            ServerPlayer owner = ownerAtScreen(b, c), gone = join(h);
            h.getLevel().getServer().getPlayerList().remove(gone);
            add(owner, gone.getScoreboardName().toUpperCase(java.util.Locale.ROOT));
            b.check(b.networks().access(c.id()).players().getOrDefault(gone.getUUID(), Set.of()).equals(Set.of(Right.VIEW)), "a player who is away was not added with the right to view");
            int players = b.networks().access(c.id()).players().size();
            add(owner, "nobody_at_all");
            b.check(b.networks().access(c.id()).players().size() == players, "a name the server has never seen was added");
            remove(owner, AccessMenu.PLAYER, gone.getUUID().toString());
            b.check(!b.networks().access(c.id()).players().containsKey(gone.getUUID()), "the player was not removed");
            h.succeed();
        });
    }

    private static void operatorsMayOpenRights(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        ServerPlayer op = join(h);
        h.runAfterDelay(5, () -> {
            var players = h.getLevel().getServer().getPlayerList();
            players.op(op.getGameProfile());
            boolean before = AccessMenu.OPERATORS.get();
            AccessMenu.OPERATORS.bind(() -> false);
            boolean shut = AccessMenu.open(op, c);
            AccessMenu.OPERATORS.bind(() -> true);
            boolean open = AccessMenu.open(op, c);
            AccessMenu.OPERATORS.bind(() -> before);
            players.deop(op.getGameProfile());
            b.check(!shut, "an operator got in although the setting is off");
            b.check(open, "an operator was refused");
            h.succeed();
        });
    }

    private static void accessKeyOpensRights(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        h.runAfterDelay(5, () -> {
            ServerPlayer owner = join(h), guest = join(h);
            b.networks().setAccess(c.id(), Access.ownedBy(owner.getUUID()));
            for (BlockPos at : new BlockPos[] {A, CELL}) {
                use(b, guest, new ItemStack(Security.ACCESS_KEY.get()), at);
                b.check(!(guest.containerMenu instanceof AccessMenu), "the access key let a stranger in at " + at);
                use(b, owner, new ItemStack(Security.ACCESS_KEY.get()), at);
                b.check(owner.containerMenu instanceof AccessMenu, "the access key did not open the rights at " + at);
                owner.closeContainer();
            }
            h.succeed();
        });
    }

    private static List<String> logged(Bench b, long device) {
        return SecurityData.of(b.h.getLevel().getServer()).log(b.networks(), device).stream()
                .map(e -> ((TranslatableContents) e.line().getContents()).getKey().replace("siliconics.security.log.", "")).toList();
    }

    private static void securityLogKeepsFiftyAndIsSaved(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A), other = b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        h.runAfterDelay(5, () -> {
            ServerPlayer owner = ownerAtScreen(b, c);
            for (int i = 0; i < 60; i++) toggle(owner, AccessMenu.EVERYONE, "", Right.VIEW);
            toggle(owner, AccessMenu.EVERYONE, "", Right.TAKE);
            List<String> log = logged(b, c.id());
            b.same(log.size(), 50, "events kept");
            b.check(log.getLast().equals("granted"), "the newest event is not last: " + log.getLast());
            b.same(logged(b, other.id()).size(), 50, "events seen from another device of the network");

            var server = h.getLevel().getServer();
            server.overworld().getDataStorage().save();
            dev.siliconics.platform.Platform.GET.waitForSaves();
            var folder = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(server.overworld().dimension(), server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("data");
            var files = new net.minecraft.world.level.storage.DimensionDataStorage(folder.toFile(), server.getFixerUpper(), h.getLevel().registryAccess());
            b.same(SecurityData.of(files).log(b.networks(), c.id()).size(), 50, "events after a restart");

            b.networks().cut(b.bundle(CELL).strands().getFirst().run(), h.getLevel(), h.absolutePos(CELL), false);
            h.runAfterDelay(3, () -> {
                b.check(c.network() != other.network(), "the network was not cut in two");
                b.same(logged(b, c.id()).size(), 50, "events of one half after the cable was cut");
                b.same(logged(b, other.id()).size(), 50, "events of the other half after the cable was cut");
                h.succeed();
            });
        });
    }

    // ------------------------------------------------------------------ hacking
    /** Two cabled computers that belong to the bench player, the first with a drive. Hacking is on. */
    private static Computer target(Bench b) {
        Hacks.ENABLED.bind(() -> true);
        Computer c = b.computer(A, "ssd");
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        // A full tower does not last the half minute a break-in takes to connect.
        b.h.onEachTick(() -> { b.energy(A); b.energy(B); });
        return c;
    }

    private static void plant(Bench b, ServerPlayer hacker, BlockPos at) { use(b, hacker, new ItemStack(Security.INTRUSION_KIT.item().get()), at); }
    private static boolean planted(Bench b, BlockPos at) {
        CableEntity c = b.bundle(at);
        return c != null && c.parts().stream().anyMatch(p -> p.kind == Security.INTRUSION_KIT);
    }
    private static boolean running(ServerPlayer hacker) { Hack k = Hacks.state(hacker); return k != null && !k.ended(); }
    private static boolean connected(ServerPlayer hacker) { Hack k = Hacks.state(hacker); return k != null && k.phase() == Hack.Phase.ACTIVE; }
    private static void choose(ServerPlayer hacker, Hack.Goal goal) { press(hacker, HackMenu.GOAL, buf -> buf.writeByte(goal.ordinal())); }
    private static void take(ServerPlayer hacker, ResKey key) { press(hacker, HackMenu.TAKE, buf -> { buf.writeVarInt(0); buf.writeInt(key.hashCode()); }); }
    private static int holds(ServerPlayer player) { return player.getInventory().countItem(Items.STONE); }

    private static void offByDefault(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        ServerPlayer hacker = join(h);
        h.runAfterDelay(5, () -> {
            b.check(!Hacks.ENABLED.standard, "hacking is on by default");
            boolean before = Hacks.ENABLED.get();
            Hacks.ENABLED.bind(() -> false);
            use(b, hacker, new ItemStack(Security.INTRUSION_KIT.item().get()), CELL);
            String remote = Hacks.startRemote(hacker, c);
            Hacks.ENABLED.bind(() -> before);
            b.check(!planted(b, CELL) && hacker.getMainHandItem().getCount() == 1, "the kit was placed although hacking is off");
            b.check("siliconics.hack.off".equals(remote) && !running(hacker), "a break-in started although hacking is off");
            h.succeed();
        });
    }

    /** Stands for the firewall of a router, joined to the network without a cable. */
    private static final class TestFirewall extends NetDevice implements Firewall {
        TestFirewall(BlockEntity host) { super(host, 1); }
        @Override public String kind() { return "siliconics.device.computer"; }
        @Override public int firewallTier() { return 1; }
    }

    private static void firewallAddsTime(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        ServerPlayer hacker = join(h);
        NetDevice wall = new TestFirewall(b.entity(B, TowerCase.class));
        h.runAfterDelay(5, () -> {
            b.networks().attach(wall);
            b.networks().bridge(b.networks().newRunId(), c, wall, 10);
        });
        h.runAfterDelay(10, () -> plant(b, hacker, CELL));
        h.runAfterDelay(1_200, () -> b.check(running(hacker) && !connected(hacker), "a firewall of tier 1 did not add 30 seconds"));
        h.runAfterDelay(1_220, () -> {
            b.check(connected(hacker), "it did not connect after 60 seconds");
            b.networks().remove(wall);
            h.succeed();
        });
    }

    private static void theftRateCapped(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        ServerPlayer first = join(h), second = join(h);
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.same(b.network(c).insert(null, 0, stone, 200, true), 200, "stone stored");
            plant(b, first, CELL);
            plant(b, second, NEXT);
        });
        h.runAfterDelay(595, () -> {
            b.check(!connected(first), "it connected before 30 seconds");
            choose(first, Hack.Goal.TAKE);
            take(first, stone);
            b.same(b.network(c).count(stone), 200, "stone taken before connecting");
        });
        h.runAfterDelay(610, () -> {
            take(first, stone);
            b.same(holds(first), 0, "stone taken while only looking");
            choose(first, Hack.Goal.TAKE);
            choose(second, Hack.Goal.TAKE);
            take(first, stone);
            take(first, stone);
            take(second, stone);
            b.same(holds(first), 64, "one stack");
            b.same(holds(second), 0, "a second kit took inside the same ten seconds");
            b.same(b.network(c).count(stone), 136, "stone left");
        });
        h.runAfterDelay(805, () -> {
            take(first, stone);
            b.same(holds(first), 64, "stone taken again within ten seconds");
        });
        h.runAfterDelay(815, () -> {
            // Looking and taking in turn must not restart the ten seconds, and a full inventory takes nothing.
            var inventory = first.getInventory();
            for (int i = 0; i < 36; i++) if (inventory.getItem(i).isEmpty()) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
            take(first, stone);
            b.same(b.network(c).count(stone), 136, "stone lost into a full inventory");
            for (int i = 0; i < 36; i++) if (inventory.getItem(i).is(Items.DIRT)) { inventory.setItem(i, ItemStack.EMPTY); break; }
            choose(first, Hack.Goal.VIEW);
            choose(first, Hack.Goal.TAKE);
            take(first, stone);
            b.same(holds(first), 128, "the second stack");
            b.same(b.network(c).count(stone) + holds(first) + holds(second), 200, "stone in all");
            h.succeed();
        });
    }

    private static void slowdownEnds(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        ServerPlayer first = join(h), second = join(h);
        double[] full = {0};
        int seconds = Hacks.SLOW_SECONDS.get();
        h.runAfterDelay(5, () -> {
            plant(b, first, CELL);
            plant(b, second, NEXT);
        });
        h.runAfterDelay(610, () -> {
            Hacks.SLOW_SECONDS.bind(() -> 3);
            full[0] = b.network(c).speed();
            choose(first, Hack.Goal.SLOW);
        });
        h.runAfterDelay(615, () -> {
            b.check(Math.abs(b.network(c).speed() - full[0] / 2) < 1e-6, "speed " + b.network(c).speed() + " of " + full[0]);
            choose(second, Hack.Goal.SLOW);
            b.check(Hacks.state(second).goal() == Hack.Goal.VIEW, "a second slowdown started on top of the first");
        });
        h.runAfterDelay(680, () -> {
            b.check(Math.abs(b.network(c).speed() - full[0]) < 1e-6, "the network stayed slow");
            b.check(!running(first), "the break-in did not end with the slowdown");
            choose(second, Hack.Goal.SLOW);
            b.check(Hacks.state(second).goal() == Hack.Goal.VIEW, "another slowdown inside the ten minutes");
            Hacks.SLOW_SECONDS.bind(() -> seconds);
            h.succeed();
        });
    }

    private static void cuttingCableEndsHack(GameTestHelper h) {
        Bench b = new Bench(h);
        target(b);
        ServerPlayer hacker = join(h);
        h.runAfterDelay(5, () -> plant(b, hacker, CELL));
        h.runAfterDelay(10, () -> {
            b.check(running(hacker) && planted(b, CELL), "no break-in started");
            b.check(hacker.containerMenu instanceof HackMenu, "the screen of the kit did not open");
            aim(b, hacker, FAR_CELL);
            hacker.gameMode.destroyBlock(h.absolutePos(FAR_CELL));
            b.check(b.bundle(FAR_CELL) != null, "the hacker cut the cable");
            aim(b, b.player, FAR_CELL);
            b.player.gameMode.destroyBlock(h.absolutePos(FAR_CELL));
        });
        h.runAfterDelay(15, () -> {
            b.check(!running(hacker), "the break-in outlived the cable");
            h.succeed();
        });
    }

    private static boolean takeOffKit(Bench b, BlockPos at, ServerPlayer by) {
        CableEntity cable = b.bundle(at);
        var kit = cable.parts().iterator().next();
        return CableBlock.breakPiece(b.h.getLevel(), cable, new CableEntity.Target(null, kit, 0, net.minecraft.world.phys.shapes.Shapes.block()), by, false);
    }

    private static void removingKitEndsHack(GameTestHelper h) {
        Bench b = new Bench(h);
        target(b);
        ServerPlayer hacker = join(h), other = join(h), third = join(h);
        h.runAfterDelay(5, () -> {
            plant(b, hacker, CELL);
            plant(b, other, NEXT);
        });
        h.runAfterDelay(10, () -> {
            b.check(!takeOffKit(b, CELL, third), "a passer-by took the kit off");
            // The owner of the network takes one kit off. The hacker may take their own back.
            b.check(takeOffKit(b, CELL, b.player), "the owner could not remove the kit");
            b.check(takeOffKit(b, NEXT, other), "the hacker could not take their kit back");
        });
        h.runAfterDelay(15, () -> {
            b.check(!running(hacker) && !running(other), "a break-in outlived its kit");
            b.check(!planted(b, CELL) && !planted(b, NEXT), "a kit is still there");
            b.check(b.bundle(CELL) != null && !b.bundle(CELL).strands().isEmpty(), "the cable went with the kit");
            h.succeed();
        });
    }

    private static void leavingOrUnloadingEndsHack(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        ServerPlayer walker = join(h), leaver = join(h), stayer = join(h);
        h.runAfterDelay(5, () -> {
            plant(b, walker, CELL);
            plant(b, leaver, NEXT);
        });
        h.runAfterDelay(10, () -> {
            // Both distances are from the kit, along the line the player stands off it.
            walker.setPos(Vec3.atCenterOf(h.absolutePos(CELL)).add(30, 0, 0));
            h.getLevel().getServer().getPlayerList().remove(leaver);
        });
        h.runAfterDelay(14, () -> {
            b.check(running(walker), "30 blocks away already ended it");
            walker.setPos(Vec3.atCenterOf(h.absolutePos(CELL)).add(34, 0, 0));
            b.check(!running(leaver), "the break-in outlived the hacker leaving");
            plant(b, stayer, FAR_CELL);
        });
        h.runAfterDelay(18, () -> {
            b.check(!running(walker), "34 blocks away did not end it");
            b.check(running(stayer), "no break-in");
            // What an unloaded chunk does to the computers at both ends.
            b.networks().detach(c);
            b.networks().detach(b.entity(B, TowerCase.class).computer());
        });
        h.runAfterDelay(24, () -> {
            b.check(!running(stayer), "the break-in outlived the network being unloaded");
            h.succeed();
        });
    }

    private static void offlineOwnerSafe(GameTestHelper h) {
        nameCache(h.getLevel().getServer());
        Bench b = new Bench(h);
        Computer c = target(b);
        ServerPlayer owner = join(h), hacker = join(h), mate = join(h);
        var server = h.getLevel().getServer();
        var board = server.getScoreboard();
        var team = board.addPlayerTeam("t" + mate.getScoreboardName());
        h.runAfterDelay(5, () -> {
            b.networks().setAccess(c.id(), Access.ownedBy(owner.getUUID()));
            board.addPlayerToTeam(owner.getScoreboardName(), team);
            server.getPlayerList().remove(owner);
            plant(b, hacker, CELL);
            b.check(!planted(b, CELL) && !running(hacker), "a break-in started with the owner away");
            board.addPlayerToTeam(mate.getScoreboardName(), team);
            plant(b, hacker, CELL);
            b.check(running(hacker), "a team member online did not count");
        });
        h.runAfterDelay(10, () -> {
            b.check(running(hacker), "it ended although a team member is online");
            board.removePlayerFromTeam(mate.getScoreboardName(), team);
        });
        h.runAfterDelay(15, () -> {
            b.check(!running(hacker), "it went on with nobody of the team online");
            board.removePlayerTeam(team);
            h.succeed();
        });
    }

    private static int messages(EmbeddedChannel wire, String key) {
        int n = 0;
        // The server holds messages back until the end of a tick.
        wire.flushOutbound();
        for (Object o : wire.outboundMessages()) {
            if (o instanceof ClientboundSystemChatPacket chat && chat.content().getContents() instanceof TranslatableContents t && t.getKey().equals(key)) n++;
        }
        return n;
    }

    private static void defendersAreAlerted(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        EmbeddedChannel[] ownerWire = new EmbeddedChannel[1], mateWire = new EmbeddedChannel[1], strangerWire = new EmbeddedChannel[1];
        ServerPlayer owner = join(h, ownerWire), mate = join(h, mateWire), hacker = join(h);
        join(h, strangerWire);
        var board = h.getLevel().getServer().getScoreboard();
        var team = board.addPlayerTeam("t" + mate.getScoreboardName());
        h.runAfterDelay(5, () -> {
            board.addPlayerToTeam(owner.getScoreboardName(), team);
            board.addPlayerToTeam(mate.getScoreboardName(), team);
            b.networks().setAccess(c.id(), Access.ownedBy(owner.getUUID()));
            plant(b, hacker, CELL);
            for (EmbeddedChannel wire : List.of(ownerWire[0], mateWire[0])) b.same(messages(wire, "siliconics.security.alert_start"), 1, "warnings at the start");
            b.same(messages(strangerWire[0], "siliconics.security.alert_start"), 0, "warnings to a stranger");
        });
        h.runAfterDelay(615, () -> {
            for (EmbeddedChannel wire : List.of(ownerWire[0], mateWire[0])) b.same(messages(wire, "siliconics.security.alert_success"), 1, "warnings on success");
            List<String> log = logged(b, c.id());
            b.check(log.contains("hack_start") && log.contains("hack_success"), "the log has " + log);
            board.removePlayerTeam(team);
            h.succeed();
        });
    }

    private static void remoteHackWorks(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        ServerPlayer hacker = join(h);
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.network(c).insert(null, 0, stone, 10, true);
            b.check(Hacks.startRemote(hacker, c) == null, "it did not start");
            b.check(hacker.containerMenu instanceof HackMenu, "no screen opened");
        });
        h.runAfterDelay(300, () -> b.check(Hacks.startRemote(hacker, c) == null, "asking again failed"));
        h.runAfterDelay(610, () -> {
            b.check(connected(hacker), "asking again started the 30 seconds over");
            choose(hacker, Hack.Goal.TAKE);
            take(hacker, stone);
            b.same(holds(hacker), 10, "stone taken from afar");
            hacker.setPos(hacker.position().add(40, 0, 0));
        });
        h.runAfterDelay(615, () -> {
            b.check(!running(hacker), "it went on out of range");
            h.succeed();
        });
    }
}

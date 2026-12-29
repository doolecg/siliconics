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
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.DimensionDataStorage;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.LevelResource;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.Stacks;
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
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.ServerScoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerList;
import net.minecraft.server.management.PlayerProfileCache;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;

final class SecurityTests {
    private SecurityTests() {}

    static void register() {
        SharedGameTests.add("viewRefused", 60, SecurityTests::viewRefused);
        SharedGameTests.add("rewireRefused", 80, SecurityTests::rewireRefused);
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
    static EntityPlayerMP join(GameTestHelper h) { return join(h, new EmbeddedChannel[1]); }
    private static EntityPlayerMP join(GameTestHelper h, EmbeddedChannel[] wire) {
        EntityPlayerMP player = Joining.player(h.getLevel(), "g" + UUID.randomUUID().toString().substring(0, 8));
        wire[0] = Joining.join(player);
        player.setGameType(GameType.SURVIVAL);
        Acts.move(player, Positions.atCenterOf(h.absolutePos(new BlockPos(9, 1, 13))));
        return player;
    }

    private static void grant(Bench b, Computer c, EntityPlayerMP who, Set<Right> rights) {
        b.networks().setAccess(c.id(), b.networks().access(c.id()).withPlayer(who.getUniqueID(), rights));
    }
    private static Set<Right> allBut(Right missing) { return EnumSet.complementOf(EnumSet.of(missing)); }

    /** Stands a player over the first thing in a cable block and looks down at it. */
    private static void aim(Bench b, EntityPlayerMP player, BlockPos pos) {
        CableEntity c = b.bundle(pos);
        b.check(c != null, "there is no cable at " + pos);
        var bounds = c.strands().getFirst().boxes().getFirst().bounds();
        BlockPos at = c.getPos();
        Vec3d aim = new Vec3d(at.getX() + (bounds.x0() + bounds.x1()) / 32, at.getY() + (bounds.y0() + bounds.y1()) / 32, at.getZ() + (bounds.z0() + bounds.z1()) / 32);
        Acts.move(player, aim.x, aim.y + 1, aim.z);
        Acts.look(player, aim);
    }

    /** Uses the held item on the top of a block, the way a click does. */
    private static void use(Bench b, EntityPlayerMP player, ItemStack stack, BlockPos pos) {
        BlockPos at = b.h.absolutePos(pos);
        player.setHeldItem(EnumHand.MAIN_HAND, stack);
        Players.useItemOn(player.interactionManager, player, b.h.getLevel(), player.getHeldItemMainhand(), EnumHand.MAIN_HAND,
                new BlockHitResult(Positions.atCenterOf(at), EnumFacing.UP, at, false));
    }

    // ------------------------------------------------------------------ rights in the framework
    private static void viewRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        EntityPlayerMP guest = join(h);
        h.runAfterDelay(5, () -> {
            TowerCase tower = b.entity(A, TowerCase.class);
            grant(b, c, guest, allBut(Right.VIEW));
            tower.open(guest);
            b.check(!(guest.openContainer instanceof PcMenu), "the computer opened without the right to view it");
            grant(b, c, guest, Set.of(Right.VIEW));
            tower.open(guest);
            b.check(guest.openContainer instanceof PcMenu, "the right to view did not open it");
            b.check(guest.openContainer.canInteractWith(guest), "the screen closes although the right is there");
            grant(b, c, guest, Set.of(Right.TAKE));
            b.check(!guest.openContainer.canInteractWith(guest), "the screen stayed open after the right was taken away");
            h.succeed();
        });
    }

    private static void rewireRefused(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        EntityPlayerMP guest = join(h);
        h.runAfterDelay(5, () -> {
            grant(b, c, guest, allBut(Right.REWIRE));
            CableEntity cable = b.bundle(CELL);

            use(b, guest, Stacks.of(Cables.CONDUIT.get(), 4), CELL);
            b.check(!cable.conduit(), "a conduit went round cables without the right to rewire");
            cable.conduit(true);
            aim(b, guest, CELL);
            guest.interactionManager.tryHarvestBlock(cable.getPos());
            b.check(cable.conduit(), "the conduit was taken off without the right to rewire");
            cable.conduit(false);
            cable.cover(Blocks.STONE.getDefaultState());
            guest.interactionManager.tryHarvestBlock(cable.getPos());
            b.check(cable.cover() != null, "the cover was taken off without the right to rewire");
            cable.uncover(true, false);
            aim(b, guest, CELL);
            guest.interactionManager.tryHarvestBlock(cable.getPos());
            b.check(b.bundle(CELL) != null, "the cable was broken without the right to rewire");

            BlockPos tower = h.absolutePos(A);
            guest.interactionManager.tryHarvestBlock(tower);
            b.check(h.getLevel().getTileEntity(tower) instanceof TowerCase, "the computer was broken without the right to rewire");

            grant(b, c, guest, Set.of(Right.REWIRE));
            use(b, guest, Stacks.of(Cables.CONDUIT.get(), 4), CELL);
            b.check(cable.conduit(), "the right to rewire did not allow a conduit");
            guest.interactionManager.tryHarvestBlock(tower);
            b.check(!(h.getLevel().getTileEntity(tower) instanceof TowerCase), "the right to rewire did not allow breaking the computer");
            h.succeed();
        });
    }

    private static void unprotectedBlocksCanBeBroken(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        EntityPlayerMP guest = join(h);
        h.runAfterDelay(5, () -> {
            boolean before = Protection.PROTECT.get();
            Protection.PROTECT.bind(() -> false);
            aim(b, guest, CELL);
            guest.interactionManager.tryHarvestBlock(h.absolutePos(CELL));
            guest.interactionManager.tryHarvestBlock(h.absolutePos(A));
            Protection.PROTECT.bind(() -> before);
            b.check(b.bundle(CELL) == null, "the cable stayed although blocks are not protected");
            b.check(!(h.getLevel().getTileEntity(h.absolutePos(A)) instanceof TowerCase), "the computer stayed although blocks are not protected");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ the rights screen
    /** Sends what a player's game sends when a button of an open screen is pressed, true or forged. */
    private static void press(EntityPlayerMP player, int containerId, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(Entities.registryAccess(player), buf -> { buf.writeVarInt(containerId); buf.writeVarInt(action); extra.accept(buf); })), player);
    }
    private static void press(EntityPlayerMP player, int action, Consumer<RegistryFriendlyByteBuf> extra) { press(player, player.openContainer.windowId, action, extra); }

    private static void toggle(EntityPlayerMP manager, int type, String key, Right right) {
        press(manager, AccessMenu.TOGGLE, buf -> { buf.writeByte(type); buf.writeUtf(key); buf.writeByte(right.ordinal()); });
    }
    private static void toggle(EntityPlayerMP manager, EntityPlayerMP target, Right right) { toggle(manager, AccessMenu.PLAYER, target.getUniqueID().toString(), right); }
    private static void add(EntityPlayerMP manager, String name) { press(manager, AccessMenu.ADD, buf -> buf.writeUtf(name)); }
    private static void remove(EntityPlayerMP manager, int type, String key) { press(manager, AccessMenu.REMOVE, buf -> { buf.writeByte(type); buf.writeUtf(key); }); }

    /** A computer owned by a second player, who has its rights screen open. */
    private static EntityPlayerMP ownerAtScreen(Bench b, Computer c) {
        EntityPlayerMP owner = join(b.h);
        b.networks().setAccess(c.id(), Access.ownedBy(owner.getUniqueID()));
        b.check(AccessMenu.open(owner, c), "the owner was refused their own rights screen");
        b.check(owner.openContainer instanceof AccessMenu, "no rights screen opened");
        return owner;
    }

    private static void refused(GameTestHelper h, Right missing) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            EntityPlayerMP owner = ownerAtScreen(b, c), guest = join(h);
            add(owner, guest.getName());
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
        EntityPlayerMP guest = join(h);
        h.runAfterDelay(5, () -> {
            grant(b, c, guest, allBut(Right.MANAGE));
            b.check(!AccessMenu.open(guest, c) && !(guest.openContainer instanceof AccessMenu), "the rights screen opened without the right to manage");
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
            EntityPlayerMP owner = ownerAtScreen(b, c), guest = join(h);
            Access before = b.networks().access(c.id());
            // With no screen open, and with the number of someone else's screen.
            for (int id : new int[] {0, 1, owner.openContainer.windowId}) {
                press(guest, id, AccessMenu.TOGGLE, buf -> { buf.writeByte(AccessMenu.EVERYONE); buf.writeUtf(""); buf.writeByte(Right.TAKE.ordinal()); });
                press(guest, id, AccessMenu.ADD, buf -> buf.writeUtf(guest.getName()));
            }
            b.check(b.networks().access(c.id()).equals(before), "a player without a screen changed the rights");
            // A screen that was opened with the right, used after the right has gone.
            grant(b, c, guest, Set.of(Right.MANAGE));
            b.check(AccessMenu.open(guest, c), "not opened");
            grant(b, c, guest, Set.of(Right.VIEW));
            Access lost = b.networks().access(c.id());
            toggle(guest, guest, Right.MANAGE);
            toggle(guest, AccessMenu.EVERYONE, "", Right.TAKE);
            add(guest, owner.getName());
            remove(guest, AccessMenu.PLAYER, guest.getUniqueID().toString());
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
            EntityPlayerMP owner = ownerAtScreen(b, c), friend = join(h);
            add(owner, owner.getName());
            for (Right r : Right.values()) toggle(owner, owner, r);
            grant(b, c, friend, Set.of(Right.MANAGE));
            b.check(AccessMenu.open(friend, c), "not opened");
            for (Right r : Right.values()) toggle(friend, owner, r);
            remove(friend, AccessMenu.PLAYER, owner.getUniqueID().toString());
            remove(friend, AccessMenu.OWNER, owner.getUniqueID().toString());
            for (Right r : Right.values()) b.check(b.networks().allows(owner, c.id(), r), "the owner lost " + r);
            b.check(b.networks().access(c.id()).owner().equals(owner.getUniqueID()), "the owner changed");
            b.check(!b.networks().access(c.id()).players().containsKey(owner.getUniqueID()), "the owner was given a grant of their own");
            h.succeed();
        });
    }

    private static void teamRightApplies(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            EntityPlayerMP owner = ownerAtScreen(b, c), member = join(h), other = join(h);
            var board = Servers.getScoreboard(h.getLevel().getMinecraftServer());
            var team = board.createTeam("t" + member.getName());
            board.addPlayerToTeam(member.getName(), team.getName());
            toggle(owner, AccessMenu.TEAM, team.getName(), Right.TAKE);
            b.check(b.networks().allows(member, c.id(), Right.TAKE), "the team right does not reach its member");
            b.check(!b.networks().allows(member, c.id(), Right.INSERT), "the team got more than was given");
            b.check(!b.networks().allows(other, c.id(), Right.TAKE), "someone outside the team has its right");
            board.removePlayerFromTeam(member.getName(), team);
            b.check(!b.networks().allows(member, c.id(), Right.TAKE), "leaving the team kept the right");
            board.removeTeam(team);
            // A grant for a team that is gone can still be cleared.
            toggle(owner, AccessMenu.TEAM, "t" + member.getName(), Right.TAKE);
            b.check(b.networks().access(c.id()).teams().isEmpty(), "the grant of a removed team stayed");
            h.succeed();
        });
    }

    private static void offlinePlayerAddedByName(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        h.runAfterDelay(5, () -> {
            EntityPlayerMP owner = ownerAtScreen(b, c), gone = join(h);
            Acts.leave(gone);
            add(owner, gone.getName().toUpperCase(java.util.Locale.ROOT));
            b.check(b.networks().access(c.id()).players().getOrDefault(gone.getUniqueID(), Set.of()).equals(Set.of(Right.VIEW)), "a player who is away was not added with the right to view");
            int players = b.networks().access(c.id()).players().size();
            add(owner, "nobody_at_all");
            b.check(b.networks().access(c.id()).players().size() == players, "a name the server has never seen was added");
            remove(owner, AccessMenu.PLAYER, gone.getUniqueID().toString());
            b.check(!b.networks().access(c.id()).players().containsKey(gone.getUniqueID()), "the player was not removed");
            h.succeed();
        });
    }

    private static void operatorsMayOpenRights(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        EntityPlayerMP op = join(h);
        h.runAfterDelay(5, () -> {
            var players = h.getLevel().getMinecraftServer().getPlayerList();
            players.addOp(op.getGameProfile());
            boolean before = AccessMenu.OPERATORS.get();
            AccessMenu.OPERATORS.bind(() -> false);
            boolean shut = AccessMenu.open(op, c);
            AccessMenu.OPERATORS.bind(() -> true);
            boolean open = AccessMenu.open(op, c);
            AccessMenu.OPERATORS.bind(() -> before);
            players.removeOp(op.getGameProfile());
            b.check(!shut, "an operator got in although the setting is off");
            b.check(open, "an operator was refused");
            h.succeed();
        });
    }

    private static void accessKeyOpensRights(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        h.runAfterDelay(5, () -> {
            EntityPlayerMP owner = join(h), guest = join(h);
            b.networks().setAccess(c.id(), Access.ownedBy(owner.getUniqueID()));
            for (BlockPos at : new BlockPos[] {A, CELL}) {
                use(b, guest, Stacks.of(Security.ACCESS_KEY.get()), at);
                b.check(!(guest.openContainer instanceof AccessMenu), "the access key let a stranger in at " + at);
                use(b, owner, Stacks.of(Security.ACCESS_KEY.get()), at);
                b.check(owner.openContainer instanceof AccessMenu, "the access key did not open the rights at " + at);
                owner.closeScreen();
            }
            h.succeed();
        });
    }

    private static List<String> logged(Bench b, long device) {
        return SecurityData.of(b.h.getLevel().getMinecraftServer()).log(b.networks(), device).stream()
                .map(e -> Joining.key(e.line()).replace("siliconics.security.log.", "")).toList();
    }

    private static void securityLogKeepsFiftyAndIsSaved(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A), other = b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        h.runAfterDelay(5, () -> {
            EntityPlayerMP owner = ownerAtScreen(b, c);
            for (int i = 0; i < 60; i++) toggle(owner, AccessMenu.EVERYONE, "", Right.VIEW);
            toggle(owner, AccessMenu.EVERYONE, "", Right.TAKE);
            List<String> log = logged(b, c.id());
            b.same(log.size(), 50, "events kept");
            b.check(log.getLast().equals("granted"), "the newest event is not last: " + log.getLast());
            b.same(logged(b, other.id()).size(), 50, "events seen from another device of the network");

            var server = h.getLevel().getMinecraftServer();
            Levels.getDataStorage(Servers.overworld(server)).save();
            dev.siliconics.platform.Platform.GET.waitForSaves();
            var folder = Servers.getWorldPath(server, LevelResource.ROOT).resolve("data");
            var files = Acts.files(folder);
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
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        // A full tower does not last the half minute a break-in takes to connect.
        b.h.onEachTick(() -> { b.energy(A); b.energy(B); });
        return c;
    }

    private static void plant(Bench b, EntityPlayerMP hacker, BlockPos at) { use(b, hacker, Stacks.of(Security.INTRUSION_KIT.item().get()), at); }
    private static boolean planted(Bench b, BlockPos at) {
        CableEntity c = b.bundle(at);
        return c != null && c.parts().stream().anyMatch(p -> p.kind == Security.INTRUSION_KIT);
    }
    private static boolean running(EntityPlayerMP hacker) { Hack k = Hacks.state(hacker); return k != null && !k.ended(); }
    private static boolean connected(EntityPlayerMP hacker) { Hack k = Hacks.state(hacker); return k != null && k.phase() == Hack.Phase.ACTIVE; }
    private static void choose(EntityPlayerMP hacker, Hack.Goal goal) { press(hacker, HackMenu.GOAL, buf -> buf.writeByte(goal.ordinal())); }
    private static void take(EntityPlayerMP hacker, ResKey key) { press(hacker, HackMenu.TAKE, buf -> { buf.writeVarInt(0); buf.writeInt(key.hashCode()); }); }
    private static int holds(EntityPlayerMP player) { return Containers.countItem(player.inventory, Items.STONE); }

    private static void offByDefault(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A);
        b.computer(B);
        b.fine(b.cable(A, EnumFacing.SOUTH, B, EnumFacing.NORTH));
        EntityPlayerMP hacker = join(h);
        h.runAfterDelay(5, () -> {
            b.check(!Hacks.ENABLED.standard, "hacking is on by default");
            boolean before = Hacks.ENABLED.get();
            Hacks.ENABLED.bind(() -> false);
            use(b, hacker, Stacks.of(Security.INTRUSION_KIT.item().get()), CELL);
            String remote = Hacks.startRemote(hacker, c);
            Hacks.ENABLED.bind(() -> before);
            b.check(!planted(b, CELL) && hacker.getHeldItemMainhand().getCount() == 1, "the kit was placed although hacking is off");
            b.check("siliconics.hack.off".equals(remote) && !running(hacker), "a break-in started although hacking is off");
            h.succeed();
        });
    }

    /** Stands for the firewall of a router, joined to the network without a cable. */
    private static final class TestFirewall extends NetDevice implements Firewall {
        TestFirewall(TileEntity host) { super(host, 1); }
        @Override public String kind() { return "siliconics.device.computer"; }
        @Override public int firewallTier() { return 1; }
    }

    private static void firewallAddsTime(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        EntityPlayerMP hacker = join(h);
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
        EntityPlayerMP first = join(h), second = join(h);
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
            var inventory = first.inventory;
            for (int i = 0; i < 36; i++) if (inventory.getStackInSlot(i).isEmpty()) inventory.setInventorySlotContents(i, Stacks.of(Items.DIRT, 64));
            take(first, stone);
            b.same(b.network(c).count(stone), 136, "stone lost into a full inventory");
            for (int i = 0; i < 36; i++) if (Stacks.is(inventory.getStackInSlot(i), Items.DIRT)) { inventory.setInventorySlotContents(i, ItemStack.EMPTY); break; }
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
        EntityPlayerMP first = join(h), second = join(h);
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
        EntityPlayerMP hacker = join(h);
        h.runAfterDelay(5, () -> plant(b, hacker, CELL));
        h.runAfterDelay(10, () -> {
            b.check(running(hacker) && planted(b, CELL), "no break-in started");
            b.check(hacker.openContainer instanceof HackMenu, "the screen of the kit did not open");
            aim(b, hacker, FAR_CELL);
            hacker.interactionManager.tryHarvestBlock(h.absolutePos(FAR_CELL));
            b.check(b.bundle(FAR_CELL) != null, "the hacker cut the cable");
            aim(b, b.player, FAR_CELL);
            b.player.interactionManager.tryHarvestBlock(h.absolutePos(FAR_CELL));
        });
        h.runAfterDelay(15, () -> {
            b.check(!running(hacker), "the break-in outlived the cable");
            h.succeed();
        });
    }

    private static boolean takeOffKit(Bench b, BlockPos at, EntityPlayerMP by) {
        CableEntity cable = b.bundle(at);
        var kit = cable.parts().iterator().next();
        return CableBlock.breakPiece(b.h.getLevel(), cable, new CableEntity.Target(null, kit, 0, Shapes.block()), by, false);
    }

    private static void removingKitEndsHack(GameTestHelper h) {
        Bench b = new Bench(h);
        target(b);
        EntityPlayerMP hacker = join(h), other = join(h), third = join(h);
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
        EntityPlayerMP walker = join(h), leaver = join(h), stayer = join(h);
        h.runAfterDelay(5, () -> {
            plant(b, walker, CELL);
            plant(b, leaver, NEXT);
        });
        h.runAfterDelay(10, () -> {
            // Both distances are from the kit, along the line the player stands off it.
            Acts.move(walker, Positions.atCenterOf(h.absolutePos(CELL)).add(30, 0, 0));
            Acts.leave(leaver);
        });
        h.runAfterDelay(14, () -> {
            b.check(running(walker), "30 blocks away already ended it");
            Acts.move(walker, Positions.atCenterOf(h.absolutePos(CELL)).add(34, 0, 0));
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
        Bench b = new Bench(h);
        Computer c = target(b);
        EntityPlayerMP owner = join(h), hacker = join(h), mate = join(h);
        var server = h.getLevel().getMinecraftServer();
        var board = Servers.getScoreboard(server);
        var team = board.createTeam("t" + mate.getName());
        h.runAfterDelay(5, () -> {
            b.networks().setAccess(c.id(), Access.ownedBy(owner.getUniqueID()));
            board.addPlayerToTeam(owner.getName(), team.getName());
            Acts.leave(owner);
            plant(b, hacker, CELL);
            b.check(!planted(b, CELL) && !running(hacker), "a break-in started with the owner away");
            board.addPlayerToTeam(mate.getName(), team.getName());
            plant(b, hacker, CELL);
            b.check(running(hacker), "a team member online did not count");
        });
        h.runAfterDelay(10, () -> {
            b.check(running(hacker), "it ended although a team member is online");
            board.removePlayerFromTeam(mate.getName(), team);
        });
        h.runAfterDelay(15, () -> {
            b.check(!running(hacker), "it went on with nobody of the team online");
            board.removeTeam(team);
            h.succeed();
        });
    }

    private static int messages(EmbeddedChannel wire, String key) { return Collections.frequency(Joining.told(wire), key); }

    private static void defendersAreAlerted(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        EmbeddedChannel[] ownerWire = new EmbeddedChannel[1], mateWire = new EmbeddedChannel[1], strangerWire = new EmbeddedChannel[1];
        EntityPlayerMP owner = join(h, ownerWire), mate = join(h, mateWire), hacker = join(h);
        join(h, strangerWire);
        var board = Servers.getScoreboard(h.getLevel().getMinecraftServer());
        var team = board.createTeam("t" + mate.getName());
        h.runAfterDelay(5, () -> {
            board.addPlayerToTeam(owner.getName(), team.getName());
            board.addPlayerToTeam(mate.getName(), team.getName());
            b.networks().setAccess(c.id(), Access.ownedBy(owner.getUniqueID()));
            plant(b, hacker, CELL);
            for (EmbeddedChannel wire : List.of(ownerWire[0], mateWire[0])) b.same(messages(wire, "siliconics.security.alert_start"), 1, "warnings at the start");
            b.same(messages(strangerWire[0], "siliconics.security.alert_start"), 0, "warnings to a stranger");
        });
        h.runAfterDelay(615, () -> {
            for (EmbeddedChannel wire : List.of(ownerWire[0], mateWire[0])) b.same(messages(wire, "siliconics.security.alert_success"), 1, "warnings on success");
            List<String> log = logged(b, c.id());
            b.check(log.contains("hack_start") && log.contains("hack_success"), "the log has " + log);
            board.removeTeam(team);
            h.succeed();
        });
    }

    private static void remoteHackWorks(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = target(b);
        EntityPlayerMP hacker = join(h);
        ResKey stone = b.key("minecraft:stone");
        h.runAfterDelay(5, () -> {
            b.network(c).insert(null, 0, stone, 10, true);
            b.check(Hacks.startRemote(hacker, c) == null, "it did not start");
            b.check(hacker.openContainer instanceof HackMenu, "no screen opened");
        });
        h.runAfterDelay(300, () -> b.check(Hacks.startRemote(hacker, c) == null, "asking again failed"));
        h.runAfterDelay(610, () -> {
            b.check(connected(hacker), "asking again started the 30 seconds over");
            choose(hacker, Hack.Goal.TAKE);
            take(hacker, stone);
            b.same(holds(hacker), 10, "stone taken from afar");
            Acts.move(hacker, Entities.position(hacker).add(40, 0, 0));
        });
        h.runAfterDelay(615, () -> {
            b.check(!running(hacker), "it went on out of range");
            h.succeed();
        });
    }
}

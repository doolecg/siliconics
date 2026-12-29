package dev.siliconics.security;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Strand;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.Side;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Hack;
import dev.siliconics.core.security.HackSettings;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.Firewall;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * Every break-in now under way, one for each player at most. None is saved: unloading or a restart ends it. All of it is
 * play between players of one server.
 */
public final class Hacks {
    public static final Config.Option<Boolean> ENABLED = Config.flag("security.hacking", false, "Players may break into each other's networks with an intrusion kit.");
    private static final Config.Option<Integer> CONNECT_SECONDS = Config.number("security.hackSeconds", 30, 0, 3_600, "Seconds a break-in takes before it connects.");
    private static final Config.Option<Integer> TIER_SECONDS = Config.number("security.hackSecondsPerFirewallTier", 30, 0, 3_600, "Extra seconds a break-in takes for each firewall tier of the network.");
    private static final Config.Option<Integer> TAKE_SECONDS = Config.number("security.takeSeconds", 10, 1, 3_600, "Seconds between two stacks taken from one network.");
    public static final Config.Option<Integer> SLOW_SECONDS = Config.number("security.slowSeconds", 60, 1, 3_600, "Seconds a slowdown lasts.");
    private static final Config.Option<Integer> SLOW_WAIT_SECONDS = Config.number("security.slowWaitSeconds", 600, 0, 86_400, "Seconds after a slowdown before the same network can be slowed again.");
    private static final Config.Option<Double> SLOW_FACTOR = Config.number("security.slowFactor", 0.5, 0.05, 1.0, "The share of its speed a slowed network keeps.");
    private static final Config.Option<Boolean> DEFENDER_ONLINE = Config.flag("security.onlyWhileOwnerOnline", true, "A network can be broken into only while its owner or a member of their team is online.");
    private static final Config.Option<Integer> RANGE = Config.number("security.hackRange", 32, 4, 256, "Blocks a player may be from the kit or access point before the break-in ends.");

    /** A device a break-in from afar works through that says itself how far it reaches. Others reach the configured range. */
    public interface Antenna { boolean reaches(EntityPlayerMP player); }

    private static final class Session {
        final UUID hacker;
        /** The kit, or null for a break-in from afar through {@link #remote}. */
        final @Nullable IntrusionKit kit;
        final @Nullable NetDevice remote;
        final WorldServer level;
        final BlockPos pos;
        /** A device of the target network, kept for the log and the wait once the link is gone. */
        long anchor;
        Hack hack;
        @Nullable Network slowed;

        Session(EntityPlayerMP hacker, @Nullable IntrusionKit kit, @Nullable NetDevice remote, BlockPos pos, long anchor, Hack hack) {
            this.hacker = hacker.getUniqueID(); this.kit = kit; this.remote = remote; this.level = hacker.getServerWorld(); this.pos = pos; this.anchor = anchor; this.hack = hack;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** The earliest tick something may be taken from a network again, so that several kits are no faster than one. */
    private static final Map<Long, Long> NEXT_TAKE = new HashMap<>();

    private Hacks() {}

    static void register() {
        Hooks.SERVER_TICK.add(Hacks::tick);
        Hooks.PLAYER_LEFT.add(player -> {
            Session s = SESSIONS.remove(player.getUniqueID());
            if (s != null && !s.hack.ended()) stop(player.world.getMinecraftServer(), s);
        });
    }

    static void clear() {
        SESSIONS.clear();
        NEXT_TAKE.clear();
    }

    private static HackSettings settings() {
        return new HackSettings(ENABLED.get(), CONNECT_SECONDS.get(), TIER_SECONDS.get(), TAKE_SECONDS.get(), SLOW_SECONDS.get(), SLOW_WAIT_SECONDS.get(), SLOW_FACTOR.get(), DEFENDER_ONLINE.get());
    }

    /** The break-in of this player, under way or last ended, or null. */
    public static @Nullable Hack state(EntityPlayerMP player) {
        Session s = SESSIONS.get(player.getUniqueID());
        return s == null ? null : s.hack;
    }

    /** What the screen of a break-in belongs to. It changes when the player starts another. */
    static @Nullable Object session(EntityPlayerMP player) { return SESSIONS.get(player.getUniqueID()); }

    // ------------------------------------------------------------------ starting
    /**
     * Starts a break-in from afar through a device of the target network, such as a Wi-Fi access point, and opens its screen.
     * Calling it again while it runs only opens the screen. It ends when the player is further from the device than it
     * reaches, or than the configured range for a device that is no {@link Antenna}.
     *
     * @return the translation key of why it cannot start, or null
     */
    public static @Nullable String startRemote(EntityPlayerMP player, NetDevice device) {
        Session known = SESSIONS.get(player.getUniqueID());
        if (known != null && !known.hack.ended() && known.remote == device) { HackMenu.open(player); return null; }
        String problem = refusal(player, device);
        if (problem != null) return problem;
        if (player.world != device.level() || far(player, device, device.pos())) return "siliconics.hack.too_far";
        begin(player, null, device, device, device.pos());
        return null;
    }

    /** A click on a kit by the player who placed it: the screen while it runs, or another try once it has ended. */
    static @Nullable String resume(EntityPlayerMP player, IntrusionKit kit) {
        Session known = SESSIONS.get(player.getUniqueID());
        if (known != null && !known.hack.ended() && known.kit == kit) { HackMenu.open(player); return null; }
        Strand strand = dataStrand(kit.cable, kit.cable.strand(kit.run));
        if (strand == null) return "siliconics.hack.no_cable";
        NetDevice target = plugged(Networks.of(player.world.getMinecraftServer()), strand.run());
        String problem = refusal(player, target);
        if (problem != null) return problem;
        kit.run = strand.run();
        begin(player, kit, null, target, kit.cable.getPos());
        return null;
    }

    /** Clips a new kit on a cable block and starts. Nothing is placed when it cannot start. */
    static @Nullable String plant(EntityPlayerMP player, CableEntity cable, CableEntity.@Nullable Target pointed, EnumFacing face) {
        if (!ENABLED.get()) return "siliconics.hack.off";
        Strand strand = dataStrand(cable, pointed == null ? null : pointed.strand());
        if (strand == null) return "siliconics.hack.no_cable";
        if (!Players.mayInteract(player, player.world, cable.getPos())) return "siliconics.lay.protected";
        Networks n = Networks.of(player.world.getMinecraftServer());
        NetDevice target = plugged(n, strand.run());
        String problem = refusal(player, target);
        if (problem != null) return problem;
        Side side = free(cable, Side.ALL[face.ordinal()]) ? Side.ALL[face.ordinal()] : null;
        for (Side s : Side.ALL) if (side == null && free(cable, s)) side = s;
        if (side == null) return "siliconics.lay.side_taken";
        IntrusionKit kit = new IntrusionKit(cable, side);
        kit.hacker = player.getUniqueID();
        kit.run = strand.run();
        cable.put(kit);
        n.attach(cable);
        cable.lookChanged();
        begin(player, kit, null, target, cable.getPos());
        return null;
    }

    private static boolean free(CableEntity cable, Side side) {
        return cable.part(side) == null && cable.strands().stream().noneMatch(s -> s.passes(side) || s.plugs(side));
    }

    private static @Nullable Strand dataStrand(CableEntity cable, @Nullable Strand preferred) {
        if (preferred != null && preferred.type().carriesData()) return preferred;
        return cable.strands().stream().filter(s -> s.type().carriesData()).findFirst().orElse(null);
    }

    /** A loaded, running device on a run. */
    private static @Nullable NetDevice plugged(Networks n, int run) {
        RunInfo info = n.run(run);
        if (info == null) return null;
        for (RunInfo.Plug plug : info.plugs()) {
            NetDevice d = n.device(plug.device());
            if (d != null && d.network() != null) return d;
        }
        return null;
    }

    private static @Nullable String refusal(EntityPlayerMP player, @Nullable NetDevice target) {
        if (!ENABLED.get()) return "siliconics.hack.off";
        if (target == null || target.network() == null) return "siliconics.hack.no_network";
        MinecraftServer server = player.world.getMinecraftServer();
        UUID owner = Networks.of(server).access(target.id()).owner();
        if (Access.NOBODY.equals(owner)) return "siliconics.hack.no_owner";
        if (Defence.defends(server, owner, player)) return "siliconics.hack.own";
        if (DEFENDER_ONLINE.get() && Defence.online(server, owner).isEmpty()) return "siliconics.hack.offline";
        return null;
    }

    private static void begin(EntityPlayerMP player, @Nullable IntrusionKit kit, @Nullable NetDevice remote, NetDevice target, BlockPos pos) {
        MinecraftServer server = player.world.getMinecraftServer();
        Session old = SESSIONS.get(player.getUniqueID());
        if (old != null && !old.hack.ended()) stop(server, old);
        int tier = target.network().all(Firewall.class).stream().mapToInt(Firewall::firewallTier).sum();
        // The refusal above has already settled that it may start.
        Hack hack = Hack.start(Hack.Goal.VIEW, tier, Servers.overworld(server).getTotalWorldTime(), true, 0, settings()).orElseThrow();
        Session s = new Session(player, kit, remote, pos, target.id(), hack);
        SESSIONS.put(player.getUniqueID(), s);
        alert(server, s, "security.alert_start");
        log(server, s, Text.of("security.log.hack_start", player.getName()));
        HackMenu.open(player);
    }

    // ------------------------------------------------------------------ running
    private static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) return;
        Networks n = Networks.of(server);
        long now = Servers.overworld(server).getTotalWorldTime();
        HackSettings settings = settings();
        for (Session s : SESSIONS.values()) {
            if (s.hack.ended()) continue;
            NetDevice target = target(n, s);
            EntityPlayerMP hacker = Servers.player(server.getPlayerList(), s.hacker);
            boolean linked = target != null && hacker != null && hacker.world == s.level && !far(hacker, s.remote, s.pos);
            // Without a target the break-in ends anyway, and there is no owner to ask about.
            boolean defended = target == null || !Defence.online(server, n.access(target.id()).owner()).isEmpty();
            if (target != null) s.anchor = target.id();
            Hack next = s.hack.update(now, linked, defended, settings);
            boolean connected = s.hack.phase() == Hack.Phase.CONNECTING && next.phase() == Hack.Phase.ACTIVE;
            s.hack = next;
            if (connected) {
                alert(server, s, "security.alert_success");
                log(server, s, Text.of("security.log.hack_success", Defence.name(server, s.hacker)));
            }
            if (next.ended()) stop(server, s);
            // A rebuilt network has lost its throttle, so it is set on every tick.
            else if (next.goal() == Hack.Goal.SLOW) slow(s, target.network(), next.speedFactor(settings));
        }
    }

    /** A device of the network the break-in is linked to, or null once the kit, the cable or the loading is gone. */
    private static @Nullable NetDevice target(Networks n, Session s) {
        if (s.kit == null) return n.device(s.anchor) == s.remote && s.remote.network() != null ? s.remote : null;
        CableEntity cable = s.kit.cable;
        if (cable.isInvalid() || cable.part(s.kit.side) != s.kit || cable.strand(s.kit.run) == null) return null;
        return plugged(n, s.kit.run);
    }

    private static boolean far(EntityPlayerMP player, @Nullable NetDevice through, BlockPos pos) {
        if (through instanceof Antenna antenna) return !antenna.reaches(player);
        return Entities.position(player).distanceTo(Positions.atCenterOf(pos)) > RANGE.get();
    }

    private static void stop(MinecraftServer server, Session s) {
        HackSettings settings = settings();
        if (!s.hack.ended()) s.hack = new Hack(s.hack.goal(), Hack.Phase.ENDED, s.hack.activeAt(), s.hack.nextTake(), Servers.overworld(server).getTotalWorldTime());
        slow(s, null, 1);
        // A slowdown cut short starts its wait from now.
        long ready = s.hack.readyAgainAt(settings);
        if (ready > 0) SecurityData.of(server).slowReady(Networks.of(server), s.anchor, ready);
        log(server, s, Text.of("security.log.hack_end", Defence.name(server, s.hacker)));
    }

    private static void slow(Session s, @Nullable Network network, double factor) {
        if (s.slowed != null && s.slowed != network) s.slowed.throttle(1);
        if (network != null) network.throttle(factor);
        s.slowed = network;
    }

    private static void alert(MinecraftServer server, Session s, String key) {
        Component message = Text.of(key, s.pos.getX(), s.pos.getY(), s.pos.getZ());
        for (EntityPlayerMP p : Defence.online(server, Networks.of(server).access(s.anchor).owner())) {
            Players.sendSystemMessage(p, message);
            Sounds.tell(p, Sounds.ALERT);
        }
    }

    private static void log(MinecraftServer server, Session s, Component line) {
        SecurityData.of(server).record(Networks.of(server), s.anchor, line, s.pos);
    }

    // ------------------------------------------------------------------ results
    /** What the network holds, in a stable order. Empty unless the break-in lets the player look. */
    static List<Map.Entry<ResKey, Long>> stored(EntityPlayerMP player) {
        Session s = SESSIONS.get(player.getUniqueID());
        if (s == null || !s.hack.canView()) return List.of();
        NetDevice target = target(Networks.of(player.world.getMinecraftServer()), s);
        if (target == null) return List.of();
        List<Map.Entry<ResKey, Long>> out = new ArrayList<>();
        target.network().index().each((key, amount) -> out.add(Map.entry(key, amount)));
        out.sort(Map.Entry.comparingByKey());
        return out;
    }

    /** Ticks until this player may take a stack. */
    static long takeWait(EntityPlayerMP player) {
        Session s = SESSIONS.get(player.getUniqueID());
        if (s == null) return 0;
        NetDevice target = target(Networks.of(player.world.getMinecraftServer()), s);
        long ready = Math.max(s.hack.nextTake(), target == null ? 0 : NEXT_TAKE.getOrDefault(target.network().id, 0L));
        return Math.max(0, ready - Servers.overworld(player.world.getMinecraftServer()).getTotalWorldTime());
    }

    /** Ticks until the network this player is in may be slowed. */
    static long slowWait(EntityPlayerMP player) {
        Session s = SESSIONS.get(player.getUniqueID());
        if (s == null || s.hack.goal() == Hack.Goal.SLOW) return 0;
        MinecraftServer server = player.world.getMinecraftServer();
        return Math.max(0, SecurityData.of(server).slowReadyAt(Networks.of(server), s.anchor) - Servers.overworld(server).getTotalWorldTime());
    }

    /** Chooses what a connected break-in does. A slowdown, once chosen, runs to its end. */
    static void choose(EntityPlayerMP player, Hack.Goal goal) {
        Session s = SESSIONS.get(player.getUniqueID());
        if (s == null || s.hack.phase() != Hack.Phase.ACTIVE || s.hack.goal() == Hack.Goal.SLOW) return;
        if (goal != Hack.Goal.SLOW) {
            s.hack = new Hack(goal, Hack.Phase.ACTIVE, s.hack.activeAt(), s.hack.nextTake(), 0);
            return;
        }
        MinecraftServer server = player.world.getMinecraftServer();
        Networks n = Networks.of(server);
        NetDevice target = target(n, s);
        if (target == null) return;
        long now = Servers.overworld(server).getTotalWorldTime();
        SecurityData data = SecurityData.of(server);
        if (now < data.slowReadyAt(n, target.id())) { Players.displayClientMessage(player, Text.of("hack.wait"), true); return; }
        HackSettings settings = settings();
        // The minute runs from the moment of choosing.
        s.hack = new Hack(goal, Hack.Phase.ACTIVE, now, s.hack.nextTake(), 0);
        data.slowReady(n, target.id(), s.hack.readyAgainAt(settings));
        slow(s, target.network(), s.hack.speedFactor(settings));
        log(server, s, Text.of("security.log.slow", player.getName()));
    }

    /** Moves up to one stack from the network to the player, no more often than the settings allow. */
    static void take(EntityPlayerMP player, ResKey key) {
        Session s = SESSIONS.get(player.getUniqueID());
        if (s == null || key.kind() != ResKey.Kind.ITEM) return;
        MinecraftServer server = player.world.getMinecraftServer();
        NetDevice target = target(Networks.of(server), s);
        if (target == null) return;
        Network network = target.network();
        long now = Servers.overworld(server).getTotalWorldTime();
        HackSettings settings = settings();
        var after = s.hack.take(now, settings);
        if (after.isEmpty() || now < NEXT_TAKE.getOrDefault(network.id, 0L)) return;
        Keys keys = Keys.in(Entities.registryAccess(player));
        ItemStack one = keys.stack(key, 1);
        if (one.isEmpty()) return;
        long amount = Math.min(one.getMaxStackSize(), room(player, one));
        if (amount <= 0) { Players.displayClientMessage(player, Text.of("hack.full"), true); return; }
        long got = network.extract(null, 0, key, amount, true);
        if (got <= 0) return;
        ItemStack out = keys.stack(key, (int) got);
        Component name = Stacks.getHoverName(out);
        Players.giveBack(player.inventory, out);
        s.hack = after.get();
        NEXT_TAKE.put(network.id, now + settings.takeIntervalSeconds() * 20L);
        log(server, s, Text.of("security.log.take", player.getName(), got, name));
    }

    /** How many of this stack fit in the player's inventory. */
    private static long room(EntityPlayerMP player, ItemStack of) {
        long room = 0;
        for (ItemStack slot : player.inventory.mainInventory) {
            if (slot.isEmpty()) room += of.getMaxStackSize();
            else if (Stacks.isSameItemSameComponents(slot, of)) room += slot.getMaxStackSize() - slot.getCount();
        }
        return room;
    }
}

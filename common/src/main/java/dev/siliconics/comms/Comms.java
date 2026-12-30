package dev.siliconics.comms;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.automation.Crontab;
import dev.siliconics.comms.CommsData.News;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.OsDrives;
import dev.siliconics.core.comms.Level;
import dev.siliconics.core.comms.Limiter;
import dev.siliconics.core.comms.Mail;
import dev.siliconics.core.comms.Mailbox;
import dev.siliconics.core.comms.Refusal;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.os.OsDisks;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.StringUtil;
import dev.siliconics.network.Networks;
import dev.siliconics.security.Defence;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/**
 * Mail and signals between computers. Everything is checked here, on the server, whoever asks: a job, a player at a screen, or
 * a signal that has waited.
 */
public final class Comms {
    public enum Mode { EVERYONE, OPERATORS, OFF }

    public static final Config.Option<Mode> MODE = Config.choice("comms.mode", Mode.EVERYONE, "Who may send messages between computers. OPERATORS lets only them and their computers send, and everyone can still read. OFF hides the Comms program and stops all messages, and keeps mail and contacts.");
    static final Config.Option<Boolean> BETWEEN_OWNERS = Config.flag("comms.signalsBetweenOwners", true, "Whether a computer may start jobs on a computer of another player. That player still has to allow it.");
    public static final Config.Option<Integer> LENGTH = Config.number("comms.mailLength", 256, 1, 2_000, "Most characters in one mail.");
    static final Config.Option<Integer> INBOX = Config.number("comms.inboxSize", 100, 1, 1_000, "Mails each computer keeps.");
    static final Config.Option<Integer> SENDS = Config.number("comms.sendsPerMinute", 60, 0, 100_000, "Messages one computer may send in a minute.");
    static final Config.Option<Integer> OWNER_SENDS = Config.number("comms.sendsPerMinuteOwner", 240, 0, 100_000, "Messages all computers of one owner may send in a minute.");
    public static final Config.Option<Boolean> LOG = Config.flag("comms.log", false, "Whether the server writes every message to logs/siliconics-comms.log. The Comms program tells players when it does.");

    /** Ticks between two chat lines about new mail at the same computer. */
    private static final int QUIET = 1_200;

    private static Limiter<Long> computers = new Limiter<>();
    private static Limiter<UUID> owners = new Limiter<>();

    private Comms() {}

    public static void register() {
        CommsMap.register();
        CommsCommands.register();
        Hooks.SERVER_TICK.add(server -> { if (server.getTickCounter() % 20 == 0) tellNews(server); });
        Hooks.PLAYER_JOINED.add(Comms::joined);
        Hooks.SERVER_STOPPING.add(server -> {
            computers = new Limiter<>();
            owners = new Limiter<>();
        });
    }

    /** The reason in the words of the player, as the end of a translation key. */
    public static String key(Refusal why) { return "comms.refused." + why.name().toLowerCase(Locale.ROOT); }

    // ------------------------------------------------------------------ sending
    /** Mail that a player typed. Returns why not, or null when it is in the other inbox. */
    public static @Nullable Refusal mail(Computer from, EntityPlayerMP writer, String to, String text) { return mail(from, 0, writer.getUniqueID(), writer.getName(), to, text); }
    /** Mail from a job, counted from 1. It comes from whoever placed the computer. */
    public static @Nullable Refusal mail(Computer from, int job, String to, String text) {
        UUID owner = owner(from.networks(), from.id());
        return mail(from, job, owner, Access.NOBODY.equals(owner) ? "" : Defence.name(from.level().getMinecraftServer(), owner), to, text);
    }

    private static @Nullable Refusal mail(Computer from, int job, UUID sender, String name, String to, String text) {
        Networks n = from.networks();
        Found found = find(from, sender, to, false);
        if (found.why != null) return found.why;
        String clean = clean(text, LENGTH.get());
        Mail mail = new Mail(0, sender, name, from.customName(), from.address(), job, from.tasks().clock(), clean, false);
        if (!found.disk.mail().add(mail, owner(n, found.disk.host()), INBOX.get())) return Refusal.INBOX_FULL;
        OsDrives.of(n.server()).setDirty();
        CommsData.of(n.server()).news.computeIfAbsent(found.disk.id(), k -> new News()).count++;
        log(from, name, found.disk, clean);
        return null;
    }

    /** Starts the jobs of another computer that wait for a word, or leaves it there until they can run. */
    public static @Nullable Refusal signal(Computer from, String to, String word) {
        Networks n = from.networks();
        UUID sender = owner(n, from.id());
        Found found = find(from, sender, to, true);
        if (found.why != null) return found.why;
        boolean heard = false;
        for (int i = 0; i < OsDisk.JOBS; i++) {
            if (!word.equals(found.disk.word(i))) continue;
            found.disk.mail().signal(i, word, sender);
            heard = true;
        }
        if (!heard) return Refusal.NO_LISTENER;
        OsDrives.of(n.server()).setDirty();
        if (n.device(found.disk.host()) instanceof Computer c) c.wake(1);
        log(from, Access.NOBODY.equals(sender) ? "" : Defence.name(n.server(), sender), found.disk, "signal " + word);
        return null;
    }

    private record Found(@Nullable Refusal why, @Nullable OsDisk disk) {}

    /** The computer that a message goes to, or why it does not. */
    private static Found find(Computer from, UUID sender, String to, boolean signal) {
        Networks n = from.networks();
        MinecraftServer server = n.server();
        Refusal why = may(server, sender);
        if (why == null && (!computers.take(from.id(), SENDS.get(), n.now()) || !owners.take(sender, OWNER_SENDS.get(), n.now()))) why = Refusal.TOO_FAST;
        if (why != null) return new Found(why, null);
        OsDisk own = from.os();
        if (own == null) return new Found(Refusal.IS_OFF, null);
        String address = own.mail().address(to);
        if (address == null) return new Found(Refusal.NO_CONTACT, null);
        OsDisk disk = OsDrives.of(server).disks().at(address);
        if (disk == null) return new Found(Refusal.NO_COMPUTER, null);
        return new Found(open(n, from, disk, sender, signal), disk);
    }
    /** Why this player gets nothing through from one computer to another, or null. */
    private static @Nullable Refusal open(Networks n, Computer from, OsDisk disk, UUID sender, boolean signal) {
        if (disk.host() == 0 || n.entry(disk.host()) == null) return Refusal.IS_OFF;
        Refusal way = disk.host() == from.id() ? null : CommsMap.route(n, from.id(), disk.host());
        if (way != null) return way;
        if (!CommsMap.on(n, disk.host())) return Refusal.IS_OFF;
        return accepts(n, disk, sender, signal) ? null : Refusal.NOT_ACCEPTED;
    }

    /**
     * A computer to choose from.
     *
     * @param name what its owner calls it, or empty
     * @param here whether it is on the same network, and not beyond a link to another base
     */
    public record Near(String name, String address, boolean here) {}
    /** How many of them a screen gets. */
    private static final int LISTED = 200;
    /** The computers this player can write to from here. One that takes no mail from them is left out, so that it stays unknown to them. */
    public static List<Near> near(Computer from, UUID reader) {
        Networks n = from.networks();
        if (from.network() == null || may(n.server(), reader) != null) return List.of();
        Set<Long> members = from.network().members();
        return OsDrives.of(n.server()).disks().all().stream().filter(d -> d.host() != from.id() && open(n, from, d, reader, false) == null)
                .map(d -> new Near(n.entry(d.host()).name(), OsDisks.address(d.number()), members.contains(d.host())))
                .sorted(Comparator.comparing((Near c) -> !c.here).thenComparing(c -> c.name.isEmpty()).thenComparing(Near::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Near::address))
                .limit(LISTED).toList();
    }

    /** Formatting codes are taken out, because they would work wherever the text is shown. */
    static String clean(String text, int most) {
        String out = StringUtil.filterText(text, true).strip();
        if (out.length() <= most) return out;
        // Not between the two halves of one character.
        return out.substring(0, Character.isHighSurrogate(out.charAt(most - 1)) ? most - 1 : most);
    }

    // ------------------------------------------------------------------ who may
    /** Who placed a computer. The rights of its network may belong to somebody else. */
    public static UUID owner(Networks n, long computer) {
        Networks.Entry e = n.entry(computer);
        return e == null ? Access.NOBODY : e.owner();
    }
    public static boolean operator(MinecraftServer server, UUID player) {
        return !Access.NOBODY.equals(player) && Servers.isOp(server.getPlayerList(), new GameProfile(player, Defence.name(server, player)));
    }

    /** Why this player and their computers may not send at all now, or null. */
    public static @Nullable Refusal may(MinecraftServer server, UUID sender) {
        if (MODE.get() == Mode.OFF) return Refusal.COMMS_OFF;
        CommsData data = CommsData.of(server);
        Long until = data.muted.get(sender);
        if (until != null) {
            if (System.currentTimeMillis() < until) return Refusal.MUTED;
            data.muted.remove(sender);
            data.setDirty();
        }
        return MODE.get() == Mode.OPERATORS && !operator(server, sender) ? Refusal.OPERATORS_ONLY : null;
    }
    /** Counts something a player asks for among what they send. False if that is too much. */
    public static boolean take(Networks n, UUID player) { return owners.take(player, OWNER_SENDS.get(), n.now()); }

    /** Whether a computer lets this player through. */
    private static boolean accepts(Networks n, OsDisk disk, UUID sender, boolean signal) {
        Mailbox box = disk.mail();
        if (box.blocked().containsKey(sender)) return false;
        // A computer that nobody placed is nobody's friend.
        boolean known = !Access.NOBODY.equals(sender), own = known && sender.equals(owner(n, disk.host()));
        if (signal && !own && !BETWEEN_OWNERS.get()) return false;
        Level level = signal ? box.signalLevel() : box.mailLevel();
        boolean user = level == Level.USERS && known && List.of(Right.values()).stream().anyMatch(r -> n.allows(sender, disk.host(), r));
        return level.allows(own, user, level == Level.ADMIN && operator(n.server(), sender));
    }

    /**
     * Whether a signal that has waited may start its job after all. Blocking or muting somebody also stops what they sent
     * before.
     */
    public static boolean stillAccepted(Networks n, OsDisk disk, Mailbox.Waiting signal) {
        return signal.from().stream().anyMatch(sender -> may(n.server(), sender) == null && accepts(n, disk, sender, true));
    }

    // ------------------------------------------------------------------ telling the owner
    private static void tellNews(MinecraftServer server) {
        CommsData data = CommsData.of(server);
        if (data.news.isEmpty()) return;
        Networks n = Networks.of(server);
        OsDisks disks = OsDrives.of(server).disks();
        data.news.entrySet().removeIf(e -> {
            News news = e.getValue();
            if (n.now() < news.next) return false;
            if (news.count == 0) return true;
            OsDisk disk = disks.disk(e.getKey());
            EntityPlayerMP owner = disk == null ? null : Servers.player(server.getPlayerList(), owner(n, disk.host()));
            // Who is away hears of it at login.
            if (owner == null) return true;
            Players.sendSystemMessage(owner, Text.of(news.count == 1 ? "comms.new" : "comms.news", news.count, name(n, disk)));
            news.count = 0;
            news.next = n.now() + QUIET;
            return false;
        });
    }
    /** How many new mails the owner of a computer will be told of next. */
    public static int untold(MinecraftServer server, OsDisk disk) {
        News news = CommsData.of(server).news.get(disk.id());
        return news == null ? 0 : news.count;
    }
    /** A computer as its owner knows it. */
    private static Component name(Networks n, OsDisk disk) {
        Networks.Entry e = n.entry(disk.host());
        String address = OsDisks.address(disk.number());
        return e == null || e.name().isEmpty() ? Component.literal(address) : Text.of("comms.at", e.name(), address);
    }

    private static void joined(EntityPlayerMP player) {
        MinecraftServer server = player.world.getMinecraftServer();
        if (MODE.get() == Mode.OFF) return;
        Networks n = Networks.of(server);
        int unread = 0;
        for (OsDisk d : OsDrives.of(server).disks().all()) if (d.host() != 0 && player.getUniqueID().equals(owner(n, d.host()))) unread += d.mail().unread();
        if (unread > 0) Players.sendSystemMessage(player, Text.of(unread == 1 ? "comms.unread" : "comms.unreads", unread));
    }

    /** Puts a message from the server in every inbox. It needs no way there, and nobody can block it. */
    public static void announce(MinecraftServer server, String text) {
        CommsData data = CommsData.of(server);
        data.announce(Crontab.clock(Servers.overworld(server)), clean(text, LENGTH.get()));
        List<Long> kept = data.announcements().stream().map(CommsData.Announcement::id).toList();
        Networks n = Networks.of(server);
        Set<UUID> told = new HashSet<>();
        for (OsDisk d : OsDrives.of(server).disks().all()) {
            d.mail().keepOnly(kept);
            if (d.host() != 0) told.add(owner(n, d.host()));
        }
        OsDrives.of(server).setDirty();
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) if (told.contains(p.getUniqueID())) Players.sendSystemMessage(p, Text.of("comms.announced"));
    }

    // ------------------------------------------------------------------ the log
    private static boolean logFailed;
    private static void log(Computer from, String sender, OsDisk to, String text) {
        if (!LOG.get()) return;
        MinecraftServer server = from.level().getMinecraftServer();
        String line = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS) + " " + (sender.isEmpty() ? "nobody" : sender) + " at " + from.address() + " to "
                + OsDisks.address(to.number()) + ": " + text.replace('\n', ' ') + "\n";
        try {
            Path file = Servers.getServerDirectory(server).resolve("logs").resolve("siliconics-comms.log");
            Files.createDirectories(file.getParent());
            Files.writeString(file, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            logFailed = false;
        } catch (IOException e) {
            if (!logFailed) Siliconics.LOG.error("Could not write the log of messages", e);
            logFailed = true;
        }
    }
}

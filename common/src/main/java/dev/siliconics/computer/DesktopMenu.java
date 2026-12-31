package dev.siliconics.computer;

import dev.siliconics.Text;
import dev.siliconics.automation.Crontab;
import dev.siliconics.comms.Comms;
import dev.siliconics.comms.CommsData;
import dev.siliconics.core.comms.Address;
import dev.siliconics.core.comms.Level;
import dev.siliconics.core.comms.Mail;
import dev.siliconics.core.comms.Mailbox;
import dev.siliconics.core.comms.Refusal;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.far.MessageLinks;
import dev.siliconics.gear.Router;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Remote;
import dev.siliconics.security.Defence;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The desktop of a computer that runs from an OS drive. One of its programs is open at a time, and only what that one shows is sent. */
public final class DesktopMenu extends PcMenu {
    public enum App { HOME, JOBS, COMMS, STORAGE, SETTINGS }
    /** What changes the OS drive says which one it means, see {@link #disk}. */
    public static final int OPEN = OWN, WRITE = OWN + 1, RUN = OWN + 2, ERASE = OWN + 3,
            READ = OWN + 4, MAIL = OWN + 5, DELETE = OWN + 6, CONTACT = OWN + 7, BLOCK = OWN + 8, UNBLOCK = OWN + 9, LEVEL = OWN + 10, ANSWER = OWN + 11;
    /** How many entries of the log and how many hosts the screen shows. */
    public static final int LOG = 8, HOSTS = 64;
    /** The most letters of a mail that a client may send. The server cuts it to what the settings allow. */
    public static final int TEXT = 2_000;

    public record Job(String text, Crontab.State state, long next) {}
    /** A drive in the computer. The OS drive has no use for the figures. */
    public record Fitted(int slot, Component name, Drive.State state, double health, long usedKb, long capacityKb, boolean endless) {}

    /** A message in the list. Those of the server have ids below 0, and nobody they are from. */
    public record Letter(long id, String from, long time, boolean read) {}
    /** The message being read. {@code own} if it is from whoever placed this computer, whom it cannot block. */
    public record Reading(Mail mail, boolean own) {}
    /** Another player's wish for a message-only link. {@code mine} if the player at the screen may answer it. */
    public record Ask(int id, String name, String owner, String address, boolean mine) {}
    public record Blocked(UUID id, String name) {}

    /** Server side the program that is open, and client side the one the rest belongs to. */
    public App app = App.HOME;
    /** The tick of the world's clock, for jobs and comms. */
    public long clock;
    /** Jobs. */
    public List<Job> jobs = List.of();
    public List<Crontab.Entry> log = List.of();
    public List<String> hosts = List.of();
    /** Storage. */
    public List<Fitted> drives = List.of();
    /** Comms, newest first. {@link #unread} is also sent for the desktop. */
    public int unread;
    public List<Letter> letters = List.of();
    public List<Ask> asks = List.of();
    public @Nullable Reading reading;
    /** Names and addresses, which the jobs use too. */
    public SortedMap<String, String> contacts = new TreeMap<>();
    /** The computers there is a way to, for comms and the jobs. */
    public List<Comms.Near> near = List.of();
    /** Server side: when they were looked up, which is at most once a second. */
    private long nearAt = -SECOND;
    private static final int SECOND = 20;
    /** What came of the last thing the player asked for, and how many answers there were, so that the same one twice is seen as two. */
    public Component answer = Component.empty();
    public int answers;
    public boolean answeredWell;
    /** Settings: the name given to the computer, the drive in the OS bay, and how many jobs and mails are on it. */
    public String given = "";
    public Component drive = Component.empty();
    public int written, mails;
    public Level mailLevel = Level.EVERYONE, signalLevel = Level.OWNER;
    public List<Blocked> blocked = List.of();
    public boolean operator;
    /** Server side: the message that is open, or 0. */
    private long opened;

    public DesktopMenu(int id, Inventory inventory, @Nullable RegistryFriendlyByteBuf extra) { this(id, inventory, (Computer) null); }
    public DesktopMenu(int id, Inventory inventory, @Nullable Computer computer) { super(Hardware.DESKTOP_MENU.get(), id, inventory, computer); }

    @Override public boolean stillValid(Player player) { return computer == null || Remote.stillValid(player, computer) && allows(Right.VIEW); }

    @Override protected void writeMore(RegistryFriendlyByteBuf buf) {
        OsDisk disk = computer.os();
        if (app == App.COMMS && (Comms.MODE.get() == Comms.Mode.OFF || disk == null)) app = App.HOME;
        buf.writeEnum(app);
        buf.writeVarInt(disk == null ? 0 : disk.mail().unread() + (int) announcements(disk).filter(a -> !disk.mail().heard().contains(a.id())).count());
        switch (app) {
            case HOME -> {}
            case JOBS -> {
                writeJobs(buf);
                writeContacts(buf);
            }
            case COMMS -> {
                buf.writeLong(computer.tasks().clock());
                writeComms(buf, disk);
            }
            case STORAGE -> {
                List<Fitted> all = fitted();
                buf.writeVarInt(all.size());
                for (Fitted f : all) {
                    buf.writeByte(f.slot);
                    ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, f.name);
                    buf.writeEnum(f.state);
                    buf.writeDouble(f.health);
                    buf.writeVarLong(f.usedKb);
                    buf.writeVarLong(f.capacityKb);
                    buf.writeBoolean(f.endless);
                }
            }
            case SETTINGS -> {
                buf.writeUtf(computer.customName());
                ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, computer.getItem(Computer.OS).getHoverName());
                buf.writeVarInt(disk == null ? 0 : disk.written());
                buf.writeVarInt(disk == null ? 0 : disk.mail().mails().size());
                Mailbox box = disk == null ? new Mailbox() : disk.mail();
                buf.writeEnum(box.mailLevel());
                buf.writeEnum(box.signalLevel());
                buf.writeVarInt(box.blocked().size());
                box.blocked().forEach((who, name) -> { buf.writeUUID(who); buf.writeUtf(name); });
                buf.writeBoolean(operator(player));
            }
        }
    }
    private List<Fitted> fitted() {
        List<Fitted> out = new ArrayList<>();
        for (int i = Computer.M2; i < Computer.SLOTS; i++) {
            ItemStack stack = computer.getItem(i);
            Drive d = i == Computer.OS ? null : computer.bay().drive(stack);
            if (stack.isEmpty()) continue;
            out.add(d == null ? new Fitted(i, stack.getHoverName(), Drive.State.HEALTHY, 1, 0, 0, false) : new Fitted(i, stack.getHoverName(), d.state(), Math.round(d.health() * 100) / 100.0, d.usedKb(), d.capacityKb(), d.spec().source() != null));
        }
        return out;
    }
    // ------------------------------------------------------------------ comms
    private static boolean operator(Player player) { return player instanceof ServerPlayer p && p.level().getServer().getPlayerList().isOp(p.nameAndId()); }
    /** The announcements of the server that were not put away here. */
    private Stream<CommsData.Announcement> announcements(OsDisk disk) {
        return Comms.MODE.get() == Comms.Mode.OFF ? Stream.empty() : CommsData.of(computer.networks().server()).announcements().stream().filter(a -> !disk.mail().hidden().contains(a.id()));
    }
    private void writeContacts(RegistryFriendlyByteBuf buf) {
        Map<String, String> all = computer.os() == null ? Map.of() : computer.os().mail().contacts();
        buf.writeVarInt(all.size());
        all.forEach((name, address) -> { buf.writeUtf(name); buf.writeUtf(address); });
        long now = computer.networks().now();
        if (Math.abs(now - nearAt) >= SECOND) {
            nearAt = now;
            near = computer.os() == null ? List.of() : Comms.near(computer, player.getUUID());
        }
        buf.writeVarInt(near.size());
        for (Comms.Near c : near) {
            buf.writeUtf(c.name());
            buf.writeUtf(c.address());
            buf.writeBoolean(c.here());
        }
    }
    private void writeComms(RegistryFriendlyByteBuf buf, OsDisk disk) {
        Networks n = computer.networks();
        Mailbox box = disk.mail();
        List<Letter> all = new ArrayList<>();
        // The sender of a job's mail is the computer, and that of typed mail the player.
        for (Mail m : box.mails()) all.add(new Letter(m.id(), m.job() == 0 ? m.player() : m.computer().isEmpty() ? m.address() : m.computer(), m.time(), m.read()));
        announcements(disk).forEach(a -> all.add(new Letter(-a.id(), "", a.time(), box.heard().contains(a.id()))));
        Collections.reverse(all);
        all.sort(Comparator.comparingLong(Letter::time).reversed());
        buf.writeVarInt(all.size());
        for (Letter l : all) {
            buf.writeVarLong(l.id);
            buf.writeUtf(l.from);
            buf.writeVarLong(l.time);
            buf.writeBoolean(l.read);
        }
        Mail open = opened > 0 ? box.mail(opened) : announcements(disk).filter(a -> a.id() == -opened).findFirst()
                .map(a -> new Mail(-a.id(), Access.NOBODY, "", "", "", 0, a.time(), a.text(), true)).orElse(null);
        buf.writeBoolean(open != null);
        if (open != null) {
            buf.writeVarLong(open.id());
            buf.writeUUID(open.owner());
            for (String s : List.of(open.player(), open.computer(), open.address(), open.text())) buf.writeUtf(s);
            buf.writeVarInt(open.job());
            buf.writeVarLong(open.time());
            buf.writeBoolean(open.owner().equals(Comms.owner(n, computer.id())));
        }
        List<Ask> wishes = MessageLinks.open(computer).stream().map(r -> {
            Networks.Entry from = n.entry(r.from());
            return new Ask(r.id(), from == null ? "" : from.name(), Defence.name(n.server(), r.player()), Router.address(r.from()), n.allows(player, r.to(), Right.REWIRE));
        }).toList();
        buf.writeVarInt(wishes.size());
        for (Ask a : wishes) {
            buf.writeVarInt(a.id);
            for (String s : List.of(a.name, a.owner, a.address)) buf.writeUtf(s);
            buf.writeBoolean(a.mine);
        }
        writeContacts(buf);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, answer);
        buf.writeVarInt(answers);
        buf.writeBoolean(answeredWell);
    }
    private void readContacts(RegistryFriendlyByteBuf buf) {
        SortedMap<String, String> read = new TreeMap<>();
        for (int i = buf.readVarInt(); i > 0; i--) read.put(buf.readUtf(), buf.readUtf());
        contacts = read;
        List<Comms.Near> all = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) all.add(new Comms.Near(buf.readUtf(), buf.readUtf(), buf.readBoolean()));
        near = all;
    }
    private void readComms(RegistryFriendlyByteBuf buf) {
        List<Letter> all = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) all.add(new Letter(buf.readVarLong(), buf.readUtf(), buf.readVarLong(), buf.readBoolean()));
        letters = all;
        reading = null;
        if (buf.readBoolean()) {
            long id = buf.readVarLong();
            UUID owner = buf.readUUID();
            String by = buf.readUtf(), from = buf.readUtf(), at = buf.readUtf(), text = buf.readUtf();
            reading = new Reading(new Mail(id, owner, by, from, at, buf.readVarInt(), buf.readVarLong(), text, true), buf.readBoolean());
        }
        List<Ask> wishes = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) wishes.add(new Ask(buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readBoolean()));
        asks = wishes;
        readContacts(buf);
        answer = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
        answers = buf.readVarInt();
        answeredWell = buf.readBoolean();
    }

    private void writeJobs(RegistryFriendlyByteBuf buf) {
        Crontab tasks = computer.tasks();
        buf.writeLong(tasks.clock());
        for (int i = 0; i < Crontab.JOBS; i++) {
            buf.writeUtf(tasks.text(i), Crontab.LENGTH);
            buf.writeByte(tasks.state(i).ordinal());
            buf.writeLong(tasks.next(i));
        }
        List<Crontab.Entry> all = tasks.log(), last = all.subList(Math.max(0, all.size() - LOG), all.size());
        buf.writeVarInt(last.size());
        for (Crontab.Entry e : last) {
            buf.writeLong(e.time());
            buf.writeByte(e.job());
            buf.writeBoolean(e.bad());
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, e.text());
        }
        List<String> names = tasks.hosts().stream().limit(HOSTS).toList();
        buf.writeVarInt(names.size());
        names.forEach(buf::writeUtf);
    }

    @Override protected void readMore(RegistryFriendlyByteBuf buf) {
        app = buf.readEnum(App.class);
        unread = buf.readVarInt();
        switch (app) {
            case HOME -> {}
            case JOBS -> {
                readJobs(buf);
                readContacts(buf);
            }
            case COMMS -> {
                clock = buf.readLong();
                readComms(buf);
            }
            case STORAGE -> {
                List<Fitted> read = new ArrayList<>();
                for (int i = buf.readVarInt(); i > 0; i--) {
                    read.add(new Fitted(buf.readByte(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readEnum(Drive.State.class), buf.readDouble(), buf.readVarLong(), buf.readVarLong(), buf.readBoolean()));
                }
                drives = read;
            }
            case SETTINGS -> {
                given = buf.readUtf();
                drive = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
                written = buf.readVarInt();
                mails = buf.readVarInt();
                mailLevel = buf.readEnum(Level.class);
                signalLevel = buf.readEnum(Level.class);
                List<Blocked> all = new ArrayList<>();
                for (int i = buf.readVarInt(); i > 0; i--) all.add(new Blocked(buf.readUUID(), buf.readUtf()));
                blocked = all;
                operator = buf.readBoolean();
            }
        }
    }
    private void readJobs(RegistryFriendlyByteBuf buf) {
        clock = buf.readLong();
        List<Job> read = new ArrayList<>();
        for (int i = 0; i < Crontab.JOBS; i++) read.add(new Job(buf.readUtf(Crontab.LENGTH), Crontab.State.values()[buf.readByte()], buf.readLong()));
        jobs = read;
        List<Crontab.Entry> said = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) said.add(new Crontab.Entry(buf.readLong(), buf.readByte(), buf.readBoolean(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));
        log = said;
        List<String> names = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) names.add(buf.readUtf());
        hosts = names;
    }

    private void answer(boolean well, Component words) {
        answeredWell = well;
        answer = words;
        answers++;
    }
    private void saved() { OsDrives.of(computer.networks().server()).setDirty(); }

    /** Whether the server said this. What was read and hidden is saved, so numbers that a client makes up must not get in. */
    private boolean announced(long id) { return announcements(computer.os()).anyMatch(a -> a.id() == id); }

    @Override protected boolean own(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action == OPEN) {
            app = buf.readEnum(App.class);
            return true;
        }
        UUID on = buf.readUUID();
        if (!fitted(on)) return false;
        Mailbox box = computer.os().mail();
        // Whoever may look may read, but only for those who run the computer is it then read.
        if (action == READ) {
            opened = buf.readVarLong();
            if (allows(Right.MANAGE) && (opened > 0 ? box.read(opened) : announced(-opened) && box.heard().add(-opened))) saved();
            return true;
        }
        if (action == ANSWER) {
            int id = buf.readVarInt();
            boolean yes = buf.readBoolean();
            String problem = MessageLinks.answer(player, computer, id, yes);
            answer(problem == null, problem == null ? Text.of(yes ? "comms.ask.accepted" : "comms.ask.declined") : Component.translatable(problem));
            return true;
        }
        if (!allows(Right.MANAGE)) return false;
        switch (action) {
            case MAIL -> {
                Refusal why = Comms.mail(computer, player, buf.readUtf(64).strip().toLowerCase(Locale.ROOT), buf.readUtf(TEXT));
                answer(why == null, Text.of(why == null ? "comms.sent" : Comms.key(why)));
            }
            case DELETE -> {
                long id = buf.readVarLong();
                if (id > 0 ? !box.delete(id) : !announced(-id) || !box.hidden().add(-id)) return false;
                saved();
            }
            case CONTACT -> {
                String name = Task.host(buf.readUtf(32)), address = buf.readUtf(32).strip();
                if (address.isEmpty()) box.contacts().remove(name);
                else if (!Task.contact(name)) { answer(false, Text.of("comms.contact.name")); return true; }
                else if (Address.number(address) < 0) { answer(false, Text.of("comms.contact.address")); return true; }
                else if (box.contacts().size() >= Mailbox.NAMES && !box.contacts().containsKey(name)) { answer(false, Text.of("comms.contact.many", Mailbox.NAMES)); return true; }
                else {
                    box.contacts().put(name, Address.text(Address.number(address)));
                    answer(true, Text.of("comms.contact.saved", name));
                }
                saved();
            }
            case BLOCK -> {
                Mail from = box.mail(buf.readVarLong());
                if (from == null || Access.NOBODY.equals(from.owner()) || from.owner().equals(Comms.owner(computer.networks(), computer.id())) || box.blocked().size() >= Mailbox.NAMES) return false;
                box.blocked().put(from.owner(), from.player());
                saved();
                answer(true, Text.of("comms.blocked", from.player()));
            }
            case UNBLOCK -> {
                if (box.blocked().remove(buf.readUUID()) == null) return false;
                saved();
            }
            case LEVEL -> {
                boolean signals = buf.readBoolean();
                Level to = buf.readEnum(Level.class);
                // Only an operator can shut others out for the server, or open that again.
                if ((to == Level.ADMIN || (signals ? box.signalLevel() : box.mailLevel()) == Level.ADMIN) && !operator(player)) return false;
                if (signals) box.signalLevel(to); else box.mailLevel(to);
                saved();
            }
            case WRITE, RUN -> {
                int job = buf.readVarInt();
                if (job < 0 || job >= Crontab.JOBS) return false;
                if (action == WRITE) computer.tasks().write(job, buf.readUtf(Crontab.LENGTH));
                else computer.tasks().run(job);
            }
            // The drive goes to the player, so not from a screen opened far away.
            case ERASE -> {
                if (!Remote.near(player, computer.host)) return false;
                player.getInventory().placeItemBackInInventory(computer.erase(), Prediction.SERVER_ONLY);
            }
            default -> { return false; }
        }
        return true;
    }
}

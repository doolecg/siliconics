package dev.siliconics.computer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Hooks;
import dev.siliconics.Saves;
import dev.siliconics.core.comms.Level;
import dev.siliconics.core.comms.Mail;
import dev.siliconics.core.comms.Mailbox;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.os.OsDisks;
import dev.siliconics.gear.Router;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.Networks;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

/** Every OS drive of a world, saved with it. The items only carry an id, as storage drives do. */
public final class OsDrives extends Saves.Data {
    private static final Codec<Mail> MAIL = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("id").forGetter(Mail::id), UUIDUtil.CODEC.fieldOf("owner").forGetter(Mail::owner), Codec.STRING.optionalFieldOf("player", "").forGetter(Mail::player),
            Codec.STRING.optionalFieldOf("computer", "").forGetter(Mail::computer), Codec.STRING.optionalFieldOf("address", "").forGetter(Mail::address), Codec.INT.optionalFieldOf("job", 0).forGetter(Mail::job),
            Codec.LONG.optionalFieldOf("time", 0L).forGetter(Mail::time), Codec.STRING.fieldOf("text").forGetter(Mail::text), Codec.BOOL.optionalFieldOf("read", false).forGetter(Mail::read)).apply(i, Mail::new));
    private static final Codec<Mailbox.Waiting> WAITING = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("word").forGetter(Mailbox.Waiting::word),
            UUIDUtil.CODEC.listOf().fieldOf("from").forGetter(Mailbox.Waiting::from)).apply(i, Mailbox.Waiting::new));
    private static final Codec<Map<Integer, Mailbox.Waiting>> SIGNALS = Codec.unboundedMap(GraphCodecs.ID, WAITING).xmap(
            read -> read.entrySet().stream().collect(Collectors.toMap(e -> e.getKey().intValue(), Map.Entry::getValue)),
            all -> all.entrySet().stream().collect(Collectors.toMap(e -> e.getKey().longValue(), Map.Entry::getValue)));
    private static final Codec<List<Long>> IDS = Codec.LONG.listOf();
    private static final Codec<Mailbox> BOX = RecordCodecBuilder.create(i -> i.group(
            Saves.list(MAIL).optionalFieldOf("mails", List.of()).forGetter(Mailbox::mails), Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("contacts", Map.of()).forGetter(Mailbox::contacts),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING).optionalFieldOf("blocked", Map.of()).forGetter(Mailbox::blocked),
            // A level from a newer version is better read as the strictest than as an open door.
            GraphCodecs.names(Level.class, Level.OWNER).optionalFieldOf("mail", Level.EVERYONE).forGetter(Mailbox::mailLevel),
            GraphCodecs.names(Level.class, Level.OWNER).optionalFieldOf("signals", Level.OWNER).forGetter(Mailbox::signalLevel),
            SIGNALS.optionalFieldOf("waiting", Map.of()).forGetter(Mailbox::waiting), IDS.optionalFieldOf("heard", List.of()).forGetter(b -> List.copyOf(b.heard())),
            IDS.optionalFieldOf("hidden", List.of()).forGetter(b -> List.copyOf(b.hidden()))).apply(i, OsDrives::box));
    private static Mailbox box(List<Mail> mails, Map<String, String> contacts, Map<UUID, String> blocked, Level mail, Level signals, Map<Integer, Mailbox.Waiting> waiting, List<Long> heard, List<Long> hidden) {
        Mailbox out = new Mailbox();
        mails.forEach(out::put);
        out.contacts().putAll(contacts);
        out.blocked().putAll(blocked);
        out.mailLevel(mail);
        out.signalLevel(signals);
        out.waiting().putAll(waiting);
        out.heard().addAll(heard);
        out.hidden().addAll(hidden);
        return out;
    }

    private static final Codec<OsDisk> DISK = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(OsDisk::id), Codec.LONG.fieldOf("number").forGetter(OsDisk::number),
            Codec.LONG.optionalFieldOf("host", 0L).forGetter(OsDisk::host),
            Codec.STRING.listOf().optionalFieldOf("jobs", List.of()).forGetter(d -> d.written() == 0 ? List.of() : d.jobs()),
            BOX.optionalFieldOf("comms").forGetter(d -> d.mail().blank() ? Optional.empty() : Optional.of(d.mail()))).apply(i, (id, number, host, jobs, box) -> new OsDisk(id, number, host, jobs, box.orElseGet(Mailbox::new))));
    public static final Codec<OsDrives> CODEC = Saves.list(DISK).fieldOf("disks").codec().xmap(OsDrives::new, d -> List.copyOf(d.disks.all()));
    private static final Saves.File<OsDrives> FILE = Saves.file("os_drives", OsDrives::new, CODEC);

    private final OsDisks disks = new OsDisks();

    private OsDrives() {}
    private OsDrives(List<OsDisk> saved) { saved.forEach(disks::put); }

    // Read before the first computer comes up, so that a file that cannot be read stops the networks in time.
    public static void register() { Hooks.SERVER_STARTED.add(OsDrives::of); }

    public static OsDrives of(MinecraftServer server) { return FILE.of(server); }

    /** Call {@link #setDirty()} after changing one. */
    public OsDisks disks() { return disks; }

    /** The address of a device: that of its OS drive, or else one made from its own id. */
    public static String address(Networks networks, long device) {
        OsDisk disk = of(networks.server()).disks.at(device);
        return disk == null ? Router.address(device) : OsDisks.address(disk.number());
    }
}

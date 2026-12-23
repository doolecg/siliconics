package dev.siliconics.computer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Hooks;
import dev.siliconics.Saves;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.os.OsDisks;
import dev.siliconics.gear.Router;
import dev.siliconics.network.Networks;
import java.util.List;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;

/** Every OS drive of a world, saved with it. The items only carry an id, as storage drives do. */
public final class OsDrives extends Saves.Data {
    private static final Codec<OsDisk> DISK = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(OsDisk::id), Codec.LONG.fieldOf("number").forGetter(OsDisk::number),
            Codec.LONG.optionalFieldOf("host", 0L).forGetter(OsDisk::host),
            Codec.STRING.listOf().optionalFieldOf("jobs", List.of()).forGetter(d -> d.written() == 0 ? List.of() : d.jobs())).apply(i, OsDisk::new));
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

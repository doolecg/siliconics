package dev.siliconics.sound;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.menu.SyncedMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * Every sound of the mod. One-shot sounds are started on the server with {@link #play} and played by each client at the volume
 * its player chose. Loops and the small sounds beside them are started by the client itself, from the blocks that are {@link Audible}.
 */
public final class Sounds {
    /** The volume setting of a player that a sound follows, beside the block slider of the game. */
    public enum Volume { FANS, DRIVES, MACHINES, ALERTS, INTERFACE }

    /**
     * @param range blocks it carries, as in {@code sounds.json}
     * @param delay ticks a client waits before it plays it
     */
    public record Cue(Reg.Entry<SoundEvent> event, Volume volume, int range, int delay) {
        public String name() { return event.id.getPath(); }
    }

    /** What was played, for tests. */
    public record Played(ResourceKey<World> level, BlockPos pos, Cue cue) {}

    private static final List<Cue> ALL = new ArrayList<>();
    /** Told of every one-shot sound the server starts. */
    public static final List<Consumer<Played>> HEARD = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static final Cue FAN_LOOP = cue("fan_loop", Volume.FANS, 8),
            SERVER_LOOP = cue("server_loop", Volume.FANS, 16),
            CLEANROOM_LOOP = cue("cleanroom_loop", Volume.FANS, 16),
            DRIVE_LOOP = cue("drive_loop", Volume.DRIVES, 8),
            CRYOSTAT_LOOP = cue("cryostat_loop", Volume.MACHINES, 16),
            GENERATOR_LOOP = cue("generator_loop", Volume.MACHINES, 8),
            SWITCH_LOOP = cue("switch_loop", Volume.FANS, 8),
            NAS_LOOP = cue("nas_loop", Volume.DRIVES, 8),
            LIBRARY_LOOP = cue("library_loop", Volume.DRIVES, 8),
            CAPACITOR_LOOP = cue("capacitor_loop", Volume.MACHINES, 8),
            LASER_LOOP = cue("laser_loop", Volume.MACHINES, 8),
            SCANNER_LOOP = cue("scanner_loop", Volume.MACHINES, 8),
            REPLICATOR_LOOP = cue("replicator_loop", Volume.MACHINES, 8),
            CONDENSER_LOOP = cue("condenser_loop", Volume.MACHINES, 8),
            FABRICATOR_LOOP = cue("fabricator_loop", Volume.MACHINES, 8),
            READER_LOOP = cue("reader_loop", Volume.MACHINES, 8),
            BENCH_LOOP = cue("bench_loop", Volume.MACHINES, 8),
            LOADER_LOOP = cue("loader_loop", Volume.MACHINES, 16),
            SENSOR_LOOP = cue("sensor_loop", Volume.MACHINES, 16),
            LINK_LOOP = cue("link_loop", Volume.MACHINES, 8),
            ANTENNA_LOOP = cue("antenna_loop", Volume.MACHINES, 8),
            /** A dish that listens for another one. */
            RADIO_LOOP = cue("radio_loop", Volume.MACHINES, 8),
            DRIVE_SEEK = cue("drive_seek", Volume.DRIVES, 8),
            DRIVE_FAIL = cue("drive_fail", Volume.DRIVES, 8),
            DRIVE_SPIN_UP = cue("drive_spin_up", Volume.DRIVES, 8),
            DRIVE_SPIN_DOWN = cue("drive_spin_down", Volume.DRIVES, 8),
            TAPE = cue("tape", Volume.MACHINES, 8),
            LITHOGRAPHY = cue("lithography", Volume.MACHINES, 8),
            POWER_ON = cue("power_on", Volume.MACHINES, 8),
            POWER_OFF = cue("power_off", Volume.MACHINES, 8),
            /** Follows the click of the power switch. */
            BOOT = cue("boot", Volume.MACHINES, 8, 10),
            ALERT = cue("alert", Volume.ALERTS, 16),
            PLUG = cue("plug", Volume.MACHINES, 8),
            UNPLUG = cue("unplug", Volume.MACHINES, 8),
            CRIMP = cue("crimp", Volume.MACHINES, 8),
            TYPE = cue("type", Volume.INTERFACE, 8),
            DOOR = cue("door", Volume.MACHINES, 16),
            DISH = cue("dish", Volume.MACHINES, 16),
            QUANTUM_LINK = cue("quantum_link", Volume.MACHINES, 16),
            DETAIL_DRIVE = cue("detail_drive", Volume.DRIVES, 8),
            DETAIL_RELAY = cue("detail_relay", Volume.FANS, 8),
            DETAIL_COIL = cue("detail_coil", Volume.MACHINES, 8),
            QUANTUM_LOOP = cue("quantum_loop", Volume.MACHINES, 16),
            /** A computer that works hard. */
            COMPUTE_LOOP = cue("compute_loop", Volume.MACHINES, 8),
            /** A quantum computer that calculates. */
            QUBIT_LOOP = cue("qubit_loop", Volume.MACHINES, 16),
            /** Energy going into or out of a store. */
            POWER_LOOP = cue("power_loop", Volume.MACHINES, 8),
            /** A card, module or stick going into or out of its slot. */
            SEAT = cue("seat", Volume.INTERFACE, 8),
            /** An order for crafting was accepted. */
            BEEP = cue("beep", Volume.INTERFACE, 8),
            /** An order was refused, or could not be planned. */
            BOOP = cue("boop", Volume.INTERFACE, 8),
            /** An order is finished. */
            CHIME = cue("chime", Volume.INTERFACE, 8),
            REACTOR_LOOP = cue("reactor_loop", Volume.MACHINES, 16),
            REACTOR_START = cue("reactor_start", Volume.MACHINES, 16),
            REACTOR_STOP = cue("reactor_stop", Volume.MACHINES, 16),
            TUNNEL_LOOP = cue("tunnel_loop", Volume.MACHINES, 16),
            TUNNEL_START = cue("tunnel_start", Volume.MACHINES, 16),
            TUNNEL_STOP = cue("tunnel_stop", Volume.MACHINES, 16);

    /** The load at which a loop keeps the pitch it was made with, for a machine that only works or rests. */
    public static final double AS_MADE = 0.4;

    private static final Config.Option<Double> FANS = volumeOption("fans", "Volume of fans and air filters."),
            DRIVES = volumeOption("drives", "Volume of hard drives."),
            MACHINES = volumeOption("machines", "Volume of machines, switches and plugs."),
            ALERTS = volumeOption("alerts", "Volume of warning beeps."),
            INTERFACE = volumeOption("interface", "Volume of the key clicks in the screens of this mod.");
    public static final Config.Option<Integer> LOOPS = Config.clientCount("sound.loops", 8, 0, 64, "Most different hums that are heard at once. Blocks with the same hum are heard as one, from the nearest of them.");
    /** Set with its key. The speaker in the title bar of a window silences only the block of that window. */
    public static final Config.Option<Boolean> SILENT = Config.clientFlag("sound.silent", false, "Play none of the sounds of this mod.");

    private Sounds() {}

    private static Cue cue(String name, Volume volume, int range) { return cue(name, volume, range, 0); }
    private static Cue cue(String name, Volume volume, int range, int delay) {
        Cue cue = new Cue(Reg.sound(name), volume, range, delay);
        ALL.add(cue);
        return cue;
    }
    private static Config.Option<Double> volumeOption(String name, String comment) { return Config.clientNumber("sound." + name, 1.0, 0, 1, comment); }

    public static List<Cue> all() { return ALL; }
    /** The small sound that a block makes now and then beside this loop, or null. It follows the same volume setting. */
    public static @Nullable Cue detail(Cue loop) {
        if (loop == DRIVE_LOOP) return DETAIL_DRIVE;
        if (loop == FAN_LOOP || loop == SERVER_LOOP) return DETAIL_RELAY;
        return steady(loop) ? DETAIL_COIL : null;
    }
    /** Whether this hum keeps its pitch however hard the block works, as anything that hangs on the mains does. */
    public static boolean steady(Cue loop) { return loop == POWER_LOOP || loop == CAPACITOR_LOOP; }
    public static Cue byName(String name) {
        for (Cue c : ALL) if (c.name().equals(name)) return c;
        return null;
    }
    /** 0 to 1, as the player of this game chose. */
    public static double volume(Volume volume) {
        if (SILENT.get()) return 0;
        return switch (volume) { case FANS -> FANS.get(); case DRIVES -> DRIVES.get(); case MACHINES -> MACHINES.get(); case ALERTS -> ALERTS.get(); case INTERFACE -> INTERFACE.get(); };
    }

    /** Plays a sound at a block for every player near enough to hear it. Does nothing on a client, in an unloaded chunk or at a block that was silenced. */
    public static void play(World level, BlockPos pos, Cue cue) {
        if (!(level instanceof WorldServer server) || !server.isBlockLoaded(pos) || MachineEntity.muted(server, pos)) return;
        BlockPos at = pos.toImmutable();
        Vec3d centre = Positions.atCenterOf(at);
        double reach = cue.range + 4;
        for (EntityPlayer who : server.playerEntities) if (who instanceof EntityPlayerMP p && Entities.position(p).squareDistanceTo(centre) <= reach * reach) send(p, at, cue);
        if (!HEARD.isEmpty()) {
            Played played = new Played(Levels.dimension(server), at, cue);
            HEARD.forEach(h -> h.accept(played));
        }
    }

    /**
     * Plays a sound to one player, where that player stands. For warnings about things that are far away, and for what the open
     * window answers, which is not heard if its block was silenced.
     */
    public static void tell(EntityPlayerMP player, Cue cue) {
        if (cue.volume == Volume.INTERFACE && player.openContainer instanceof SyncedMenu menu && menu.muted()) return;
        send(player, Entities.blockPosition(player), cue);
        Played played = new Played(Levels.dimension(player.world), Entities.blockPosition(player), cue);
        HEARD.forEach(h -> h.accept(played));
    }

    private static void send(EntityPlayerMP player, BlockPos pos, Cue cue) {
        Packets.send(player, "sound", buf -> { buf.writeUtf(cue.name()); buf.writeBlockPos(pos); });
    }

    /**
     * A machine with its own power switch has turned on or off.
     *
     * @param boots whether it beeps as a computer does
     * @param disks whether it holds hard drives, which spin up and down with it
     */
    public static void switched(World level, BlockPos pos, boolean on, boolean boots, boolean disks) {
        play(level, pos, on ? POWER_ON : POWER_OFF);
        if (on && boots) play(level, pos, BOOT);
        if (disks) play(level, pos, on ? DRIVE_SPIN_UP : DRIVE_SPIN_DOWN);
    }

    /** A drive has just broken. */
    public static void driveFailed(World level, BlockPos pos) {
        play(level, pos, DRIVE_FAIL);
        play(level, pos, ALERT);
    }

    /** Registers the sound events and the server side of the drive noises. */
    public static void register() {
        Hooks.SERVER_TICK.add(DriveNoise::tick);
        Hooks.SERVER_STOPPING.add(server -> DriveNoise.forget());
    }
}

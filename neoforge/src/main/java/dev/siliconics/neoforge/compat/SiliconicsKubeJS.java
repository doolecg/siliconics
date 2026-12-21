package dev.siliconics.neoforge.compat;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.KubeEvent;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.siliconics.api.JobInfo;
import dev.siliconics.api.SiliconicsEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Hands the events of the mod's public API to KubeJS server scripts, as {@code SiliconicsEvents.jobStarted(event => ...)} and
 * the like. KubeJS reads this class from {@code kubejs.plugins.txt}, so without KubeJS nothing loads it.
 */
public final class SiliconicsKubeJS implements KubeJSPlugin {
    private static final EventGroup GROUP = EventGroup.of("SiliconicsEvents");
    public static final EventHandler JOB_STARTED = GROUP.server("jobStarted", () -> Job.class);
    public static final EventHandler JOB_FINISHED = GROUP.server("jobFinished", () -> Job.class);
    public static final EventHandler DRIVE_FAILED = GROUP.server("driveFailed", () -> Drive.class);
    public static final EventHandler NETWORK_FAULTED = GROUP.server("networkFaulted", () -> Fault.class);

    /** A craft job that started or finished, on the network of that number. */
    public record Job(long network, JobInfo job) implements KubeEvent {}
    /** A drive that wore out, in the machine at that place. */
    public record Drive(ServerLevel level, BlockPos pos, long network) implements KubeEvent {}
    /** Part of a network that stopped after an error. */
    public record Fault(long network, SiliconicsEvents.Fault fault) implements KubeEvent {}

    @Override public void init() {
        // Each asks first whether a script listens, so that a pack without scripts pays nothing.
        SiliconicsEvents.JOB_STARTED.listen(e -> { if (JOB_STARTED.hasListeners()) JOB_STARTED.post(ScriptType.SERVER, new Job(e.network(), e.job())); });
        SiliconicsEvents.JOB_FINISHED.listen(e -> { if (JOB_FINISHED.hasListeners()) JOB_FINISHED.post(ScriptType.SERVER, new Job(e.network(), e.job())); });
        SiliconicsEvents.DRIVE_FAILED.listen(e -> { if (DRIVE_FAILED.hasListeners()) DRIVE_FAILED.post(ScriptType.SERVER, new Drive(e.level(), e.pos(), e.network())); });
        SiliconicsEvents.NETWORK_FAULTED.listen(e -> { if (NETWORK_FAULTED.hasListeners()) NETWORK_FAULTED.post(ScriptType.SERVER, new Fault(e.network(), e.fault())); });
    }

    @Override public void registerEvents(EventGroupRegistry registry) { registry.register(GROUP); }
}

package dev.siliconics.forge.compat;

import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.event.IEventHandle;
import crafttweaker.util.IEventHandler;
import dev.siliconics.api.Event;
import dev.siliconics.api.JobInfo;
import dev.siliconics.api.SiliconicsEvents;
import java.util.function.Consumer;
import java.util.function.Function;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

/**
 * Hands the events of the mod's public API to CraftTweaker scripts, as {@code mods.siliconics.Events.onJobStarted(function(e) {...});}.
 * CraftTweaker finds this class by its annotation, so without it nothing loads this.
 */
@ZenRegister
@ZenClass("mods.siliconics.Events")
public final class SiliconicsCraftTweaker {
    private SiliconicsCraftTweaker() {}

    private static <F, T> IEventHandle on(Event<F> event, Function<F, T> as, IEventHandler<T> script) {
        Consumer<F> listener = e -> script.handle(as.apply(e));
        event.listen(listener);
        return () -> event.stopListening(listener);
    }
    @ZenMethod public static IEventHandle onJobStarted(IEventHandler<Job> script) { return on(SiliconicsEvents.JOB_STARTED, e -> new Job(e.network(), e.job()), script); }
    @ZenMethod public static IEventHandle onJobFinished(IEventHandler<Job> script) { return on(SiliconicsEvents.JOB_FINISHED, e -> new Job(e.network(), e.job()), script); }
    @ZenMethod public static IEventHandle onDriveFailed(IEventHandler<Drive> script) { return on(SiliconicsEvents.DRIVE_FAILED, Drive::new, script); }
    @ZenMethod public static IEventHandle onNetworkFaulted(IEventHandler<Fault> script) { return on(SiliconicsEvents.NETWORK_FAULTED, Fault::new, script); }

    /** A craft job that started or finished, on the network of that number. */
    @ZenRegister
    @ZenClass("mods.siliconics.Job")
    public static final class Job {
        private final long network;
        private final JobInfo job;
        Job(long network, JobInfo job) { this.network = network; this.job = job; }
        @ZenGetter("network") public long network() { return network; }
        @ZenGetter("id") public long id() { return job.id(); }
        @ZenGetter("resource") public String resource() { return job.resource().id(); }
        @ZenGetter("amount") public long amount() { return job.amount(); }
        @ZenGetter("cancelled") public boolean cancelled() { return job.cancelled(); }
    }
    /** A drive that wore out, in the machine at that place. */
    @ZenRegister
    @ZenClass("mods.siliconics.Drive")
    public static final class Drive {
        private final SiliconicsEvents.DriveFailed e;
        Drive(SiliconicsEvents.DriveFailed e) { this.e = e; }
        @ZenGetter("network") public long network() { return e.network(); }
        @ZenGetter("dimension") public int dimension() { return e.level().provider.getDimension(); }
        @ZenGetter("x") public int x() { return e.pos().getX(); }
        @ZenGetter("y") public int y() { return e.pos().getY(); }
        @ZenGetter("z") public int z() { return e.pos().getZ(); }
    }
    /** Part of a network that stopped after an error. */
    @ZenRegister
    @ZenClass("mods.siliconics.Fault")
    public static final class Fault {
        private final SiliconicsEvents.NetworkFaulted e;
        Fault(SiliconicsEvents.NetworkFaulted e) { this.e = e; }
        @ZenGetter("network") public long network() { return e.network(); }
        @ZenGetter("what") public String what() { return e.fault().name(); }
    }
}

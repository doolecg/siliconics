package dev.siliconics.api;

import dev.siliconics.core.craft.Job;
import dev.siliconics.core.storage.Store;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.terminal.Terminals;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.minecraft.entity.player.EntityPlayer;
import org.jspecify.annotations.Nullable;

/**
 * A network as reached from one of its devices, acting for one player. Get one from {@link SiliconicsApi#find}.
 *
 * <p>It may be kept: it follows the device, not the network, so it goes on working when cables change, and every call
 * checks the player's rights again. While the device is off, unloaded or broken, the network is offline: reads give
 * nothing and moves move nothing.
 *
 * <p>Moves go the way the mod's own cards go: from the device through the cables, limited by link speed and by how
 * many operations each store takes in a tick, and the network's index stays right. A move refused for want of a right
 * moves nothing; ask {@link #may} to tell that from a full or empty network.
 *
 * <p>Server thread only: every method throws {@link IllegalStateException} elsewhere, except where it says otherwise.
 * Stable.
 */
public final class NetworkAccess {
    private final Networks networks;
    private final long device;
    private final @Nullable EntityPlayer player;
    private final @Nullable UUID owner;

    NetworkAccess(Networks networks, long device, EntityPlayer player) {
        this.networks = networks;
        this.device = device;
        this.player = player;
        owner = null;
    }

    NetworkAccess(Networks networks, long device, @Nullable UUID owner) {
        this.networks = networks;
        this.device = device;
        this.owner = owner;
        player = null;
    }

    private @Nullable NetDevice device() {
        SiliconicsApi.serverThread(networks.server());
        return networks.device(device);
    }

    private @Nullable Network network() {
        NetDevice d = device();
        return d == null ? null : d.network();
    }

    /** The network when it is online and the player has this right, else null. */
    private @Nullable Network network(Permission needed) {
        Network n = network();
        return n != null && may(needed) ? n : null;
    }

    /** The player entity this acts for, if opened with a player entity. Any thread. */
    public @Nullable EntityPlayer player() { return player; }

    /** Whether the device is in a running network now. */
    public boolean online() { return network() != null; }

    /** The number of the network now, or 0 while offline. It changes when cables join or split networks; events carry the same number. */
    public long networkId() {
        Network n = network();
        return n == null ? 0 : n.id;
    }

    /** Whether the player has this right on the network now. Rights do not depend on whether it is online. */
    public boolean may(Permission permission) {
        device();
        return player == null ? networks.allows(owner, device, permission.right) : networks.allows(player, device, permission.right);
    }

    /** A device on this network, with its registry-style kind and role. */
    public record Device(long id, String kind, String role) {}

    /** Recent utilisation (0 to 1) of a run connected to the device. */
    public record Link(int id, double load) {}

    /** Online storage capacity and use, in KB, and distinct indexed resources. */
    public record Capacity(long usedKb, long capacityKb, int types) {}

    /** Number of devices. Needs VIEW. */
    public int deviceCount() {
        Network n = network(Permission.VIEW);
        return n == null ? 0 : n.devices().size();
    }

    /** A page of devices. Needs VIEW. */
    public List<Device> devices(int offset, int limit) {
        Network n = network(Permission.VIEW);
        if (n == null) return List.of();
        return n.devices().stream().skip(offset).limit(limit)
                .map(d -> new Device(d.id(), d.kind(), d.role().name().toLowerCase(Locale.ROOT))).toList();
    }

    /** A page of data links attached to the device. Needs VIEW. */
    public List<Link> links(int offset, int limit) {
        Network n = network(Permission.VIEW);
        if (n == null) return List.of();
        return networks.graph().runsOf(device).stream().filter(r -> r.type().carriesData())
                .skip(offset).limit(limit).map(r -> new Link(r.id(), networks.meter().load(r.id(), n.now()))).toList();
    }

    /** Online storage figures. Needs VIEW. */
    public Capacity capacity() {
        Network n = network(Permission.VIEW);
        if (n == null) return new Capacity(0, 0, 0);
        long used = 0, capacity = 0;
        Set<Store> counted = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var m : n.mounts()) {
            if (!m.self() || !m.store().online() || !counted.add(m.store())) continue;
            used += m.store().usedKb();
            capacity += m.store().capacityKb();
        }
        return new Capacity(used, capacity, n.index().types());
    }

    // ------------------------------------------------------------------ storage
    /** Everything the network holds, read from its index without a scan, in no set order. Needs {@link Permission#VIEW}. */
    public List<Stored> stored() {
        Network n = network(Permission.VIEW);
        if (n == null) return List.of();
        List<Stored> out = new ArrayList<>(n.index().types());
        n.index().each((key, amount) -> out.add(new Stored(Resource.of(key), amount)));
        return out;
    }

    /** One page from the existing storage index, filtering by registry ID. Needs VIEW. */
    public List<Stored> storedPage(String filter, int offset, int limit) {
        Network n = network(Permission.VIEW);
        if (n == null) return List.of();
        List<Stored> out = new ArrayList<>();
        n.index().page(key -> key.id().contains(filter), offset, limit, (key, amount) -> out.add(new Stored(Resource.of(key), amount)));
        return out;
    }

    /** How much of a resource the network holds. Needs {@link Permission#VIEW}. */
    public long count(Resource resource) {
        Network n = network(Permission.VIEW);
        return n == null ? 0 : n.count(resource.key());
    }

    /**
     * Puts things into the network's storage. Needs {@link Permission#INSERT}.
     *
     * @param simulate if true nothing changes; a real move in the same tick takes the same amount
     * @return how much was, or would be, taken
     */
    public long insert(Resource resource, long amount, boolean simulate) {
        Network n = network(Permission.INSERT);
        if (n == null || amount <= 0) return 0;
        return n.insert(networks.device(device), 0, resource.key(), amount, !simulate);
    }

    /**
     * Takes things out of the network's storage. Needs {@link Permission#TAKE}. The caller owns what comes out and must
     * put it somewhere, or put it back with {@link #insert}.
     *
     * @param simulate if true nothing changes; a real move in the same tick gives the same amount
     * @return how much was, or would be, given
     */
    public long extract(Resource resource, long amount, boolean simulate) {
        Network n = network(Permission.TAKE);
        if (n == null || amount <= 0) return 0;
        return n.extract(networks.device(device), 0, resource.key(), amount, !simulate);
    }

    // ------------------------------------------------------------------ crafting
    /** What the network has a recipe for. Up to a second old. Needs {@link Permission#VIEW}. */
    public Set<Resource> craftable() {
        Network n = network(Permission.VIEW);
        if (n == null) return Set.of();
        return n.networks.craft().craftable(n).stream().map(Resource::of).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Asks for a plan to make an amount of something, as a terminal does. The amount is cut to the server's limit for one
     * order. Needs {@link Permission#CRAFT}.
     *
     * <p>Planning runs away from the server thread, so the future may complete on another thread. Read the plan there if
     * you like, but call {@link #start} on the server thread.
     *
     * @return a plan, or empty at once if the network is offline or the player may not craft
     */
    public CompletableFuture<Optional<CraftPlan>> plan(Resource resource, long amount) {
        return plan(resource, amount, false);
    }

    /** Plans on the background executor even if the network has a quick quantum planner. */
    public CompletableFuture<Optional<CraftPlan>> planAsync(Resource resource, long amount) {
        return plan(resource, amount, true);
    }

    private CompletableFuture<Optional<CraftPlan>> plan(Resource resource, long amount, boolean background) {
        Network n = network(Permission.CRAFT);
        if (n == null || amount <= 0) return CompletableFuture.completedFuture(Optional.empty());
        return n.networks.craft().plan(n, resource.key(), Math.min(amount, Terminals.MAX_CRAFT.get()), null, background)
                .thenApply(p -> Optional.of(new CraftPlan(p)));
    }

    /**
     * Starts a plan: takes what it uses out of storage and adds the job. Needs {@link Permission#CRAFT}.
     *
     * @return the new job, or empty if the network is offline, the player may not craft, the plan cannot start, or
     *         something it uses has gone since it was made. Nothing changes then.
     */
    public Optional<JobInfo> start(CraftPlan plan) {
        Network n = network(Permission.CRAFT);
        Job job = n == null ? null : n.networks.craft().start(n, plan.plan);
        return job == null ? Optional.empty() : Optional.of(Fire.info(n, job));
    }

    /** The jobs of the network. Needs {@link Permission#VIEW}. */
    public List<JobInfo> jobs() {
        Network n = network(Permission.VIEW);
        if (n == null) return List.of();
        List<JobInfo> out = new ArrayList<>();
        for (Job job : n.jobs().jobs()) out.add(Fire.info(n, job));
        return out;
    }

    /** One job of the network, or empty if it has finished or is not there. Needs {@link Permission#VIEW}. */
    public Optional<JobInfo> job(long id) {
        Network n = network(Permission.VIEW);
        if (n == null) return Optional.empty();
        for (Job job : n.jobs().jobs()) if (Fire.id(job) == id) return Optional.of(Fire.info(n, job));
        return Optional.empty();
    }

    /**
     * Cancels a job, as the jobs screen does: it stops and hands back what it holds, and results still out at machines
     * are passed on as they return. Cancelling a cancelled job gives up on those. Needs {@link Permission#CRAFT}.
     *
     * @return false if there is no such job or the player may not craft
     */
    public boolean cancel(long id) {
        Network n = network(Permission.CRAFT);
        if (n == null) return false;
        for (Job job : List.copyOf(n.jobs().jobs())) {
            if (Fire.id(job) == id) {
                n.networks.craft().cancel(n, job);
                return true;
            }
        }
        return false;
    }

    @Override public String toString() { return "NetworkAccess[device " + device + ", " + (player == null ? owner : player.getName()) + "]"; }
}

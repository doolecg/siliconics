package dev.siliconics.integration;

import dev.siliconics.Siliconics;
import dev.siliconics.api.CraftPlan;
import dev.siliconics.api.JobInfo;
import dev.siliconics.api.NetworkAccess;
import dev.siliconics.api.Permission;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.Ids;
import dev.siliconics.platform.ResourcePort;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;

/** Server-thread operations shared by computer integrations. Results contain only values a script can read. */
public final class ComputerNetwork {
    private static final int PAGE_SIZE = 64, CALLS_PER_TICK = 8, PENDING_PER_COMPUTER = 4;
    private static final Map<MinecraftServer, Budget> BUDGETS = new WeakHashMap<>();
    private static final Comparator<Resource> RESOURCE_ORDER = Comparator.comparing(Resource::id)
            .thenComparing(Resource::kind).thenComparing(Resource::components);

    private static final class Budget {
        int tick;
        long nextRequest = 1;
        final Map<Integer, Integer> calls = new HashMap<>();
        final Map<Integer, Integer> pending = new HashMap<>();
    }

    /** A key in the Siliconics language files. */
    public static final class Refused extends RuntimeException {
        public Refused(String reason) { super("cc." + reason); }
    }

    private final WorldServer level;
    private final TileEntity block;

    public ComputerNetwork(WorldServer level, TileEntity block) {
        this.level = level;
        this.block = block;
    }

    private Budget budget() {
        synchronized (BUDGETS) {
            return BUDGETS.computeIfAbsent(level.getMinecraftServer(), server -> new Budget());
        }
    }

    public void call(int computer) {
        Budget budget = budget();
        int tick = level.getMinecraftServer().getTickCounter();
        if (budget.tick != tick) {
            budget.tick = tick;
            budget.calls.clear();
        }
        if (budget.calls.getOrDefault(computer, 0) >= CALLS_PER_TICK) throw new Refused("rate");
        budget.calls.merge(computer, 1, Integer::sum);
    }

    public Optional<NetworkAccess> find() {
        return SiliconicsApi.findForPlacer(level, block).filter(NetworkAccess::online);
    }

    public NetworkAccess require(Permission permission) {
        NetworkAccess access = find().orElseThrow(() -> new Refused("unavailable"));
        if (!access.may(permission)) throw new Refused("permission");
        return access;
    }

    public Map<String, Object> network() {
        NetworkAccess access = require(Permission.VIEW);
        return Map.of("id", access.networkId(), "devices", access.deviceCount());
    }

    public List<Map<String, Object>> devices(Optional<Integer> page) {
        return require(Permission.VIEW).devices(offset(page), PAGE_SIZE)
                .stream().map(d -> Map.<String, Object>of("id", d.id(), "kind", d.kind(), "role", d.role())).toList();
    }

    public List<Map<String, Object>> links(Optional<Integer> page) {
        return require(Permission.VIEW).links(offset(page), PAGE_SIZE)
                .stream().map(l -> Map.<String, Object>of("id", l.id(), "load", l.load())).toList();
    }

    public Map<String, Object> capacity() {
        NetworkAccess.Capacity capacity = require(Permission.VIEW).capacity();
        return Map.of("usedKb", capacity.usedKb(), "capacityKb", capacity.capacityKb(), "types", capacity.types());
    }

    public List<Map<String, Object>> list(Optional<String> filter, Optional<Integer> page) {
        return require(Permission.VIEW).storedPage(filter.orElse(""), offset(page), PAGE_SIZE)
                .stream().map(s -> resource(s.resource(), s.amount())).toList();
    }

    public List<Map<String, Object>> craftable(Optional<String> filter, Optional<Integer> page) {
        String query = filter.orElse("");
        return require(Permission.VIEW).craftable().stream().filter(r -> r.id().contains(query)).sorted(RESOURCE_ORDER)
                .skip(offset(page)).limit(PAGE_SIZE).map(r -> resource(r, 0)).toList();
    }

    public List<Map<String, Object>> jobs(Optional<Integer> page) {
        return require(Permission.VIEW).jobs().stream().skip(offset(page)).limit(PAGE_SIZE).map(ComputerNetwork::job).toList();
    }

    public long count(String name) { return require(Permission.VIEW).count(parse(name)); }

    public static long transfer(NetworkAccess access, ResourcePort port, Resource resource, long amount, boolean push) {
        ResKey key = new ResKey(ResKey.Kind.valueOf(resource.kind().name()), resource.id(), resource.components());
        if (push) return port.fill(key, amount, (ignored, wanted, commit) -> access.extract(resource, wanted, !commit));
        return port.take(key::equals, amount, (ignored, offered, commit) -> access.insert(resource, offered, !commit));
    }

    public boolean cancel(long id) { return require(Permission.CRAFT).cancel(id); }

    public long request(int computer, String name, int count, boolean start, BiConsumer<String, Object[]> event) {
        NetworkAccess access = require(Permission.CRAFT);
        Resource resource = parse(name);
        if (count <= 0) throw new Refused("count");
        Budget budget = budget();
        if (budget.pending.getOrDefault(computer, 0) >= PENDING_PER_COMPUTER) throw new Refused("pending");
        budget.pending.merge(computer, 1, Integer::sum);
        long request = budget.nextRequest++;
        long network = access.networkId();
        MinecraftServer server = level.getMinecraftServer();
        access.planAsync(resource, count).whenComplete((result, failure) -> server.addScheduledTask(() -> {
            budget.pending.computeIfPresent(computer, (id, pending) -> pending == 1 ? null : pending - 1);
            Optional<NetworkAccess> current = find().filter(n -> n.networkId() == network && n.may(Permission.CRAFT));
            if (current.isEmpty() || failure != null || result.isEmpty()) {
                event.accept("siliconics_job_failed", new Object[]{request, Map.of("reason", "plan_failed")});
            } else if (start) {
                Optional<JobInfo> job = start(current.get(), result.get());
                event.accept("siliconics_plan_ready", new Object[]{request, plan(result.get(), job)});
                if (job.isEmpty()) event.accept("siliconics_job_failed", new Object[]{request, Map.of("reason", "start_failed")});
            } else {
                event.accept("siliconics_plan_ready", new Object[]{request, plan(result.get(), Optional.empty())});
            }
        }));
        return request;
    }

    private static Optional<JobInfo> start(NetworkAccess access, CraftPlan plan) {
        try {
            return access.start(plan);
        } catch (RuntimeException e) {
            Siliconics.LOG.error("Could not start peripheral craft on network {}", access.networkId(), e);
            return Optional.empty();
        }
    }

    private static int offset(Optional<Integer> page) {
        int number = page.orElse(1);
        if (number < 1 || number > Integer.MAX_VALUE / PAGE_SIZE) throw new Refused("page");
        return (number - 1) * PAGE_SIZE;
    }

    /** An unadorned item ID, or fluid: and gas: followed by a registry ID. */
    public static Resource parse(String name) {
        Resource.Kind kind = Resource.Kind.ITEM;
        if (name.startsWith("fluid:") || name.startsWith("gas:")) {
            kind = name.startsWith("fluid:") ? Resource.Kind.FLUID : Resource.Kind.GAS;
            name = name.substring(name.indexOf(':') + 1);
        }
        ResourceLocation id = name.length() <= 256 ? Ids.tryParse(name) : null;
        if (id == null || id.getPath().isEmpty()) throw new Refused("resource");
        return new Resource(kind, id.toString(), "");
    }

    private static Map<String, Object> resource(Resource resource, long count) {
        return Map.of("name", resource.id(), "kind", resource.kind().name().toLowerCase(Locale.ROOT),
                "components", resource.components(), "count", count);
    }

    public static Map<String, Object> job(JobInfo job) {
        return Map.of("id", job.id(), "resource", resource(job.resource(), job.amount()), "progress", job.progress(),
                "status", job.status().name().toLowerCase(Locale.ROOT), "machine", job.machine(), "cancelled", job.cancelled());
    }

    private static Map<String, Object> plan(CraftPlan plan, Optional<JobInfo> job) {
        return Map.of("resource", resource(plan.resource(), plan.amount()), "steps", plan.steps(), "canStart", plan.canStart(),
                "used", amounts(plan.used()), "missing", amounts(plan.missing()),
                "usedTypes", plan.used().size(), "missingTypes", plan.missing().size(), "jobId", job.map(JobInfo::id).orElse(0L));
    }

    private static List<Map<String, Object>> amounts(Map<Resource, Long> entries) {
        return entries.entrySet().stream().limit(PAGE_SIZE).map(e -> resource(e.getKey(), e.getValue())).toList();
    }
}

package dev.siliconics.neoforge.compat;

import com.mojang.authlib.GameProfile;
import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import dev.siliconics.Reg;
import dev.siliconics.api.JobInfo;
import dev.siliconics.api.NetworkAccess;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.api.SiliconicsEvents;
import dev.siliconics.api.Stored;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.Owned;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.jspecify.annotations.Nullable;

/**
 * A CC: Tweaked peripheral on every block of the mod that holds a network device. It reads and runs the network through
 * the mod's public API, with the rights of whoever placed the block. Only reached once CC: Tweaked is known to be loaded.
 */
public final class ComputerCraft {
    private ComputerCraft() {}

    /** Entries of the storage list a call to {@code list} returns at most; a program asks for the next page for more. */
    private static final int PAGE = 256;
    /** Stands in for the player of a block nobody owns, whose network is then open to all. */
    private static final UUID NOBODY = new UUID(0x5349_4C49_434F_4E49L, 0x4353_5F43_4300_0000L);
    /** The computers attached to each peripheral, so that events reach those that watch the network concerned. */
    private static final Set<Network> ATTACHED = new CopyOnWriteArraySet<>();
    private static final AtomicLong REQUESTS = new AtomicLong();

    public static void init(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent e) -> {
            for (var type : Reg.entities()) {
                e.registerBlockEntity(PeripheralCapability.get(), type.get(), (be, side) -> be instanceof DeviceHost && be.getLevel() instanceof ServerLevel ? new Network(be) : null);
            }
        });
        SiliconicsEvents.JOB_STARTED.listen(e -> tell(e.network(), "siliconics_job_started", e.job()));
        SiliconicsEvents.JOB_FINISHED.listen(e -> tell(e.network(), "siliconics_job_done", e.job()));
    }

    private static void tell(long network, String event, JobInfo job) {
        for (Network p : ATTACHED) if (p.networkId() == network) p.queue(event, table(job));
    }

    /** One peripheral of type {@code siliconics_network}. */
    public static final class Network implements IPeripheral {
        private final BlockEntity block;
        private final Set<IComputerAccess> computers = ConcurrentHashMap.newKeySet();

        Network(BlockEntity block) { this.block = block; }

        @Override public String getType() { return "siliconics_network"; }
        @Override public Object getTarget() { return block; }
        @Override public boolean equals(@Nullable IPeripheral other) { return other instanceof Network n && n.block == block; }

        @Override public void attach(IComputerAccess computer) {
            computers.add(computer);
            ATTACHED.add(this);
        }
        @Override public void detach(IComputerAccess computer) {
            computers.remove(computer);
            if (computers.isEmpty()) ATTACHED.remove(this);
        }
        void queue(String event, Object... args) { for (IComputerAccess c : computers) c.queueEvent(event, args); }

        /** The network as the owner of the block reaches it, or empty. Asked again on each call, as rights and cables change. */
        private Optional<NetworkAccess> access() {
            if (block.isRemoved() || !(block.getLevel() instanceof ServerLevel level)) return Optional.empty();
            UUID owner = block instanceof Owned o && o.owner() != null ? o.owner() : NOBODY;
            return SiliconicsApi.find(level, block.getBlockPos(), FakePlayerFactory.get(level, new GameProfile(owner, "[Siliconics]")));
        }
        private NetworkAccess reach() throws LuaException {
            return access().orElseThrow(() -> new LuaException("not on a network that the owner of this block may view"));
        }
        long networkId() { return access().map(NetworkAccess::networkId).orElse(0L); }

        // ------------------------------------------------------------------ network
        @LuaFunction(mainThread = true)
        public final Map<String, Object> getNetwork() throws LuaException {
            NetworkAccess a = reach();
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("online", a.online());
            out.put("id", a.networkId());
            return out;
        }

        // ------------------------------------------------------------------ storage
        /** One page of what the network holds, in a steady order, and the number of pages. Pages count from 1. */
        @LuaFunction(mainThread = true)
        public final MethodResult list(Optional<Integer> page) throws LuaException {
            List<Stored> all = new ArrayList<>(reach().stored());
            all.sort((x, y) -> {
                int byId = x.resource().id().compareTo(y.resource().id());
                return byId != 0 ? byId : x.resource().components().compareTo(y.resource().components());
            });
            int pages = Math.max(1, (all.size() + PAGE - 1) / PAGE), at = page.orElse(1);
            if (at < 1 || at > pages) throw new LuaException("page " + at + " of " + pages);
            List<Map<String, Object>> out = new ArrayList<>();
            for (Stored s : all.subList((at - 1) * PAGE, Math.min(all.size(), at * PAGE))) {
                Map<String, Object> entry = table(s.resource());
                entry.put("count", s.amount());
                out.add(entry);
            }
            return MethodResult.of(out, pages);
        }

        @LuaFunction(mainThread = true)
        public final long count(IArguments args) throws LuaException { return reach().count(resource(args, 0)); }

        // ------------------------------------------------------------------ crafting
        @LuaFunction(mainThread = true)
        public final List<Map<String, Object>> craftable() throws LuaException {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Resource r : reach().craftable()) out.add(table(r));
            return out;
        }

        /**
         * Plans a job and starts it if nothing is missing. Planning runs away from the server thread, so this answers at once
         * with a number, and the event {@code siliconics_craft} follows with that number, the job id or nil, and what was missing.
         */
        @LuaFunction(mainThread = true)
        public final long craft(IArguments args) throws LuaException {
            NetworkAccess a = reach();
            Resource want = resource(args, 0);
            long amount = args.getLong(1);
            if (amount <= 0) throw new LuaException("the amount must be at least 1");
            long request = REQUESTS.incrementAndGet();
            var server = ((ServerLevel) block.getLevel()).getServer();
            a.plan(want, amount).whenComplete((plan, error) -> server.execute(() -> {
                if (error != null || plan.isEmpty()) { queue("siliconics_craft", request, null, Map.of()); return; }
                Map<String, Object> missing = new LinkedHashMap<>();
                plan.get().missing().forEach((r, n) -> missing.put(r.id(), n));
                Long job = plan.get().canStart() ? a.start(plan.get()).map(JobInfo::id).orElse(null) : null;
                queue("siliconics_craft", request, job, missing);
            }));
            return request;
        }

        @LuaFunction(mainThread = true)
        public final List<Map<String, Object>> jobs() throws LuaException {
            List<Map<String, Object>> out = new ArrayList<>();
            for (JobInfo j : reach().jobs()) out.add(table(j));
            return out;
        }

        @LuaFunction(mainThread = true)
        public final boolean cancel(long id) throws LuaException { return reach().cancel(id); }
    }

    /** A name such as {@code minecraft:stone}, and after it an optional kind, {@code item} or {@code fluid}. */
    private static Resource resource(IArguments args, int at) throws LuaException {
        String id = args.getString(at);
        String kind = args.optString(at + 1, "item").toLowerCase(Locale.ROOT);
        return switch (kind) {
            case "item" -> Resource.item(id);
            case "fluid" -> Resource.fluid(id);
            default -> throw new LuaException("the kind is item or fluid, not " + kind);
        };
    }

    private static Map<String, Object> table(Resource r) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", r.id());
        out.put("kind", r.kind().name().toLowerCase(Locale.ROOT));
        if (r.hasComponents()) out.put("components", r.components());
        return out;
    }

    private static Map<String, Object> table(JobInfo j) {
        Map<String, Object> out = table(j.resource());
        out.put("id", j.id());
        out.put("amount", j.amount());
        out.put("progress", j.progress());
        out.put("status", j.status().name().toLowerCase(Locale.ROOT));
        if (!j.machine().isEmpty()) out.put("machine", j.machine());
        out.put("cancelled", j.cancelled());
        return out;
    }
}

package dev.siliconics.neoforge.compat;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.test.ComputerCraftTests;
import dev.siliconics.Text;
import dev.siliconics.api.NetworkAccess;
import dev.siliconics.api.Permission;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.api.SiliconicsEvents;
import dev.siliconics.integration.ComputerNetwork;
import dev.siliconics.integration.ComputerNetwork.Refused;
import dev.siliconics.neoforge.HandlerPort;
import dev.siliconics.platform.ResourcePort;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.locale.Language;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class SiliconicsComputerCraft implements IPeripheral {
    private final BlockEntity block;
    private final ServerLevel level;
    private final ComputerNetwork network;
    private final Set<IComputerAccess> computers = new HashSet<>();
    private final Consumer<SiliconicsEvents.JobFinished> finished = this::finished;
    private final Consumer<SiliconicsEvents.NetworkFaulted> faulted = this::faulted;

    SiliconicsComputerCraft(ServerLevel level, BlockEntity block) {
        this.level = level;
        this.block = block;
        network = new ComputerNetwork(level, block);
    }

    public static void install(IEventBus bus, boolean tests) {
        bus.addListener((RegisterCapabilitiesEvent event) -> {
            for (var type : Reg.entities()) {
                event.registerBlockEntity(PeripheralCapability.get(), type.get(), (block, side) ->
                        block.getLevel() instanceof ServerLevel level && SiliconicsApi.hasNetworkPort(block)
                                ? new SiliconicsComputerCraft(level, block) : null);
            }
        });
        if (tests) ComputerCraftTests.register();
    }

    @Override public String getType() { return "siliconics_network"; }

    @Override public boolean equals(IPeripheral other) {
        return other instanceof SiliconicsComputerCraft cc && block == cc.block;
    }

    @Override public synchronized void attach(IComputerAccess computer) {
        if (computers.add(computer) && computers.size() == 1) {
            SiliconicsEvents.JOB_FINISHED.listen(finished);
            SiliconicsEvents.NETWORK_FAULTED.listen(faulted);
        }
    }

    @Override public synchronized void detach(IComputerAccess computer) {
        if (computers.remove(computer) && computers.isEmpty()) {
            SiliconicsEvents.JOB_FINISHED.stopListening(finished);
            SiliconicsEvents.NETWORK_FAULTED.stopListening(faulted);
        }
    }

    private void finished(SiliconicsEvents.JobFinished event) {
        if (sees(event.network())) broadcast(event.job().cancelled() ? "siliconics_job_failed" : "siliconics_job_done",
                event.job().id(), ComputerNetwork.job(event.job()));
    }

    private void faulted(SiliconicsEvents.NetworkFaulted event) {
        if (sees(event.network())) broadcast("siliconics_job_failed", 0, Map.of("reason", "network_fault"));
    }

    private boolean sees(long id) { return network.find().filter(n -> n.networkId() == id).isPresent(); }

    private synchronized void broadcast(String event, long id, Map<String, Object> details) {
        for (IComputerAccess computer : computers) computer.queueEvent(event, computer.getAttachmentName(), id, details);
    }

    private synchronized void respond(IComputerAccess computer, String event, Object[] args) {
        if (computers.contains(computer)) computer.queueEvent(event, computer.getAttachmentName(), args[0], args[1]);
    }

    private <T> T call(IComputerAccess computer, Supplier<T> action) throws LuaException {
        try {
            network.call(computer.getID());
            return action.get();
        } catch (Refused e) {
            throw new LuaException(Text.of(e.getMessage()).getString());
        }
    }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> getNetwork(IComputerAccess c) throws LuaException { return call(c, network::network); }

    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> listDevices(IComputerAccess c, Optional<Integer> page) throws LuaException {
        return call(c, () -> network.devices(page));
    }

    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> getLinkLoad(IComputerAccess c, Optional<Integer> page) throws LuaException {
        return call(c, () -> network.links(page));
    }

    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> list(IComputerAccess c, Optional<String> filter, Optional<Integer> page) throws LuaException {
        return call(c, () -> network.list(filter, page));
    }

    @LuaFunction(mainThread = true)
    public final long count(IComputerAccess c, String name) throws LuaException { return call(c, () -> network.count(name)); }

    @LuaFunction(mainThread = true)
    public final Map<String, Object> getCapacity(IComputerAccess c) throws LuaException { return call(c, network::capacity); }

    @LuaFunction(mainThread = true)
    public final long pushTo(IComputerAccess c, String target, String name, int count) throws LuaException {
        return call(c, () -> transfer(c, target, name, count, true));
    }

    @LuaFunction(mainThread = true)
    public final long pullFrom(IComputerAccess c, String target, String name, int count) throws LuaException {
        return call(c, () -> transfer(c, target, name, count, false));
    }

    private long transfer(IComputerAccess c, String target, String name, int amount, boolean push) {
        NetworkAccess access = network.require(push ? Permission.TAKE : Permission.INSERT);
        Resource resource = ComputerNetwork.parse(name);
        if (amount <= 0) throw new Refused("count");
        IPeripheral peripheral = c.getAvailablePeripheral(target);
        // This CC release says what a peripheral stands for, not which face of it the computer touches.
        if (peripheral == null || !(peripheral.getTarget() instanceof BlockEntity other) || other.isRemoved()
                || !(other.getLevel() instanceof ServerLevel there) || !there.isLoaded(other.getBlockPos())
                || other.getBlockState().getBlock().builtInRegistryHolder().key().identifier().getNamespace().equals(Siliconics.ID)) {
            throw new Refused("target");
        }
        ResourcePort port = switch (resource.kind()) {
            case ITEM -> {
                var handler = there.getCapability(Capabilities.Item.BLOCK, other.getBlockPos(), other.getBlockState(), other, null);
                yield handler == null ? null : HandlerPort.items(handler, level.registryAccess());
            }
            case FLUID -> {
                var handler = there.getCapability(Capabilities.Fluid.BLOCK, other.getBlockPos(), other.getBlockState(), other, null);
                yield handler == null ? null : HandlerPort.fluids(handler, level.registryAccess());
            }
            case GAS -> null;
        };
        if (port == null) throw new Refused("target");
        return ComputerNetwork.transfer(access, port, resource, amount, push);
    }

    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> craftable(IComputerAccess c, Optional<String> filter, Optional<Integer> page) throws LuaException {
        return call(c, () -> network.craftable(filter, page));
    }

    @LuaFunction(mainThread = true)
    public final long plan(IComputerAccess c, String name, int count) throws LuaException {
        return call(c, () -> network.request(c.getID(), name, count, false, (event, args) -> respond(c, event, args)));
    }

    @LuaFunction(mainThread = true)
    public final long craft(IComputerAccess c, String name, int count) throws LuaException {
        return call(c, () -> network.request(c.getID(), name, count, true, (event, args) -> respond(c, event, args)));
    }

    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> jobs(IComputerAccess c, Optional<Integer> page) throws LuaException {
        return call(c, () -> network.jobs(page));
    }

    @LuaFunction(mainThread = true)
    public final boolean cancel(IComputerAccess c, double id) throws LuaException {
        return call(c, () -> id > 0 && id == (long) id && network.cancel((long) id));
    }

    @LuaFunction(mainThread = true)
    public final String help(IComputerAccess c, Optional<String> method) throws LuaException {
        return call(c, () -> {
            String key = "siliconics.cc.help." + method.orElse("methods");
            if (!Language.getInstance().has(key)) throw new Refused("help");
            return Language.getInstance().getOrDefault(key);
        });
    }
}

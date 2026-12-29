package dev.siliconics.forge.compat;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.api.NetworkAccess;
import dev.siliconics.api.Permission;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.api.SiliconicsEvents;
import dev.siliconics.forge.Far;
import dev.siliconics.forge.HandlerPort;
import dev.siliconics.integration.ComputerNetwork;
import dev.siliconics.integration.ComputerNetwork.Refused;
import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.platform.ResourcePort;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/** A network as a peripheral. Nothing may touch this class unless CC: Tweaked is loaded. */
public final class SiliconicsComputerCraft implements IPeripheral {
    private final TileEntity block;
    private final ComputerNetwork network;
    private final Set<IComputerAccess> computers = new HashSet<>();
    private final Consumer<SiliconicsEvents.JobFinished> finished = this::finished;
    private final Consumer<SiliconicsEvents.NetworkFaulted> faulted = this::faulted;

    private SiliconicsComputerCraft(WorldServer level, TileEntity block) {
        this.block = block;
        network = new ComputerNetwork(level, block);
    }

    public static void install() {
        ComputerCraftAPI.registerPeripheralProvider((world, pos, side) -> world instanceof WorldServer level && level.getTileEntity(pos) instanceof BaseBlockEntity block && SiliconicsApi.hasNetworkPort(block)
                ? new SiliconicsComputerCraft(level, block) : null);
    }

    @Override public String getType() { return "siliconics_network"; }
    @Override public Object getTarget() { return block; }
    @Override public boolean equals(@Nullable IPeripheral other) { return other instanceof SiliconicsComputerCraft cc && block == cc.block; }

    // ------------------------------------------------------------------ events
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
        if (sees(event.network())) broadcast(event.job().cancelled() ? "siliconics_job_failed" : "siliconics_job_done", event.job().id(), ComputerNetwork.job(event.job()));
    }
    private void faulted(SiliconicsEvents.NetworkFaulted event) {
        if (sees(event.network())) broadcast("siliconics_job_failed", 0, Map.of("reason", "network_fault"));
    }
    private boolean sees(long id) { return network.find().filter(n -> n.networkId() == id).isPresent(); }
    private synchronized void broadcast(String event, long id, Map<String, Object> details) {
        for (IComputerAccess computer : computers) computer.queueEvent(event, new Object[] {computer.getAttachmentName(), id, lua(details)});
    }
    private synchronized void respond(IComputerAccess computer, String event, Object[] args) {
        if (computers.contains(computer)) computer.queueEvent(event, new Object[] {computer.getAttachmentName(), lua(args[0]), lua(args[1])});
    }

    // ------------------------------------------------------------------ calls
    private interface Call { @Nullable Object run(SiliconicsComputerCraft on, IComputerAccess c, Args a) throws LuaException; }
    private record Method(String name, Call call) {}
    /** Also the order in which CC: Tweaked numbers them. */
    private static final List<Method> METHODS = List.of(
            new Method("getNetwork", (on, c, a) -> on.network.network()),
            new Method("listDevices", (on, c, a) -> on.network.devices(a.page(0))),
            new Method("getLinkLoad", (on, c, a) -> on.network.links(a.page(0))),
            new Method("list", (on, c, a) -> on.network.list(a.word(0), a.page(1))),
            new Method("count", (on, c, a) -> on.network.count(a.text(0))),
            new Method("getCapacity", (on, c, a) -> on.network.capacity()),
            new Method("pushTo", (on, c, a) -> on.transfer(c, a.text(0), a.text(1), a.whole(2), true)),
            new Method("pullFrom", (on, c, a) -> on.transfer(c, a.text(0), a.text(1), a.whole(2), false)),
            new Method("craftable", (on, c, a) -> on.network.craftable(a.word(0), a.page(1))),
            new Method("plan", (on, c, a) -> on.request(c, a, false)),
            new Method("craft", (on, c, a) -> on.request(c, a, true)),
            new Method("jobs", (on, c, a) -> on.network.jobs(a.page(0))),
            new Method("cancel", (on, c, a) -> a.number(0) > 0 && a.number(0) == (long) a.number(0) && on.network.cancel((long) a.number(0))),
            new Method("help", (on, c, a) -> {
                String key = "siliconics.cc.help." + a.word(0).orElse("methods"), words = Component.translatable(key).getString();
                if (words.equals(key)) throw new Refused("help");
                return words;
            }));

    /** What a program passed. Every number of Lua is a double. */
    private record Args(Object[] all) {
        private @Nullable Object at(int i) { return i < all.length ? all[i] : null; }
        private static LuaException wrong(int i, String wanted) { return new LuaException("bad argument #" + (i + 1) + " (expected " + wanted + ")"); }
        String text(int i) throws LuaException { if (at(i) instanceof String s) return s; throw wrong(i, "string"); }
        double number(int i) throws LuaException { if (at(i) instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue(); throw wrong(i, "number"); }
        int whole(int i) throws LuaException { return (int) number(i); }
        Optional<String> word(int i) throws LuaException { return at(i) == null ? Optional.empty() : Optional.of(text(i)); }
        Optional<Integer> page(int i) throws LuaException { return at(i) == null ? Optional.empty() : Optional.of(whole(i)); }
    }

    @Override public String[] getMethodNames() { return METHODS.stream().map(Method::name).toArray(String[]::new); }
    /** Programs run on threads of their own, and the network may only be touched on that of the server. */
    @Override public @Nullable Object[] callMethod(IComputerAccess computer, ILuaContext context, int method, Object[] args) throws LuaException, InterruptedException {
        return context.executeMainThreadTask(() -> {
            try {
                network.call(computer.getID());
                return new Object[] {lua(METHODS.get(method).call.run(this, computer, new Args(args)))};
            } catch (Refused e) {
                throw new LuaException(Text.of(e.getMessage()).getString());
            }
        });
    }
    /** CC: Tweaked passes maps on as tables, and nothing else that holds several things. */
    private static @Nullable Object lua(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> out = new HashMap<>();
            map.forEach((key, one) -> out.put(key, lua(one)));
            return out;
        }
        if (!(value instanceof Collection<?> list)) return value;
        Map<Object, Object> out = new HashMap<>();
        int i = 0;
        for (Object one : list) out.put(++i, lua(one));
        return out;
    }

    private long request(IComputerAccess c, Args a, boolean start) throws LuaException { return network.request(c.getID(), a.text(0), a.whole(1), start, (event, args) -> respond(c, event, args)); }

    private long transfer(IComputerAccess c, String target, String name, int amount, boolean push) {
        NetworkAccess access = network.require(push ? Permission.TAKE : Permission.INSERT);
        Resource resource = ComputerNetwork.parse(name);
        if (amount <= 0) throw new Refused("count");
        IPeripheral peripheral = c.getAvailablePeripheral(target);
        TileEntity place = peripheral != null && peripheral.getTarget() instanceof TileEntity t && t.hasWorld() && !t.isInvalid() ? t : null;
        if (place == null || !place.getWorld().isBlockLoaded(place.getPos()) || BuiltInRegistries.BLOCK.getKey(place.getBlockType()).getNamespace().equals(Siliconics.ID)) throw new Refused("target");
        ResourcePort port = switch (resource.kind()) {
            case ITEM -> {
                IItemHandler handler = Far.items(place, null);
                yield handler == null ? null : HandlerPort.items(handler, RegistryAccess.GAME, stack -> Block.spawnAsEntity(place.getWorld(), place.getPos(), stack));
            }
            case FLUID -> {
                IFluidHandler handler = Far.fluids(place, null);
                yield handler == null ? null : HandlerPort.fluids(handler, RegistryAccess.GAME);
            }
            case GAS -> null;
        };
        if (port == null) throw new Refused("target");
        return ComputerNetwork.transfer(access, port, resource, amount, push);
    }
}

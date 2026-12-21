package dev.siliconics.test;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.lua.ObjectArguments;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import dev.siliconics.api.NetworkAccess;
import dev.siliconics.api.Resource;
import dev.siliconics.api.SiliconicsApi;
import dev.siliconics.computer.Computer;
import dev.siliconics.neoforge.compat.ComputerCraft;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;

/** The CC: Tweaked peripheral, called as a computer would call it. Registered only with CC: Tweaked present. */
public final class ComputerCraftTests {
    private static final BlockPos A = new BlockPos(5, 1, 10);

    private ComputerCraftTests() {}

    public static void register() { SharedGameTests.add("peripheralReadsNetwork", 40, ComputerCraftTests::peripheralReadsNetwork); }

    private static void peripheralReadsNetwork(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(A, "ssd");
        h.runAfterDelay(5, () -> {
            IPeripheral found = h.getLevel().getCapability(PeripheralCapability.get(), c.pos(), Direction.UP);
            b.check(found instanceof ComputerCraft.Network, "the computer offers no peripheral: " + found);
            ComputerCraft.Network p = (ComputerCraft.Network) found;
            b.check(p.getType().equals("siliconics_network"), "the peripheral is a " + p.getType());
            NetworkAccess net = SiliconicsApi.find(h.getLevel(), c.pos(), b.player).orElseThrow();
            Resource stone = Resource.item("minecraft:stone");
            b.same(net.insert(stone, 7, false), 7, "stone put in");
            try {
                Map<String, Object> network = p.getNetwork();
                b.check(Boolean.TRUE.equals(network.get("online")) && Long.valueOf(net.networkId()).equals(network.get("id")), "the network reads as " + network);
                b.same(p.count(new ObjectArguments("minecraft:stone")), 7, "stone counted");
                b.same(p.count(new ObjectArguments("minecraft:stone", "fluid")), 0, "stone counted as a fluid");
                MethodResult listed = p.list(Optional.empty());
                Object[] result = listed.getResult();
                b.check(result != null && result.length == 2 && Integer.valueOf(1).equals(result[1]), "the list has pages " + (result == null ? null : List.of(result)));
                @SuppressWarnings("unchecked") List<Map<String, Object>> entries = (List<Map<String, Object>>) result[0];
                b.check(entries.stream().anyMatch(e -> "minecraft:stone".equals(e.get("name")) && Long.valueOf(7).equals(e.get("count"))), "the list lacks the stone: " + entries);
                b.check(p.jobs().isEmpty(), "jobs on an idle network: " + p.jobs());
                boolean refused = false;
                try {
                    p.list(Optional.of(2));
                } catch (LuaException e) {
                    refused = true;
                }
                b.check(refused, "a page past the end was given");
            } catch (LuaException e) {
                throw new IllegalStateException(e);
            }
            h.succeed();
        });
    }
}

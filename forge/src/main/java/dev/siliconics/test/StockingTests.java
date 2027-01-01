package dev.siliconics.test;

import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.client.model.machine.MachineRenderState;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIContainer;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.cable.Places;
import dev.siliconics.core.security.Right;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.forge.compat.gregtech.StockTestAccess;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The stocking bus and hatch, most of them in a large chemical reactor that burns sulphur: a dust and 2,000 mB of oxygen make 1,000 mB of sulphur dioxide. */
public final class StockingTests {
    private StockingTests() {}

    public static void register() {
        SharedGameTests.add("stockingFeedsAMultiblock", 600, StockingTests::feeds);
        SharedGameTests.add("stockingKeepsSomeBack", 400, StockingTests::keeps);
        SharedGameTests.add("stockingCountsNothingTwice", 400, StockingTests::notTwice);
        SharedGameTests.add("stockingStartsWhenGoodsArrive", 400, StockingTests::arrives);
        SharedGameTests.add("stockingTakesTheCasing", 200, StockingTests::casing);
        SharedGameTests.add("stockingTakesAWireInFrontOnly", 100, StockingTests::wire);
        SharedGameTests.add("stockingNeedsTheRightToTake", 200, StockingTests::rights);
        SharedGameTests.add("stockingSavesAndLoads", 100, StockingTests::saved);
        SharedGameTests.add("stockingBreaksClean", 100, StockingTests::broken);
        SharedGameTests.add("stockingOpensItsWindow", 40, StockingTests::window);
        SharedGameTests.add("stockingHasRecipesAndPage", 20, StockingTests::recipesAndPage);
    }

    private static final String DUST = "gtceu:sulfur_dust";
    private static final ResKey OXYGEN = ResKey.fluid("gtceu:oxygen"), SMOKE = ResKey.fluid("gtceu:sulfur_dioxide");
    private static final BlockPos TOWER = new BlockPos(5, 1, 6), HEAD = new BlockPos(10, 2, 14), SUPPLY = new BlockPos(8, 1, 2);

    /** A reactor that faces north, with a stocking bus on the left of its front and a hatch on the right. */
    private record Reactor(Bench b, Computer computer) {
        Network network() { return b.network(computer); }
        WorkableElectricMultiblockMachine controller() { return (WorkableElectricMultiblockMachine) machine(b.h, HEAD); }
        ItemBusPartMachine bus() { return (ItemBusPartMachine) machine(b.h, HEAD.west()); }
        FluidHatchPartMachine hatch() { return (FluidHatchPartMachine) machine(b.h, HEAD.east()); }
        FluidHatchPartMachine out() { return (FluidHatchPartMachine) machine(b.h, HEAD.above()); }
        long dust() { return network().count(b.key(DUST)); }
        long oxygen() { return network().count(OXYGEN); }
        long smoke() { return out().tank.getFluidInTank(0).getAmount(); }
        void put(long dust, long oxygen) {
            if (dust > 0) b.same(network().insert(null, 0, b.key(DUST), dust, true), dust, "dust stored");
            if (oxygen > 0) b.same(network().insert(null, 0, OXYGEN, oxygen, true), oxygen, "oxygen stored");
        }
        boolean works() { return controller().getRecipeLogic().isWorking(); }
    }

    private static MetaMachine machine(GameTestHelper h, BlockPos at) { return ((IMachineBlockEntity) h.getBlockEntity(at)).getMetaMachine(); }
    private static BlockState block(String id) { return BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(id)).orElseThrow().defaultBlockState(); }
    private static void part(Bench b, String id, BlockPos at) {
        BlockState s = block(id).setValue(BlockStateProperties.FACING, Direction.NORTH);
        b.h.setBlock(at, s);
        s.getBlock().setPlacedBy(b.h.getLevel(), b.h.absolutePos(at), s, b.player, net.minecraft.world.item.ItemStack.EMPTY);
        if (b.h.getLevel().getBlockEntity(b.h.absolutePos(at)) instanceof DeviceHost) b.networks().attach(b.h.getLevel().getBlockEntity(b.h.absolutePos(at)));
    }

    /** @param second the block to the lower left of the controller, or null for a casing */
    private static Reactor reactor(Bench b, String second) {
        Computer c = b.computer(TOWER, "ssd", "ssd");
        b.machine("switch_8", TOWER.east(3), Direction.NORTH);
        b.machine("tower_case", SUPPLY, Direction.NORTH);
        b.fine(b.cable(CableType.POWER, -1, SUPPLY, Direction.UP, TOWER.east(3), Direction.UP));
        for (BlockPos p : BlockPos.betweenClosed(HEAD.offset(-1, -1, 0), HEAD.offset(1, 1, 2))) b.h.setBlock(p.immutable(), block("gtceu:inert_machine_casing"));
        b.h.setBlock(HEAD.south(), block("gtceu:ptfe_pipe_casing"));
        b.h.setBlock(HEAD.south(2), block("gtceu:cupronickel_coil_block"));
        part(b, "siliconics:stocking_bus", HEAD.west());
        part(b, "siliconics:stocking_hatch", HEAD.east());
        part(b, "gtceu:lv_output_hatch", HEAD.above());
        part(b, "gtceu:lv_energy_input_hatch", HEAD.above().east());
        part(b, "gtceu:auto_maintenance_hatch", HEAD.above().west());
        if (second != null) part(b, second, HEAD.below().west());
        part(b, "gtceu:large_chemical_reactor", HEAD);
        b.fine(b.cable(TOWER, Direction.SOUTH, TOWER.east(3), Direction.SOUTH));
        b.fine(b.cable(TOWER.east(3), Direction.NORTH, HEAD.west(), Direction.NORTH));
        b.fine(b.cable(TOWER.east(3), Direction.EAST, HEAD.east(), Direction.NORTH));
        Reactor r = new Reactor(b, c);
        b.h.onEachTick(() -> {
            b.energy(TOWER);
            b.energy(SUPPLY);
            if (MetaMachine.getMachine(b.h.getLevel(), b.h.absolutePos(HEAD.above().east())) instanceof EnergyHatchPartMachine m) {
                NotifiableEnergyContainer energy = m.energyContainer;
                energy.setEnergyStored(energy.getEnergyCapacity());
            }
        });
        b.h.runAfterDelay(4, () -> {
            // GregTech looks for the shape on a thread of its own. This is the same, at once.
            r.controller().getPattern().checkPatternAt(r.controller().getMultiblockState(), false);
            r.controller().onStructureFormed();
            b.check(r.controller().isFormed(), "the reactor is not formed");
            r.bus().getCircuitInventory().setStackInSlot(0, IntCircuitBehaviour.stack(2));
        });
        return r;
    }

    /** Things stay in storage until a recipe starts, and then exactly its inputs go. */
    private static void feeds(GameTestHelper h) {
        Bench b = new Bench(h);
        Reactor r = reactor(b, null);
        h.runAfterDelay(8, () -> {
            r.put(3, 6_500);
            StockTestAccess.want(r.bus(), 5, b.key(DUST));
            b.same(r.dust(), 3, "dust before the oxygen is set");
        });
        h.runAfterDelay(40, () -> {
            b.check(!r.works(), "it runs without oxygen");
            b.same(r.dust(), 3, "dust while nothing runs");
            b.same(r.bus().getInventory().getStackInSlot(5).getCount(), 3, "dust shown");
            StockTestAccess.want(r.hatch(), 0, OXYGEN);
        });
        h.runAfterDelay(45, () -> h.succeedWhen(() -> {
            b.same(r.smoke(), 3_000, "sulphur dioxide");
            b.same(r.dust(), 0, "dust left");
            b.same(r.oxygen(), 500, "oxygen left");
            b.check(!r.works(), "still running");
        }));
    }

    /** What is to stay in storage is neither shown nor taken. */
    private static void keeps(GameTestHelper h) {
        Bench b = new Bench(h);
        Reactor r = reactor(b, null);
        h.runAfterDelay(8, () -> {
            r.put(5, 20_000);
            StockTestAccess.want(r.bus(), 0, b.key(DUST));
            StockTestAccess.keep(r.bus(), 3);
            StockTestAccess.want(r.hatch(), 0, OXYGEN);
        });
        h.runAfterDelay(300, () -> {
            b.same(r.dust(), 3, "dust kept");
            b.same(r.smoke(), 2_000, "sulphur dioxide");
            b.same(r.oxygen(), 16_000, "oxygen left");
            h.succeed();
        });
    }

    /** Two hatches with the same oxygen do not make 2,000 mB out of 1,000. */
    private static void notTwice(GameTestHelper h) {
        Bench b = new Bench(h);
        Reactor r = reactor(b, "siliconics:stocking_hatch");
        b.fine(b.cable(TOWER.east(3), Direction.WEST, HEAD.below().west(), Direction.NORTH));
        FluidHatchPartMachine other = (FluidHatchPartMachine) machine(h, HEAD.below().west());
        h.runAfterDelay(8, () -> {
            r.put(2, 1_000);
            StockTestAccess.want(r.bus(), 0, b.key(DUST));
            StockTestAccess.want(r.hatch(), 0, OXYGEN);
            StockTestAccess.want(other, 3, OXYGEN);
            b.same(shown(r.hatch(), 0) + shown(other, 3), 1_000, "oxygen shown at once");
            // Apart from the reactor the first hatch shows the oxygen too. Back in it, it has not been told yet, and may not give it.
            r.hatch().removedFromController(r.controller());
            StockTestAccess.look(r.hatch());
            b.same(shown(r.hatch(), 0), 1_000, "oxygen shown apart");
            r.hatch().addedToController(r.controller());
            var trial = net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;
            b.same(r.hatch().tank.getStorages()[0].drain(1_000, trial).getAmount() + other.tank.getStorages()[3].drain(1_000, trial).getAmount(), 1_000, "oxygen given");
        });
        h.runAfterDelay(100, () -> {
            b.same(shown(r.hatch(), 0) + shown(other, 3), 1_000, "oxygen shown");
            b.check(!r.works(), "it runs on oxygen counted twice");
            b.same(r.dust(), 2, "dust");
            b.same(r.oxygen(), 1_000, "oxygen");
            r.put(0, 1_000);
        });
        h.runAfterDelay(110, () -> h.succeedWhen(() -> {
            b.same(r.smoke(), 1_000, "sulphur dioxide");
            b.same(r.dust(), 1, "dust left");
            b.same(r.oxygen(), 0, "oxygen left");
        }));
    }

    private static int shown(FluidHatchPartMachine hatch, int slot) { return hatch.tank.getFluidInTank(slot).getAmount(); }

    /** A multiblock that found nothing to do starts by itself once storage has what it needs. */
    private static void arrives(GameTestHelper h) {
        Bench b = new Bench(h);
        Reactor r = reactor(b, null);
        h.runAfterDelay(8, () -> {
            StockTestAccess.want(r.bus(), 0, b.key(DUST));
            StockTestAccess.want(r.hatch(), 0, OXYGEN);
        });
        h.runAfterDelay(160, () -> {
            b.check(!r.works(), "it runs on nothing");
            r.put(1, 2_000);
        });
        h.runAfterDelay(190, () -> b.check(r.works(), "it has not started 30 ticks after the goods came"));
        h.runAfterDelay(200, () -> h.succeedWhen(() -> b.same(r.smoke(), 1_000, "sulphur dioxide")));
    }

    /** In a formed multiblock a part looks like its casing, and the lamp shows the network. */
    private static void casing(GameTestHelper h) {
        Bench b = new Bench(h);
        Reactor r = reactor(b, null);
        h.runAfterDelay(30, () -> {
            b.check(r.bus().isFormed() && r.bus().replacePartModelWhenFormed(), "the bus keeps its own hull");
            BlockState seen = r.controller().getPartAppearance(r.bus(), Direction.NORTH, null, null);
            b.check(seen != null && seen.is(block("gtceu:inert_machine_casing").getBlock()), "the bus looks like " + seen);
            for (MultiblockPartMachine m : new MultiblockPartMachine[] {r.bus(), r.hatch()}) b.check(lamp(m), "the lamp of a connected part is off");
            for (NetDevice d : devices(r)) for (var run : java.util.List.copyOf(b.networks().graph().runsOf(d.id()))) b.networks().cut(run.id(), null, null, false);
        });
        h.runAfterDelay(40, () -> {
            b.check(!lamp(r.bus()) && !lamp(r.hatch()), "the lamp of a part without a cable is on");
            h.succeed();
        });
    }
    private static java.util.List<NetDevice> devices(Reactor r) {
        java.util.List<NetDevice> out = new java.util.ArrayList<>();
        ((DeviceHost) r.bus().getHolder()).devices(out::add);
        ((DeviceHost) r.hatch().getHolder()).devices(out::add);
        return out;
    }
    private static boolean lamp(MultiblockPartMachine m) {
        MachineRenderState s = m.getRenderState();
        return s.getValue(GTMachineModelProperties.IS_ACTIVE);
    }

    /** A wire goes into the socket in the middle of the front, and nowhere else. */
    private static void wire(GameTestHelper h) {
        Bench b = new Bench(h);
        b.computer(TOWER, "ssd");
        BlockPos at = new BlockPos(12, 1, 12);
        part(b, "siliconics:stocking_bus", at);
        h.runAfterDelay(3, () -> {
            b.check(b.cable(TOWER, Direction.SOUTH, at, Direction.WEST) != null, "a side takes a wire");
            b.fine(b.cable(TOWER, Direction.SOUTH, at, Direction.NORTH));
            NetDevice d = ((DeviceHost) h.getBlockEntity(at)).deviceAt(Direction.NORTH, 0.5);
            int run = b.networks().graph().runsOf(d.id()).iterator().next().id();
            double[] end = Places.point(b.networks().runs().stream().filter(i -> i.id() == run).findFirst().orElseThrow().place());
            b.check(end[0] == 8 && end[1] == 8, "the wire ends beside the socket, at " + end[0] + " " + end[1]);
            h.succeed();
        });
    }

    /** Whoever may not take things cannot do it with a bus either. */
    private static void rights(GameTestHelper h) {
        Bench b = new Bench(h);
        Reactor r = reactor(b, null);
        h.runAfterDelay(8, () -> {
            r.put(3, 0);
            StockTestAccess.want(r.bus(), 0, b.key(DUST));
            b.same(r.bus().getInventory().getStackInSlot(0).getCount(), 3, "dust shown");
            java.util.UUID other = java.util.UUID.randomUUID();
            b.networks().setAccess(r.computer().id(), dev.siliconics.core.security.Access.ownedBy(other).withPlayer(b.player.getUUID(), Set.of(Right.VIEW, Right.REWIRE)));
            StockTestAccess.look(r.bus());
            b.same(r.bus().getInventory().getStackInSlot(0).getCount(), 0, "dust shown without the right");
            b.check(StockTestAccess.refused(r.bus()), "the bus does not say why");
            b.same(r.dust(), 3, "dust");
            h.succeed();
        });
    }

    private static void saved(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(12, 1, 12);
        part(b, "siliconics:stocking_bus", at);
        part(b, "siliconics:stocking_hatch", at.east(2));
        h.runAfterDelay(3, () -> {
            MetaMachine bus = machine(h, at), hatch = machine(h, at.east(2));
            StockTestAccess.want(bus, 15, b.key(DUST));
            StockTestAccess.keep(bus, 64);
            StockTestAccess.want(hatch, 2, OXYGEN);
            for (MetaMachine e : new MetaMachine[] {bus, hatch}) {
                CompoundTag tag = e.getHolder().getSelf().saveWithFullMetadata();
                MetaMachine back = ((IMachineBlockEntity) BlockEntity.loadStatic(e.getPos(), e.getBlockState(), tag)).getMetaMachine();
                b.check(StockTestAccess.same(e, back), "a loaded block differs: " + tag);
            }
            b.check(!bus.getHolder().getSelf().saveWithFullMetadata().toString().contains("Items:[{"), "the bus saves items it does not hold");
            h.succeed();
        });
    }

    /** A click with an empty hand opens the window of either part, for whoever may look at the network. */
    private static void window(GameTestHelper h) {
        Bench b = new Bench(h);
        BlockPos at = new BlockPos(12, 1, 12);
        part(b, "siliconics:stocking_bus", at);
        part(b, "siliconics:stocking_hatch", at.east(2));
        b.player.setPos(Vec3.atCenterOf(h.absolutePos(at.north(2))));
        h.runAfterDelay(3, () -> opens(b, at));
        // GregTech opens one window for a player in a tick.
        h.runAfterDelay(5, () -> {
            opens(b, at.east(2));
            h.succeed();
        });
    }
    private static void opens(Bench b, BlockPos at) {
        BlockPos there = b.h.absolutePos(at);
        b.player.gameMode.useItemOn(b.player, b.h.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(there).relative(Direction.NORTH, .5), Direction.NORTH, there, false));
        b.check(b.player.containerMenu instanceof ModularUIContainer, b.h.getBlockState(at) + " opens no window");
        b.player.closeContainer();
    }

    /** Breaking it drops the block and the cable, and leaves storage alone. */
    private static void broken(GameTestHelper h) {
        Bench b = new Bench(h);
        Computer c = b.computer(TOWER, "ssd");
        BlockPos at = new BlockPos(12, 1, 12);
        part(b, "siliconics:stocking_bus", at);
        b.fine(b.cable(TOWER, Direction.SOUTH, at, Direction.NORTH));
        b.check(GTMaterialItems.TOOL_ITEMS.get(GTMaterials.Iron, GTToolType.WRENCH).asStack().isCorrectToolForDrops(h.getBlockState(at)), "a wrench does not take it off");
        h.runAfterDelay(4, () -> {
            b.same(b.network(c).insert(null, 0, b.key(DUST), 5, true), 5, "dust stored");
            StockTestAccess.want(machine(h, at), 0, b.key(DUST));
        });
        h.runAfterDelay(8, () -> {
            b.same(((ItemBusPartMachine) machine(h, at)).getInventory().getStackInSlot(0).getCount(), 5, "dust shown");
            h.getLevel().destroyBlock(h.absolutePos(at), true);
        });
        h.runAfterDelay(12, () -> {
            b.same(b.network(c).count(b.key(DUST)), 5, "dust left");
            b.check(b.networks().graph().runsOf(c.id()).isEmpty(), "the cable is still there");
            h.assertItemEntityCountIs(Bench.stack("siliconics:stocking_bus", 1).getItem(), at, 3, 1);
            h.assertItemEntityNotPresent(Bench.stack(DUST, 1).getItem(), at, 4);
            h.succeed();
        });
    }

    private static void recipesAndPage(GameTestHelper h) {
        Bench b = new Bench(h);
        // GregTech's helper puts blocks in the search tab by itself. Twice in there stops the game. Some other mods read the settings of
        // a client for their tabs, which a server has not, so only ours is filled before the search tab, which gathers from all.
        var shown = new CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess());
        BuiltInRegistries.CREATIVE_MODE_TAB.entrySet().stream().filter(e -> e.getKey().location().getNamespace().equals("siliconics")).forEach(e -> e.getValue().buildContents(shown));
        CreativeModeTabs.searchTab().buildContents(shown);
        for (String id : new String[] {"stocking_bus", "stocking_hatch"}) {
            b.check(CreativeModeTabs.searchTab().contains(new ItemStack(block("siliconics:" + id).getBlock())), id + " is in no creative tab");
            b.check(!new ItemStack(block("siliconics:" + id).getBlock()).getHoverName().getString().contains("siliconics"), id + " has no name");
            b.check(h.getLevel().getServer().getRecipeManager().byKey(new ResourceLocation("siliconics", id)).isPresent(), id + " has no recipe");
            b.check("stocking".equals(GuideIndex.pageFor("siliconics:" + id)), id + " has no page");
        }
        h.succeed();
    }
}

package dev.siliconics.test;

import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.client.model.machine.MachineRenderState;
import com.gregtechceu.gtceu.data.item.GTMaterialItems;
import com.gregtechceu.gtceu.data.material.GTMaterials;
import com.gregtechceu.gtceu.common.item.behavior.IntCircuitBehaviour;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIContainer;
import com.lowdragmc.lowdraglib.syncdata.AccessorOp;
import com.lowdragmc.lowdraglib.syncdata.accessor.ObjectTypedPayloadAccessor;
import com.lowdragmc.lowdraglib.syncdata.managed.ManagedHolder;
import com.lowdragmc.lowdraglib.syncdata.payload.BlockPosPayload;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.MachineSetup;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.cable.Places;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Right;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.neoforge.compat.gregtech.StockTestAccess;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The stocking bus and hatch, most of them in a large chemical reactor that burns sulphur: a dust and 2,000 mB of oxygen make 1,000 mB of sulphur dioxide. */
public final class StockingTests {
    private StockingTests() {}

    public static void register() {
        SpeedTest.MORE.add(StockingTests::many);
        SharedGameTests.add("stockingFeedsAMultiblock", 600, StockingTests::feeds);
        SharedGameTests.add("stockingKeepsSomeBack", 400, StockingTests::keeps);
        SharedGameTests.add("stockingCountsNothingTwice", 400, StockingTests::notTwice);
        SharedGameTests.add("stockingStartsWhenGoodsArrive", 400, StockingTests::arrives);
        SharedGameTests.add("stockingTakesTheCasing", 200, StockingTests::casing);
        SharedGameTests.add("machinesSendTheirOwnLook", 20, StockingTests::ownLook);
        SharedGameTests.add("stockingTakesAWireInFrontOnly", 100, StockingTests::wire);
        SharedGameTests.add("stockingNeedsTheRightToTake", 200, StockingTests::rights);
        SharedGameTests.add("stockingSavesAndLoads", 100, StockingTests::saved);
        SharedGameTests.add("stockingBreaksClean", 100, StockingTests::broken);
        SharedGameTests.add("stockingOpensItsWindow", 40, StockingTests::window);
        SharedGameTests.add("stockingHasRecipesAndPage", 20, StockingTests::recipesAndPage);
        SharedGameTests.add("stockingAutoChoosesKinds", 200, StockingTests::autoChooses);
        SharedGameTests.add("stockingAutoKeepsSomeBack", 100, StockingTests::autoKeeps);
        SharedGameTests.add("stockingAutoSharesKinds", 200, StockingTests::autoShares);
        SharedGameTests.add("stockingAutoNeedsTheRight", 100, StockingTests::autoRight);
        SharedGameTests.add("stockingAutoCostsLittle", 300, StockingTests::autoCost);
        SharedGameTests.add("stockingFromAnotherNetwork", 1_200, h -> fromAnother(h, MachineSetup.Blocking.INGREDIENTS));
        SharedGameTests.add("stockingFromAnotherNetworkWhenEmpty", 1_200, h -> fromAnother(h, MachineSetup.Blocking.EMPTY));
        SharedGameTests.add("stockingThroughAStorageInterface", 1_200, StockingTests::throughInterface);
        SharedGameTests.add("stockingSmallNetworkIsFull", 600, StockingTests::smallIsFull);
        SharedGameTests.add("stockingSmallNetworkIsOff", 600, StockingTests::smallIsOff);
    }

    /** Parts without a multiblock, on a network that holds thousands of kinds: each second one chooses for itself. */
    private static void many(Bench b, List<BlockPos> switches) {
        var level = b.h.getLevel();
        for (int i = 0; i < 24; i++) {
            BlockPos sw = switches.get(i), at = sw.south(3);
            BlockState s = block("siliconics:stocking_" + (i % 4 < 3 ? "bus" : "hatch")).setValue(BlockStateProperties.FACING, Direction.NORTH);
            level.setBlockAndUpdate(at, s);
            s.getBlock().setPlacedBy(level, at, s, b.player, ItemStack.EMPTY);
            b.networks().attach(level.getBlockEntity(at));
            b.fine(Laying.lay(b.player, CableType.CAT6A, 7, new LayState(level.dimension(), List.of(dev.siliconics.practice.Builder.side(sw, Direction.SOUTH), dev.siliconics.practice.Builder.side(at, Direction.NORTH))), true));
            MetaMachine part = ((IMachineBlockEntity) level.getBlockEntity(at)).getMetaMachine();
            if (i % 2 == 0) StockTestAccess.auto(part, true);
            else for (int k = 0; k < 16; k++) StockTestAccess.want(part, k, b.key("minecraft:" + List.of("iron_ingot", "gold_ingot", "stick", "oak_planks", "cobblestone", "coal", "bread", "diamond").get(k % 8)));
        }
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
    private static BlockState block(String id) { return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow().defaultBlockState(); }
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
        shell(b, second);
        b.fine(b.cable(TOWER, Direction.SOUTH, TOWER.east(3), Direction.SOUTH));
        b.fine(b.cable(TOWER.east(3), Direction.NORTH, HEAD.west(), Direction.NORTH));
        b.fine(b.cable(TOWER.east(3), Direction.EAST, HEAD.east(), Direction.NORTH));
        b.h.onEachTick(() -> {
            b.energy(TOWER);
            b.energy(SUPPLY);
        });
        return new Reactor(b, c);
    }
    /** The reactor with power and its circuit, and no cables. */
    private static void shell(Bench b, String second) {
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
        Reactor r = new Reactor(b, null);
        b.h.onEachTick(() -> {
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
            var trial = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;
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

    /** Two machines that change in one tick each send their own look, or a part is sent that of its controller and is not drawn. */
    private static void ownLook(GameTestHelper h) {
        Bench b = new Bench(h);
        var looks = new ObjectTypedPayloadAccessor<>(BlockPos.class, false, BlockPosPayload::new);
        var first = ManagedHolder.of(new BlockPos(1, 1, 1));
        var second = ManagedHolder.of(new BlockPos(2, 2, 2));
        var sent = looks.readManagedField(AccessorOp.SYNCED, first, h.getLevel().registryAccess());
        looks.readManagedField(AccessorOp.SYNCED, second, h.getLevel().registryAccess());
        b.check(first.value().equals(sent.getPayload()), "the first machine sent " + sent.getPayload());
        h.succeed();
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
        return StockTestAccess.active(s);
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
            StockTestAccess.auto(bus, true);
            StockTestAccess.want(hatch, 2, OXYGEN);
            for (MetaMachine e : new MetaMachine[] {bus, hatch}) {
                CompoundTag tag = e.getHolder().getSelf().saveWithFullMetadata(h.getLevel().registryAccess());
                MetaMachine back = ((IMachineBlockEntity) BlockEntity.loadStatic(e.getPos(), e.getBlockState(), tag, h.getLevel().registryAccess())).getMetaMachine();
                b.check(StockTestAccess.same(e, back), "a loaded block differs: " + tag);
            }
            b.check(!bus.getHolder().getSelf().saveWithFullMetadata(h.getLevel().registryAccess()).toString().contains("Items:[{"), "the bus saves items it does not hold");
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
            b.check(h.getLevel().getServer().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("siliconics", id)).isPresent(), id + " has no recipe");
            b.check("stocking".equals(GuideIndex.pageFor("siliconics:" + id)), id + " has no page");
        }
        h.succeed();
    }

    // ------------------------------------------------------------------ Auto
    private static List<ResKey> wanted(MetaMachine part) {
        List<ResKey> out = new ArrayList<>();
        for (int i = 0; i < 16; i++) out.add(StockTestAccess.wanted(part, i));
        return out;
    }
    private static Set<ResKey> kinds(MetaMachine part) {
        Set<ResKey> out = new HashSet<>(wanted(part));
        out.remove(null);
        return out;
    }
    private static ResKey named(Bench b, String name) {
        ItemStack s = Bench.stack("minecraft:paper", 1);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return b.key(s);
    }
    private static void store(Bench b, Network n, ResKey key, long amount) { b.same(n.insert(null, 0, key, amount, true), amount, key + " stored"); }

    /** A bus and a hatch on a switch beside a computer. */
    private record Pair(Computer computer, ItemBusPartMachine bus, FluidHatchPartMachine hatch) {}
    private static Pair pair(Bench b) {
        Computer c = b.computer(TOWER, "ssd", "ssd");
        b.machine("switch_8", TOWER.east(3), Direction.NORTH);
        b.machine("tower_case", SUPPLY, Direction.NORTH);
        BlockPos bus = new BlockPos(12, 1, 12), hatch = bus.east(2);
        part(b, "siliconics:stocking_bus", bus);
        part(b, "siliconics:stocking_hatch", hatch);
        b.fine(b.cable(CableType.POWER, -1, SUPPLY, Direction.UP, TOWER.east(3), Direction.UP));
        b.fine(b.cable(TOWER, Direction.SOUTH, TOWER.east(3), Direction.SOUTH));
        b.fine(b.cable(TOWER.east(3), Direction.NORTH, bus, Direction.NORTH));
        b.fine(b.cable(TOWER.east(3), Direction.EAST, hatch, Direction.NORTH));
        b.h.onEachTick(() -> {
            b.energy(TOWER);
            b.energy(SUPPLY);
        });
        return new Pair(c, (ItemBusPartMachine) machine(b.h, bus), (FluidHatchPartMachine) machine(b.h, hatch));
    }

    /** The largest come first, each keeps its place while it is there, and one that is gone makes room. */
    private static void autoChooses(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        h.runAfterDelay(10, () -> {
            Network n = b.network(p.computer);
            for (int i = 1; i <= 20; i++) store(b, n, named(b, "kind " + i), 10 * i);
            store(b, n, OXYGEN, 3_000);
            b.check(kinds(p.bus).isEmpty(), "it chooses without being told to");
            StockTestAccess.auto(p.bus, true);
            StockTestAccess.auto(p.hatch, true);
            for (int i = 0; i < 16; i++) b.check(named(b, "kind " + (20 - i)).equals(StockTestAccess.wanted(p.bus, i)), "place " + i + " shows " + StockTestAccess.wanted(p.bus, i));
            b.same(p.bus.getInventory().getStackInSlot(0).getCount(), 200, "of the first kind");
            b.check(kinds(p.hatch).equals(Set.of(OXYGEN)), "the hatch shows " + kinds(p.hatch));
            b.same(shown(p.hatch, 0), 3_000, "oxygen shown");
            b.check(!StockTestAccess.byHand(p.bus, b.player), "a click changes a place while it chooses itself");
        });
        h.runAfterDelay(30, () -> {
            Network n = b.network(p.computer);
            // More than any other, but there is no free place.
            store(b, n, named(b, "late"), 1_000);
            store(b, n, SMOKE, 9_000);
        });
        h.runAfterDelay(60, () -> {
            Network n = b.network(p.computer);
            b.check(!kinds(p.bus).contains(named(b, "late")), "a kind lost its place to a larger one");
            b.check(OXYGEN.equals(StockTestAccess.wanted(p.hatch, 0)) && SMOKE.equals(StockTestAccess.wanted(p.hatch, 1)), "the hatch shows " + wanted(p.hatch));
            n.extract(null, 0, named(b, "kind 18"), 180, true);
            n.extract(null, 0, OXYGEN, 3_000, true);
        });
        h.runAfterDelay(90, () -> {
            b.check(named(b, "late").equals(StockTestAccess.wanted(p.bus, 2)), "the free place shows " + StockTestAccess.wanted(p.bus, 2));
            b.check(named(b, "kind 17").equals(StockTestAccess.wanted(p.bus, 3)), "the next place moved");
            b.check(StockTestAccess.wanted(p.hatch, 0) == null && SMOKE.equals(StockTestAccess.wanted(p.hatch, 1)), "the hatch shows " + wanted(p.hatch));
            List<ResKey> before = wanted(p.bus);
            StockTestAccess.auto(p.bus, false);
            b.check(before.equals(wanted(p.bus)), "switching it off changed the kinds");
            b.check(StockTestAccess.byHand(p.bus, b.player), "a click changes nothing after it was switched off");
            StockTestAccess.want(p.bus, 0, null);
            b.check(StockTestAccess.wanted(p.bus, 0) == null, "a place cannot be cleared by hand");
        });
        h.runAfterDelay(120, () -> {
            b.check(StockTestAccess.wanted(p.bus, 0) == null, "it still chooses after it was switched off");
            h.succeed();
        });
    }

    private static void autoKeeps(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        h.runAfterDelay(10, () -> {
            Network n = b.network(p.computer);
            StockTestAccess.auto(p.bus, true);
            StockTestAccess.keep(p.bus, 10);
            store(b, n, named(b, "few"), 10);
            store(b, n, named(b, "many"), 15);
        });
        h.runAfterDelay(40, () -> {
            b.check(kinds(p.bus).equals(Set.of(named(b, "many"))), "it shows " + kinds(p.bus));
            b.same(p.bus.getInventory().getStackInSlot(0).getCount(), 5, "shown of 15 with 10 to keep");
            store(b, b.network(p.computer), named(b, "few"), 1);
        });
        h.runAfterDelay(70, () -> {
            b.check(kinds(p.bus).size() == 2, "a kind that grew past what is kept is not shown");
            h.succeed();
        });
    }

    /** Two of one multiblock show twice as many kinds and none of them twice, and a kind set by hand comes first. */
    private static void autoShares(GameTestHelper h) {
        Bench b = new Bench(h);
        Reactor r = reactor(b, "siliconics:stocking_bus");
        b.fine(b.cable(TOWER.east(3), Direction.WEST, HEAD.below().west(), Direction.NORTH));
        ItemBusPartMachine other = (ItemBusPartMachine) machine(h, HEAD.below().west());
        h.runAfterDelay(10, () -> {
            for (int i = 1; i <= 20; i++) store(b, r.network(), named(b, "kind " + i), 10 * i);
            StockTestAccess.auto(r.bus(), true);
            StockTestAccess.auto(other, true);
            b.same(kinds(r.bus()).size(), 16, "kinds of the first");
            b.same(kinds(other).size(), 4, "kinds of the second");
            store(b, r.network(), named(b, "new"), 5);
        });
        h.runAfterDelay(40, () -> {
            Set<ResKey> all = new HashSet<>(kinds(r.bus()));
            all.addAll(kinds(other));
            b.same(kinds(other).size(), 5, "kinds of the second after a new one came");
            b.same(all.size(), 21, "kinds of both");
            // Each chose for itself while it was apart, so both have the same when they come together.
            r.bus().removedFromController(r.controller());
            StockTestAccess.look(other);
            other.removedFromController(r.controller());
        });
        h.runAfterDelay(60, () -> {
            Set<ResKey> twice = new HashSet<>(kinds(r.bus()));
            twice.retainAll(kinds(other));
            b.check(!twice.isEmpty(), "apart they do not show the same");
            r.bus().addedToController(r.controller());
            other.addedToController(r.controller());
        });
        h.runAfterDelay(90, () -> {
            Set<ResKey> twice = new HashSet<>(kinds(r.bus()));
            twice.retainAll(kinds(other));
            b.check(twice.isEmpty(), "both show " + twice);
            b.same(kinds(r.bus()).size() + kinds(other).size(), 21, "kinds of both after they came together");
            StockTestAccess.auto(other, false);
            StockTestAccess.want(other, 15, null);
            ResKey first = kinds(r.bus()).iterator().next();
            StockTestAccess.want(other, 15, first);
            b.check(kinds(other).contains(first) && !kinds(r.bus()).contains(first), "the kind set by hand gave way");
            b.check(other.getInventory().getStackInSlot(15).getCount() > 0, "the kind set by hand shows nothing");
            h.succeed();
        });
    }

    private static void autoRight(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        h.runAfterDelay(10, () -> {
            java.util.UUID other = java.util.UUID.randomUUID();
            b.networks().setAccess(p.computer.id(), dev.siliconics.core.security.Access.ownedBy(other).withPlayer(b.player.getUUID(), Set.of(Right.VIEW, Right.TAKE)));
            StockTestAccess.press(p.bus, b.player, true);
            b.check(!StockTestAccess.auto(p.bus), "the switch works without the right to manage");
            b.networks().setAccess(p.computer.id(), dev.siliconics.core.security.Access.ownedBy(other).withPlayer(b.player.getUUID(), Set.of(Right.VIEW, Right.TAKE, Right.MANAGE)));
            StockTestAccess.press(p.bus, b.player, true);
            b.check(StockTestAccess.auto(p.bus), "the switch does not work with the right to manage");
            h.succeed();
        });
    }

    /** At rest it is called once in a hundred ticks, as with kinds set by hand. Among thousands of kinds that change it searches only when a place is free. */
    private static void autoCost(GameTestHelper h) {
        Bench b = new Bench(h);
        Pair p = pair(b);
        int[] before = {0};
        h.runAfterDelay(10, () -> {
            Network n = b.network(p.computer);
            for (int i = 0; i < 3_000; i++) store(b, n, named(b, "kind " + i), 1 + i % 7);
            StockTestAccess.auto(p.bus, true);
        });
        h.runAfterDelay(40, () -> before[0] = StockTestAccess.searches(p.bus));
        h.runAfterDelay(140, () -> {
            b.same(StockTestAccess.searches(p.bus), before[0], "searches at rest");
            b.same(kinds(p.bus).size(), 16, "kinds shown");
        });
        for (int t = 141; t < 241; t++) {
            int i = t;
            h.runAfterDelay(t, () -> store(b, b.network(p.computer), named(b, "kind " + i), 1));
        }
        h.runAfterDelay(250, () -> {
            b.same(StockTestAccess.searches(p.bus), before[0], "searches while other kinds change");
            long began = System.nanoTime();
            for (int i = 0; i < 100; i++) StockTestAccess.auto(p.bus, i % 2 == 1);
            com.mojang.logging.LogUtils.getLogger().info("Stocking auto: {} microseconds to switch among 3,000 kinds", (System.nanoTime() - began) / 100_000);
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ from one network into another
    private static final BlockPos MAIN = new BlockPos(8, 1, 5), SMALL = new BlockPos(9, 1, 5), TANK = new BlockPos(13, 1, 8), OUT_OF = new BlockPos(8, 1, 10), INTO = OUT_OF.east();

    private static String join(Bench b, BlockPos from, Direction side, BlockPos at) {
        LayState.Point end = new LayState.Point(b.h.absolutePos(at), Optional.empty(), 0, Optional.of(b.bundle(at).strands().getFirst().run()));
        return Laying.lay(b.player, CableType.CAT5E, -1, new LayState(b.h.getLevel().dimension(), List.of(b.point(from, side), end)));
    }
    /** Straight past the place of the plate, as cables otherwise bend where it suits them. */
    private static void past(Bench b, BlockPos from, BlockPos plate, BlockPos to) {
        List<LayState.Point> way = new ArrayList<>(List.of(b.point(from, Direction.SOUTH)));
        for (int z = -2; z <= 1; z++) way.add(new LayState.Point(b.h.absolutePos(plate.south(z)), Optional.empty(), 0));
        way.add(b.point(to, Direction.NORTH));
        b.fine(Laying.lay(b.player, CableType.CAT5E, -1, new LayState(b.h.getLevel().dimension(), way)));
    }
    private static PortPlate gate(Bench b, BlockPos at, Direction side) {
        b.fine(Laying.place(b.player, b.h.absolutePos(at), side, PartKind.byId("port_plate"), Bench.stack("port_plate", 1), 0));
        return (PortPlate) b.bundle(at).part(dev.siliconics.core.Side.ALL[side.ordinal()]);
    }
    private static MachineSetup setup(Direction side, MachineSetup.Use use, boolean push, MachineSetup.Blocking blocking) {
        return new MachineSetup(Arrays.stream(Direction.values()).map(d -> d == side ? use : MachineSetup.Use.OFF).toList(), push, push ? MachineSetup.Pull.NEVER : MachineSetup.Pull.JOBS, blocking);
    }

    /** A main network that sends recipes through two plates, face to face, into a small one that feeds the reactor. */
    private record Two(Bench b, Reactor reactor, Computer main, Computer small) {
        Network from() { return b.network(main); }
        Network into() {
            List<NetDevice> found = new ArrayList<>();
            ((DeviceHost) reactor.bus().getHolder()).devices(found::add);
            return b.network(found.getFirst());
        }
        void order(int runs) {
            store(b, from(), b.key(DUST), runs);
            store(b, from(), OXYGEN, 2_000L * runs);
            CardsTests.start(b, from(), SMOKE, 1_000L * runs);
        }
        void done(int runs) {
            b.same(from().count(SMOKE), 1_000L * runs, "sulphur dioxide in the main network, with " + reactor.smoke() + " mB at the output, " + into().count(b.key(DUST)) + " dust and " + into().count(OXYGEN) + " mB in the small one, " + (reactor.works() ? "running" : "resting") + ", places " + kinds(reactor.bus()) + kinds(reactor.hatch()) + ", jobs " + from().jobs().jobs().stream().map(j -> j.due() + "").toList());
            b.check(from().jobs().jobs().isEmpty(), "the job is still running");
            b.same(into().count(b.key(DUST)) + from().count(b.key(DUST)), 0, "dust left over");
            b.same(into().count(OXYGEN) + from().count(OXYGEN), 0, "oxygen left over");
        }
    }
    /** The card that sends the recipe out of this plate, and the one at the output that takes the results. */
    private static void cards(Bench b, PortPlate out, MachineSetup.Blocking blocking) {
        ItemStack send = CardsTests.card("machine_card", CardsTests.mode(Mode.IMPORT).withMaker("Reactor").withMachine(setup(Direction.WEST, MachineSetup.Use.IN, true, blocking)));
        CardItem.setSticks(send, List.of(RecipeStick.write(new Recipe("sulphur_dioxide", new ResAmount(SMOKE, 1_000),
                List.of(new Ingredient(List.of(b.key(DUST)), 1), new Ingredient(List.of(OXYGEN), 2_000)), List.of(), "Reactor", false))));
        CardsTests.fit(b, out, send);
        CardsTests.fit(b, CardsTests.plate(b, HEAD.above(), Direction.NORTH), CardsTests.card("machine_card",
                CardsTests.mode(Mode.IMPORT).withMaker("Reactor").withMachine(setup(Direction.NORTH, MachineSetup.Use.OUT, false, MachineSetup.Blocking.OFF))));
    }
    /** @param computer whether the small network has a computer with a drive, or only a chest and a tank */
    private static Two two(Bench b, MachineSetup.Blocking blocking, boolean computer) {
        shell(b, null);
        Computer main = b.computer(MAIN, "ssd"), small = null;
        if (computer) small = b.computer(SMALL, "ssd");
        else b.h.setBlock(SMALL, Blocks.CHEST);
        past(b, SMALL, INTO, HEAD.west());
        b.fine(join(b, HEAD.east(), Direction.NORTH, INTO.south()));
        if (!computer) {
            b.machine("fluid_tank", TANK, Direction.NORTH);
            b.fine(join(b, TANK, Direction.WEST, INTO.north(2)));
            CardsTests.fit(b, CardsTests.plate(b, SMALL, Direction.SOUTH), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        }
        past(b, MAIN, OUT_OF, HEAD.above());
        PortPlate in = gate(b, INTO, Direction.WEST), out = gate(b, OUT_OF, Direction.EAST);
        CardsTests.fit(b, in, CardsTests.card("item_card", CardsTests.mode(Mode.ACCESS)));
        CardsTests.fit(b, in, CardsTests.card("fluid_card", CardsTests.mode(Mode.ACCESS)));
        // The plate has looked at the other side before it gets the machine card, which then has to see it anew.
        CardsTests.fit(b, out, CardsTests.card("fluid_card", CardsTests.mode(Mode.STORE)));
        b.h.runAfterDelay(6, () -> {
            out.cards().setItem(0, ItemStack.EMPTY);
            cards(b, out, blocking);
        });
        b.h.onEachTick(() -> {
            b.energy(MAIN);
            if (computer) b.energy(SMALL);
        });
        Two t = new Two(b, new Reactor(b, null), main, small);
        b.h.runAfterDelay(8, () -> {
            StockTestAccess.auto(t.reactor.bus(), true);
            StockTestAccess.auto(t.reactor.hatch(), true);
        });
        return t;
    }

    /** The whole chain with a storage interface between the two networks. The small one is a cable, a chest and a tank. */
    private static void throughInterface(GameTestHelper h) {
        Bench b = new Bench(h);
        shell(b, null);
        Computer main = b.computer(MAIN, "ssd");
        past(b, MAIN, OUT_OF, HEAD.above());
        StorageInterfaceTests.place(b, INTO, Direction.SOUTH);
        b.fine(Laying.lay(b.player, CableType.CAT5E, -1, new LayState(h.getLevel().dimension(), List.of(b.point(INTO, Direction.SOUTH),
                new LayState.Point(h.absolutePos(INTO.south(2)), Optional.empty(), 0), b.point(HEAD.west(), Direction.NORTH)))));
        b.fine(join(b, HEAD.east(), Direction.NORTH, INTO.south(2)));
        BlockPos chest = new BlockPos(14, 1, 11), tank = new BlockPos(14, 1, 8);
        h.setBlock(chest, Blocks.CHEST);
        b.machine("fluid_tank", tank, Direction.NORTH);
        b.fine(join(b, chest, Direction.WEST, INTO.south(2)));
        b.fine(join(b, tank, Direction.WEST, INTO.south(2)));
        CardsTests.fit(b, CardsTests.plate(b, chest, Direction.WEST), CardsTests.card("item_card", CardsTests.mode(Mode.STORE)));
        cards(b, gate(b, OUT_OF, Direction.EAST), MachineSetup.Blocking.INGREDIENTS);
        h.onEachTick(() -> b.energy(MAIN));
        Two t = new Two(b, new Reactor(b, null), main, null);
        feeds(t);
    }

    /** The small network has no computer, no switch and no power. */
    private static void fromAnother(GameTestHelper h, MachineSetup.Blocking blocking) {
        feeds(two(new Bench(h), blocking, false));
    }
    private static void feeds(Two t) {
        Bench b = t.b;
        GameTestHelper h = b.h;
        long[] sets = {0, 0};
        h.runAfterDelay(8, () -> {
            StockTestAccess.auto(t.reactor.bus(), true);
            StockTestAccess.auto(t.reactor.hatch(), true);
        });
        h.runAfterDelay(12, () -> {
            b.check(t.from().id != t.into().id, "the two networks are one");
            t.order(3);
        });
        h.onEachTick(() -> {
            if (h.getTick() <= 12) return;
            long dust = t.into().count(b.key(DUST)), oxygen = t.into().count(OXYGEN);
            b.check(dust <= 1 && oxygen <= 2_000, "a second set went in before the first was used: " + dust + " dust and " + oxygen + " mB");
            b.same(oxygen, dust * 2_000, "oxygen beside the dust");
            b.same(t.into().count(SMOKE), 0, "sulphur dioxide in the small network");
            if (dust > sets[1]) sets[0]++;
            sets[1] = dust;
        });
        h.runAfterDelay(20, () -> h.succeedWhen(() -> {
            t.done(3);
            b.same(sets[0], 3, "sets that went in");
        }));
    }

    /** Each ingredient has room on the last of a drive, but not both. Neither stays there, and the job goes on once there is room. */
    private static void smallIsFull(GameTestHelper h) {
        Bench b = new Bench(h);
        Two t = two(b, MachineSetup.Blocking.INGREDIENTS, true);
        ResKey filler = ResKey.fluid("minecraft:water");
        h.runAfterDelay(12, () -> {
            Network n = t.into();
            n.insert(null, 0, filler, Long.MAX_VALUE / 4, true);
            while (n.insert(null, 0, OXYGEN, 2_000, false) < 2_000) b.check(n.extract(null, 0, filler, 1, true) == 1, "no room can be made");
            b.same(n.insert(null, 0, b.key(DUST), 1, false), 1, "room for the dust alone");
            b.check(n.insert(null, 0, b.key(DUST), 1, true) == 1 && n.insert(null, 0, OXYGEN, 2_000, false) < 2_000, "both have room");
            n.extract(null, 0, b.key(DUST), 1, true);
            t.order(1);
        });
        for (int i = 13; i < 100; i++) h.runAfterDelay(i, () -> {
            b.same(t.into().count(b.key(DUST)), 0, "dust in a full network");
            b.same(t.into().count(OXYGEN), 0, "oxygen in a full network");
        });
        h.runAfterDelay(100, () -> {
            b.same(t.from().jobs().jobs().size(), 1, "jobs that wait");
            t.into().extract(null, 0, filler, 100_000, true);
        });
        h.runAfterDelay(110, () -> h.succeedWhen(() -> t.done(1)));
    }

    /** A small network that goes off keeps what it holds, and takes no more until it is on again. */
    private static void smallIsOff(GameTestHelper h) {
        Bench b = new Bench(h);
        Two t = two(b, MachineSetup.Blocking.INGREDIENTS, true);
        h.runAfterDelay(12, () -> {
            t.small.switched(false);
            t.order(2);
        });
        h.runAfterDelay(80, () -> {
            b.same(t.from().jobs().jobs().size(), 1, "jobs that wait");
            b.check(!t.reactor.works(), "the reactor runs on nothing");
            t.small.switched(true);
        });
        // In the middle of the first run, with the second set in the small network.
        h.runAfterDelay(130, () -> t.small.switched(false));
        h.runAfterDelay(180, () -> t.small.switched(true));
        h.runAfterDelay(190, () -> h.succeedWhen(() -> t.done(2)));
    }
}

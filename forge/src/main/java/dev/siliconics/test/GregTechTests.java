package dev.siliconics.test;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IHasCircuitSlot;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.Mode;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.automation.Why;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.JobBoard;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.network.CraftCodecs;
import dev.siliconics.network.Network;
import dev.siliconics.terminal.Draft;
import dev.siliconics.terminal.Ghost;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalWire;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Circuit modules with GregTech's own machines and bus. Every test counts the items before and after. */
public final class GregTechTests {
    private GregTechTests() {}

    public static void register() {
        SharedGameTests.add("circuitsTakeTurns", 1200, GregTechTests::takeTurns);
        SharedGameTests.add("circuitSetOnInputBus", 200, GregTechTests::inputBus);
        SharedGameTests.add("circuitSetBackOnFullBus", 200, GregTechTests::fullBus);
        SharedGameTests.add("circuitWaitsForOldIngredients", 300, GregTechTests::waitsForOld);
        SharedGameTests.add("circuitNeedsASlot", 400, GregTechTests::noSlot);
        SharedGameTests.add("noCircuitSetsNone", 200, GregTechTests::noCircuit);
        SharedGameTests.add("circuitJobSavesAndLoads", 300, GregTechTests::savedAndLoaded);
        SharedGameTests.add("circuitFromStorageWithoutModule", 100, GregTechTests::withoutModule);
        SharedGameTests.add("circuitComesBackInWrittenRecipes", 80, GregTechTests::written);
        SharedGameTests.add("circuitModuleHasRecipeAndPage", 20, GregTechTests::recipeAndPage);
    }

    private static final BlockPos A = new BlockPos(5, 1, 10), B = new BlockPos(5, 1, 17);

    /** A computer at A, a block at B, a cable between them and on that block a plate with a machine card. */
    private record Press(Bench b, Computer computer, PortPlate plate) {
        Network network() { return b.network(computer); }
        MetaMachine machine() { return MetaMachine.getMachine(b.h.getLevel(), b.h.absolutePos(B)); }
        NotifiableItemStackHandler slot() { return ((IHasCircuitSlot) machine()).getCircuitInventory(); }
        int circuit() { return IntCircuitBehaviour.getCircuitConfiguration(slot().getStackInSlot(0)); }
        void circuit(int number) { slot().setStackInSlot(0, IntCircuitBehaviour.stack(number)); }
        /** Everything of an item in the machine. */
        long inside(String item) {
            long n = 0;
            for (var trait : machine().getTraits()) if (trait instanceof NotifiableItemStackHandler handler) {
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (stack.is(Bench.stack(item, 1).getItem())) n += stack.getCount();
                }
            }
            return n;
        }
        NotifiableItemStackHandler inputs() { return machine().getTraits().stream().filter(t -> t instanceof NotifiableItemStackHandler).map(t -> (NotifiableItemStackHandler) t).findFirst().orElseThrow(); }
        long stored(String item) { return network().count(b.key(item)); }
        void put(String item, long n) { b.same(network().insert(null, 0, b.key(item), n, true), n, item + " stored"); }
        Job order(String item, long n) { return CardsTests.start(b, network(), b.key(item), n); }
        boolean done() { return network().jobs().jobs().isEmpty(); }
        void cancel() { List.copyOf(network().jobs().jobs()).forEach(j -> b.networks().craft().cancel(network(), j)); }
    }

    private static Press press(Bench b, String block, boolean module, Recipe... recipes) {
        Computer c = b.computer(A, "ssd");
        b.h.setBlock(B, BuiltInRegistries.BLOCK.get(new ResourceLocation(block)).defaultBlockState());
        b.fine(b.cable(A, Direction.SOUTH, B, Direction.NORTH));
        PortPlate plate = CardsTests.plate(b, B, Direction.NORTH);
        ItemStack card = CardsTests.card("machine_card", CardsTests.mode(Mode.IMPORT), module ? new String[] {"circuit_module"} : new String[0]);
        CardItem.setSticks(card, java.util.Arrays.stream(recipes).map(RecipeStick::write).toList());
        CardsTests.fit(b, plate, card);
        Press press = new Press(b, c, plate);
        b.h.onEachTick(() -> {
            b.energy(A);
            if (press.machine() == null) return;
            for (var trait : press.machine().getTraits()) if (trait instanceof NotifiableEnergyContainer energy) energy.setEnergyStored(energy.getEnergyCapacity());
        });
        return press;
    }

    private static ResKey circuitKey(Bench b, int circuit) { return b.key(IntCircuitBehaviour.stack(circuit)); }

    /** {@code count} iron ingots make one of {@code result}, with this circuit or with none for 0. */
    private static Recipe iron(Bench b, int count, String result, int circuit) {
        List<Ingredient> in = new ArrayList<>(List.of(new Ingredient(List.of(b.key("minecraft:iron_ingot")), count)));
        List<ResAmount> back = new ArrayList<>();
        if (circuit > 0) {
            in.add(new Ingredient(List.of(circuitKey(b, circuit)), 1));
            back.add(new ResAmount(circuitKey(b, circuit), 1));
        }
        return new Recipe("iron/" + result + "/" + circuit, new ResAmount(b.key(result), 1), in, back, "Bender", false);
    }
    private static Recipe plate(Bench b) { return iron(b, 1, "gtceu:iron_plate", 1); }
    private static Recipe doublePlate(Bench b) { return iron(b, 2, "gtceu:double_iron_plate", 2); }

    /** Two jobs on one machine at once, which make other things from the same ingot by their circuits alone. */
    private static void takeTurns(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "gtceu:mv_bender", true, plate(b), doublePlate(b));
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 7);
            Plan plan = b.networks().craft().plan(p.network(), b.key("gtceu:iron_plate"), 3).join();
            b.check(plan.canStart() && !plan.used().containsKey(circuitKey(b, 1)), "a circuit is asked of the network: " + plan.missing());
            p.order("gtceu:iron_plate", 3);
            p.order("gtceu:double_iron_plate", 2);
        });
        h.runAfterDelay(20, () -> h.succeedWhen(() -> {
            b.check(p.done(), "still crafting");
            b.same(p.stored("gtceu:iron_plate"), 3, "plates");
            b.same(p.stored("gtceu:double_iron_plate"), 2, "double plates");
            b.same(p.stored("minecraft:iron_ingot") + p.inside("minecraft:iron_ingot"), 0, "ingots left");
            b.check(p.circuit() == 1 || p.circuit() == 2, "the circuit is " + p.circuit());
        }));
    }

    /** An input bus of a multiblock takes the number as a single machine does. */
    private static void inputBus(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "gtceu:lv_input_bus", true, plate(b));
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 1);
            p.order("gtceu:iron_plate", 1);
        });
        h.runAfterDelay(60, () -> {
            b.same(p.circuit(), 1, "circuit");
            b.same(p.inside("minecraft:iron_ingot"), 1, "ingots in the bus");
            b.same(p.stored("minecraft:iron_ingot"), 0, "ingots stored");
            p.cancel();
            b.same(p.inside("minecraft:iron_ingot") + p.stored("minecraft:iron_ingot"), 1, "ingots after");
            h.succeed();
        });
    }

    private static void fullBus(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "gtceu:lv_input_bus", true, plate(b));
        h.runAfterDelay(2, () -> {
            p.circuit(3);
            for (int i = 0; i < p.inputs().getSlots(); i++) p.inputs().setStackInSlot(i, new ItemStack(Items.DIRT, 64));
        });
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 1);
            p.order("gtceu:iron_plate", 1);
        });
        h.runAfterDelay(60, () -> {
            b.same(p.circuit(), 3, "circuit of a bus that took nothing");
            b.same(p.inside("minecraft:dirt"), 64L * p.inputs().getSlots(), "dirt");
            b.same(p.stored("minecraft:iron_ingot"), 0, "ingots the job does not hold");
            p.cancel();
            b.same(p.stored("minecraft:iron_ingot"), 1, "ingots after");
            h.succeed();
        });
    }

    /** While ingredients sent for one number still wait, the number stays. */
    private static void waitsForOld(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "gtceu:lv_input_bus", true, plate(b), doublePlate(b));
        h.runAfterDelay(2, () -> {
            p.circuit(1);
            p.inputs().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        });
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 2);
            p.order("gtceu:double_iron_plate", 1);
        });
        h.runAfterDelay(60, () -> {
            b.same(p.circuit(), 1, "circuit while the old ingot waits");
            b.same(p.inside("minecraft:iron_ingot"), 1, "ingots in the bus");
            p.inputs().setStackInSlot(0, ItemStack.EMPTY);
        });
        h.runAfterDelay(150, () -> {
            b.same(p.circuit(), 2, "circuit once the bus was empty");
            b.same(p.inside("minecraft:iron_ingot"), 2, "ingots sent");
            p.cancel();
            b.same(p.inside("minecraft:iron_ingot") + p.stored("minecraft:iron_ingot"), 2, "ingots after");
            h.succeed();
        });
    }

    private static void noSlot(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "minecraft:furnace", true, plate(b));
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 1);
            p.order("gtceu:iron_plate", 1);
        });
        h.runAfterDelay(100, () -> {
            b.check(p.plate.why(0) == Why.NO_SETTING, "the card says " + p.plate.why(0));
            b.check(((net.minecraft.world.Container) h.getBlockEntity(B)).isEmpty(), "something went in");
            p.cancel();
            b.same(p.stored("minecraft:iron_ingot"), 1, "ingots after");
        });
        h.runAfterDelay(350, () -> {
            b.check(p.plate.why(0) != Why.NO_SETTING, "the reason stays without a job");
            h.succeed();
        });
    }

    private static void noCircuit(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "gtceu:lv_input_bus", true, iron(b, 1, "gtceu:iron_plate", 0));
        h.runAfterDelay(2, () -> p.circuit(7));
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 1);
            p.order("gtceu:iron_plate", 1);
        });
        h.runAfterDelay(60, () -> {
            b.same(p.circuit(), 0, "circuit");
            b.same(p.inside("minecraft:iron_ingot"), 1, "ingots in the bus");
            p.cancel();
            b.same(p.inside("minecraft:iron_ingot") + p.stored("minecraft:iron_ingot"), 1, "ingots after");
            h.succeed();
        });
    }

    /** A job that waits keeps the number of its recipe over a save, and the card read again sends it. */
    private static void savedAndLoaded(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "gtceu:lv_input_bus", true, plate(b));
        h.runAfterDelay(2, () -> {
            for (int i = 0; i < p.inputs().getSlots(); i++) p.inputs().setStackInSlot(i, new ItemStack(Items.DIRT, 64));
        });
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 1);
            p.order("gtceu:iron_plate", 1);
        });
        h.runAfterDelay(60, () -> {
            var registries = h.getLevel().registryAccess();
            var ops = net.minecraft.resources.RegistryOps.create(NbtOps.INSTANCE, registries);
            Tag saved = CraftCodecs.BOARD.encodeStart(ops, p.network().jobs()).result().orElseThrow();
            JobBoard loaded = CraftCodecs.BOARD.parse(ops, saved).result().orElseThrow();
            Job.Saved before = p.network().jobs().jobs().get(0).save(), after = loaded.jobs().get(0).save();
            b.check(before.equals(after), "the job came back as " + after);
            b.same(after.left().get(0).recipe().setting(), 1, "saved circuit");
            ItemStack card = ItemStack.of(p.plate.card(0).save(new net.minecraft.nbt.CompoundTag()));
            p.plate.cards().setItem(0, card);
            for (int i = 0; i < p.inputs().getSlots(); i++) p.inputs().setStackInSlot(i, ItemStack.EMPTY);
        });
        h.runAfterDelay(150, () -> {
            b.same(p.circuit(), 1, "circuit");
            b.same(p.inside("minecraft:iron_ingot"), 1, "ingots in the bus");
            p.cancel();
            b.same(p.inside("minecraft:iron_ingot") + p.stored("minecraft:iron_ingot"), 1, "ingots after");
            h.succeed();
        });
    }

    /** Without the module the circuit is an ingredient like any other. */
    private static void withoutModule(GameTestHelper h) {
        Bench b = new Bench(h);
        Press p = press(b, "gtceu:lv_input_bus", false, plate(b));
        h.runAfterDelay(5, () -> {
            p.put("minecraft:iron_ingot", 1);
            Plan plan = b.networks().craft().plan(p.network(), b.key("gtceu:iron_plate"), 1).join();
            b.check(plan.missing().containsKey(circuitKey(b, 1)), "the circuit is not asked for: " + plan.missing());
            h.succeed();
        });
    }

    /** A recipe as a recipe viewer sends it: the terminal marks the circuit, and with a module that recipe needs only the ingot. */
    private static void written(GameTestHelper h) {
        TerminalTests.Desk d = new TerminalTests.Desk(h, "pattern_terminal");
        d.ready(() -> {
            Bench b = d.b;
            TerminalTests.Open o = d.open(b);
            o.menu.getSlot(TerminalMenu.STICK).set(new ItemStack(RecipeStick.ITEM.get()));
            ResKey[] cells = new ResKey[Draft.PLACES];
            cells[0] = b.key("minecraft:iron_ingot");
            cells[1] = circuitKey(b, 1);
            cells[Draft.INPUTS] = b.key("gtceu:iron_plate");
            o.send(TerminalMenu.FILL_PROCESSING, buf -> {
                for (ResKey key : cells) {
                    buf.writeBoolean(key != null);
                    if (key == null) continue;
                    TerminalWire.writeKey(buf, key);
                    buf.writeVarLong(1);
                    buf.writeVarInt(0);
                }
            });
            ItemStack ingot = o.menu.getSlot(TerminalMenu.GHOST_INPUT).getItem(), circuit = o.menu.getSlot(TerminalMenu.GHOST_INPUT + 1).getItem();
            b.check(Ghost.of(circuit).kept() && !Ghost.of(ingot).kept(), "the marks are " + Ghost.of(circuit) + " and " + Ghost.of(ingot));
            o.send(TerminalMenu.MAKER, buf -> buf.writeUtf("Bender"));
            o.send(TerminalMenu.WRITE_STICK);
            Recipe r = RecipeStick.read(o.menu.getSlot(TerminalMenu.WRITTEN).getItem());
            b.check(r != null && r.inputs().size() == 2 && r.extras().equals(List.of(new ResAmount(circuitKey(b, 1), 1))), "written: " + r);
            Recipe apart = r.apart(key -> dev.siliconics.platform.Platform.GET.settings().number(dev.siliconics.Keys.in(h.getLevel().registryAccess()).stack(key, 1)));
            b.same(apart.setting(), 1, "setting");
            b.check(apart.inputs().equals(List.of(new Ingredient(List.of(cells[0]), 1))) && apart.extras().isEmpty(), "with a module: " + apart);
            h.succeed();
        });
    }

    private static void recipeAndPage(GameTestHelper h) {
        var id = new ResourceLocation("siliconics:circuit_module");
        h.assertTrue(h.getLevel().getRecipeManager().byKey(id).isPresent(), "no recipe for the module");
        h.assertTrue("circuit_module".equals(GuideIndex.pageFor(id.toString())), "the module leads to " + GuideIndex.pageFor(id.toString()));
        h.assertTrue(GuideIndex.bundled().pages().containsKey("circuit_module"), "no page");
        h.succeed();
    }
}

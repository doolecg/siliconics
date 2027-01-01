package dev.siliconics.overlay;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CableItem;
import dev.siliconics.cable.Strand;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.far.DishEntity;
import dev.siliconics.far.Dishes;
import dev.siliconics.far.LinkBlock;
import dev.siliconics.far.LinkEntity;
import dev.siliconics.far.Links;
import dev.siliconics.making.Generator;
import dev.siliconics.making.Lithography;
import dev.siliconics.nas.Nas;
import dev.siliconics.nas.NasEntity;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.network.RunInfo;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.quantum.CleanController;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.MatterMachine;
import dev.siliconics.quantum.Quantum;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What the overlay says about the block somebody is looking at. Built on the server, where the facts and the rights are. */
public final class Overlays {
    public static final int MOST = 3;

    private Overlays() {}

    /** Whether a block is one the overlay may have something to say about. */
    public static boolean ours(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(Siliconics.ID);
    }

    public static List<Component> lines(ServerPlayer player, BlockHitResult hit) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = hit.getBlockPos();
        if (!level.isLoaded(pos)) return List.of();
        BlockState state = level.getBlockState(pos);
        if (!ours(state)) return List.of();
        // The upper half of a tall machine has no facts of its own.
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) pos = pos.below();
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return List.of();
        List<Component> out = new ArrayList<>();
        say(be, new Look(player, hit), out::add);
        return out.size() <= MOST ? List.copyOf(out) : List.copyOf(out.subList(0, MOST));
    }

    private static void say(BlockEntity be, Look look, Consumer<Component> out) {
        if (be instanceof Overlay own) own.lines(look, out);
        else if (be instanceof CableEntity cable) cable(cable, look, out);
        else if (be instanceof TowerCase tower) computer(tower.computer(), out);
        else if (be instanceof NasEntity nas) nas(nas.nas(), out);
        else if (be instanceof Generator generator) generator(generator, out);
        else if (be instanceof Lithography lithography) lithography(lithography, out);
        else if (be instanceof MatterMachine machine) matter(machine, out);
        else if (be instanceof RecoveryBenchEntity bench) bench(bench, out);
        else if (be instanceof Cryostat cryostat) cryostat(cryostat, out);
        else if (be instanceof CleanController controller) controller(controller, out);
        else if (be instanceof DishEntity dish) dish(dish.dish(), look, out);
        else if (be instanceof LinkEntity link) link(link, out);
        else if (be instanceof dev.siliconics.energy.EnergyStore store) energy(store, out);
    }

    // ------------------------------------------------------------------ cables and what sits on them
    /** The piece of a cable block somebody points at, as an item, or an empty stack. The whole block has only one name of its own. */
    public static ItemStack piece(CableEntity cable, Player who) {
        CableEntity.Target at = cable.target(who);
        if (at == null) return ItemStack.EMPTY;
        if (at.part() != null) return new ItemStack(at.part().kind.item().get());
        return at.strand() == null ? ItemStack.EMPTY : CableItem.stack(at.strand().type(), at.strand().colour(), 1);
    }
    /** The name of such a piece. A dyed cable says its colour. */
    public static Component name(ItemStack piece) {
        int colour = CableItem.colour(piece);
        return colour < 0 ? piece.getHoverName() : Text.of("overlay.cable.coloured", piece.getHoverName(), Component.translatable("color.minecraft." + DyeColor.byId(colour).getName()));
    }

    private static void cable(CableEntity cable, Look look, Consumer<Component> out) {
        Vec3 eye = look.player().getEyePosition(), spot = look.hit().getLocation();
        // A little past the spot, so that the ray still meets the thing whose surface it was.
        var target = cable.target(eye, spot.add(spot.subtract(eye).normalize().scale(0.05)));
        if (target == null) return;
        if (target.part() instanceof Overlay own) own.lines(look, out);
        else if (target.part() instanceof PortPlate plate) plate(plate, out);
        else if (target.strand() != null) strand(target.strand(), look, out);
    }

    private static void strand(Strand strand, Look look, Consumer<Component> out) {
        RunInfo run = look.networks().run(strand.run());
        if (run == null) return;
        if (strand.type().carriesData()) {
            NetGraph graph = look.networks().graph();
            dev.siliconics.core.net.Run linked = graph.run(strand.run());
            out.accept(Text.of("overlay.speed", Text.number(linked == null ? strand.type().gb : graph.linkGb(linked))));
        } else {
            out.accept(Text.of("tester.power"));
        }
        out.accept(ends(run.plugs(), look));
    }

    private static Component ends(List<RunInfo.Plug> plugs, Look look) {
        return switch (plugs.size()) {
            case 0 -> Text.of("overlay.cable.open");
            case 1 -> Text.of("overlay.cable.one_end", look.name(plugs.get(0).device()));
            case 2 -> Text.of("overlay.cable.ends", look.name(plugs.get(0).device()), look.name(plugs.get(1).device()));
            default -> Text.of("overlay.cable.more_ends", look.name(plugs.get(0).device()), look.name(plugs.get(1).device()), plugs.size() - 2);
        };
    }

    private static void plate(PortPlate plate, Consumer<Component> out) {
        List<Component> cards = plate.summary();
        if (cards.isEmpty()) out.accept(Text.of("plate.fit_card"));
        else if (cards.size() <= MOST) cards.forEach(out);
        else {
            cards.subList(0, MOST - 1).forEach(out);
            out.accept(Text.of("overlay.more", cards.size() - MOST + 1));
        }
    }

    // ------------------------------------------------------------------ computers and storage
    private static void computer(Computer computer, Consumer<Component> out) {
        if (!computer.pulled().isEmpty()) out.accept(Text.of("computer.pulled." + computer.pulled()));
        else if (!computer.stats().on()) out.accept(Component.translatable(computer.stats().problem()));
        else if (!computer.switched()) out.accept(Text.of("overlay.off"));
        else out.accept(computer.on() ? Text.of("overlay.running") : Text.of("computer.no_power"));
        out.accept(Text.of("overlay.temperature", Math.round(computer.celsius())));
        var advice = computer.advice();
        if (advice != null) out.accept(Component.translatable(advice.suggestion()));
    }

    private static void nas(Nas nas, Consumer<Component> out) {
        if (!nas.on()) {
            out.accept(Text.of("nas.off"));
        } else {
            RaidArray worst = null;
            for (RaidArray a : nas.arrays()) if (worst == null || a.state().ordinal() > worst.state().ordinal()) worst = a;
            if (worst == null) out.accept(Text.of("overlay.nas.none"));
            else {
                Component level = Text.of("nas.level." + worst.level().name().toLowerCase(Locale.ROOT));
                out.accept(switch (worst.state()) {
                    case HEALTHY -> Text.of("overlay.nas.healthy", level);
                    case DEGRADED -> Text.of("overlay.nas.degraded", level);
                    case REBUILDING -> Text.of("overlay.nas.rebuilding", level);
                    case OFFLINE -> Text.of("nas.array.offline");
                });
            }
        }
        for (int i = 0; i < nas.bays(); i++) if (nas.light(i) == Nas.Light.FAILED) out.accept(Text.of("nas.has_failed", i + 1));
    }

    // ------------------------------------------------------------------ machines
    private static void generator(Generator generator, Consumer<Component> out) {
        out.accept(generator.flame() > 0 ? Text.of("overlay.generator.fuel", Text.percent(generator.flame())) : Text.of("overlay.generator.idle"));
        energy(generator, out);
    }

    private static void lithography(Lithography machine, Consumer<Component> out) {
        out.accept(switch (machine.state()) {
            case WORKING -> progress(machine.progress());
            case NO_POWER -> Text.of("computer.no_power");
            case NOT_CLEAN -> Text.of("machine.needs_clean_room");
            case OUTPUT_FULL -> Text.of("machine.output_full");
            case IDLE -> Text.of("matter.status.idle");
        });
        energy(machine, out);
    }

    private static void matter(MatterMachine machine, Consumer<Component> out) {
        out.accept(machine.status() == MatterMachine.Status.WORKING ? progress(machine.progress())
                : Text.of("matter.status." + machine.status().name().toLowerCase(Locale.ROOT)));
        energy(machine, out);
    }

    private static void bench(RecoveryBenchEntity bench, Consumer<Component> out) {
        out.accept(bench.idle() == RecoveryBenchEntity.Idle.WORKING ? progress(bench.progress())
                : Text.of("bench." + bench.idle().name().toLowerCase(Locale.ROOT)));
        energy(bench, out);
    }

    private static Component progress(double share) { return Text.of("overlay.progress", Text.percent(share)); }

    private static void energy(Faces.Energy machine, Consumer<Component> out) {
        EnergyPort port = machine.energyAt(Direction.UP);
        if (port != null) out.accept(Text.of("machine.energy", Text.count(port.stored()), Text.count(port.capacity())));
    }

    // ------------------------------------------------------------------ the quantum side
    private static void cryostat(Cryostat cryostat, Consumer<Component> out) {
        if (!cryostat.formed()) {
            out.accept(Text.of("cryostat.no_shell"));
            if (cryostat.fault() != null) out.accept(cryostat.fault().text());
            return;
        }
        String state = cryostat.isEmpty() ? "empty"
                : cryostat.cold() ? cryostat.powered() && cryostat.clean() ? "cold" : "warming"
                : !cryostat.powered() ? "no_power" : !cryostat.clean() ? "not_clean" : "cooling";
        out.accept(Text.of("cryostat." + state));
        out.accept(Text.of("cryostat.kelvin", Text.number(cryostat.temperature())));
        if (cryostat.qubits() > 0) out.accept(Text.of("overlay.qubits", cryostat.qubits()));
    }

    private static void controller(CleanController controller, Consumer<Component> out) {
        out.accept(Text.of("cleanroom.level", controller.cleanliness()));
        var check = controller.check();
        if (check == null) out.accept(Text.of("cleanroom.checking"));
        else if (check instanceof dev.siliconics.core.clean.RoomCheck.Fault fault) {
            out.accept(Component.translatable(fault.reason().key(), fault.at().x(), fault.at().y(), fault.at().z()));
        } else if (!controller.powered()) {
            out.accept(Text.of("cleanroom.no_power"));
        } else {
            out.accept(Text.of(controller.cleanliness() >= Math.ceil(Quantum.REQUIRED.get()) ? "cleanroom.clean" : "cleanroom.cleaning"));
        }
    }

    // ------------------------------------------------------------------ far links
    private static void dish(DishEntity.@Nullable Dish dish, Look look, Consumer<Component> out) {
        if (dish == null) return;
        out.accept(Text.of("dish.status." + dish.status().name().toLowerCase(Locale.ROOT)));
        if (dish.mbps() > 0) out.accept(Text.of("overlay.speed", Text.number(dish.mbps() / 1_000.0)));
        long partner = Dishes.partner(look.player().level().getServer(), dish.id());
        if (partner != 0) out.accept(Text.of("dish.partner", look.name(partner)));
    }

    private static void link(LinkEntity link, Consumer<Component> out) {
        LinkBlock.State state = link.getBlockState().getValue(LinkBlock.STATE);
        var bound = Links.bound(((ServerLevel) link.getLevel()).getServer(), link.at());
        out.accept(Text.of(bound == null ? "link.unbound" : "link.bound"));
        if (bound == null) return;
        switch (state) {
            case JOINED -> out.accept(Text.of("overlay.link.joined"));
            case JOIN_WAITING -> out.accept(Text.of("overlay.link.join_waiting"));
            case STANDING -> out.accept(Text.of("overlay.link.standing", BuiltInRegistries.BLOCK.get(bound.block()).getName()));
            case STAND_WAITING -> out.accept(Text.of("overlay.link.stand_waiting"));
            case IDLE -> { }
        }
    }
}

package dev.siliconics.gear;

import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.cable.Cables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Registers switches, the router, cable fittings, the network map and the cable tester. */
public final class Gear {
    public static final Config.Option<Double> SWITCH_8_WATTS = Config.number("power.switch8Watts", 5.0, 0, 100_000, "Watts an 8-port switch draws.");
    public static final Config.Option<Double> SWITCH_24_WATTS = Config.number("power.switch24Watts", 30.0, 0, 100_000, "Watts a 24-port switch draws.");
    public static final Config.Option<Double> SWITCH_48_WATTS = Config.number("power.switch48Watts", 60.0, 0, 100_000, "Watts a 48-port switch draws.");
    public static final Config.Option<Double> ROUTER_WATTS = Config.number("power.routerWatts", 20.0, 0, 100_000, "Watts a router draws.");
    public static final Config.Option<Double> INJECTOR_WATTS = Config.number("power.injectorWatts", 60.0, 0, 100_000, "Watts a power injector can add to copper cable.");
    public static final Config.Option<Double> BUSY_SHARE = Config.number("network.mapBusyShare", 0.8, 0.01, 1, "Share of its speed from which the network map marks a link as slow.");

    public static final Reg.Entry<MenuType<SwitchMenu>> SWITCH_MENU = Reg.menu("switch", SwitchMenu::new);
    public static final Reg.Entry<MenuType<MapMenu>> MAP_MENU = Reg.menu("network_map", MapMenu::new);

    public static final MachineBlock.Machine<SwitchEntity> SWITCH_8 = switchBlock(Switch.Model.SWITCH_8);
    public static final MachineBlock.Machine<SwitchEntity> SWITCH_24 = switchBlock(Switch.Model.SWITCH_24);
    /** The 48-port switch goes in a rack, which builds its {@link Switch} from this item. */
    public static final Reg.Entry<Item> SWITCH_48 = Reg.item(Switch.Model.SWITCH_48.id);
    public static final MachineBlock.Machine<SwitchEntity> ROUTER = switchBlock(Switch.Model.ROUTER);
    public static final Reg.Entry<Item> TRANSCEIVER = Reg.item("sfp_transceiver"), FAST_TRANSCEIVER = Reg.item("qsfp_transceiver"), FIREWALL_MODULE = Reg.item("firewall_module");
    public static final MachineBlock.Machine<Fittings.InjectorEntity> INJECTOR = fitting("power_injector", Fittings.InjectorEntity::new);
    public static final MachineBlock.Machine<Fittings.RepeaterEntity> REPEATER = fitting("repeater", Fittings.RepeaterEntity::new);
    public static final MachineBlock.Machine<Fittings.SocketEntity> WALL_SOCKET = fitting("wall_socket", Fittings.SocketEntity::new);
    public static final Reg.Entry<CableTester> TESTER = Reg.item("cable_tester", p -> new CableTester(p.stacksTo(1)));

    private Gear() {}

    private interface Make<E extends MachineEntity> { E make(BlockEntityType<E> type, BlockPos pos, BlockState state); }

    private static <E extends MachineEntity> MachineBlock.Machine<E> fitting(String name, Make<E> make) {
        @SuppressWarnings("unchecked") MachineBlock.Machine<E>[] made = new MachineBlock.Machine[1];
        made[0] = MachineBlock.machine(name, (pos, state) -> make.make(made[0].entity().get(), pos, state), false, null);
        return made[0];
    }

    private static MachineBlock.Machine<SwitchEntity> switchBlock(Switch.Model model) {
        return fitting(model.id, (type, pos, state) -> new SwitchEntity(type, pos, state, model));
    }

    /** A device as players read it: the name they gave it, or the name of its kind. */
    public static Component name(String custom, String kind) { return custom.isEmpty() ? Component.translatable(kind) : Component.literal(custom); }

    /** Loads this class, so its blocks and items are in the list when the registries open. */
    /** The well in the two faces of a wall socket: six wide for the thickest cable, four wide and this deep in the middle. */
    private static final double WELL = 2.1, WELL_FROM = 6, WELL_TO = 10;

    public static void register() {
        Cables.ownSocket = (state, side, point) -> {
            if (!state.is(WALL_SOCKET.block().get()) || side.getAxis() != state.getValue(MachineBlock.FACING).getAxis()) return 0;
            for (Direction.Axis a : Direction.Axis.values()) {
                double at = point[a.ordinal()];
                if (a != side.getAxis() && (at <= WELL_FROM || at >= WELL_TO)) return 0;
            }
            return WELL;
        };
    }
}

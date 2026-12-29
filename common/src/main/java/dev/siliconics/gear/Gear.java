package dev.siliconics.gear;

import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.cable.Cables;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.States;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;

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

    public static final MachineBlock.Machine<SwitchEntity> SWITCH_8 = MachineBlock.machine(Switch.Model.SWITCH_8.id, SwitchEntity.Eight::new, null);
    public static final MachineBlock.Machine<SwitchEntity> SWITCH_24 = MachineBlock.machine(Switch.Model.SWITCH_24.id, SwitchEntity.TwentyFour::new, null);
    /** The 48-port switch goes in a rack, which builds its {@link Switch} from this item. */
    public static final Reg.Entry<Item> SWITCH_48 = Reg.item(Switch.Model.SWITCH_48.id);
    public static final MachineBlock.Machine<SwitchEntity> ROUTER = MachineBlock.machine(Switch.Model.ROUTER.id, SwitchEntity.Routing::new, null);
    public static final Reg.Entry<Item> TRANSCEIVER = Reg.item("sfp_transceiver"), FAST_TRANSCEIVER = Reg.item("qsfp_transceiver"), FIREWALL_MODULE = Reg.item("firewall_module");
    public static final MachineBlock.Machine<Fittings.InjectorEntity> INJECTOR = MachineBlock.machine("power_injector", Fittings.InjectorEntity::new, null);
    public static final MachineBlock.Machine<Fittings.RepeaterEntity> REPEATER = MachineBlock.machine("repeater", Fittings.RepeaterEntity::new, null);
    public static final MachineBlock.Machine<Fittings.SocketEntity> WALL_SOCKET = MachineBlock.machine("wall_socket", Fittings.SocketEntity::new, null);
    public static final Reg.Entry<CableTester> TESTER = Reg.item("cable_tester", p -> new CableTester(p.stacksTo(1)));

    private Gear() {}

    /** A device as players read it: the name they gave it, or the name of its kind. */
    public static Component name(String custom, String kind) { return custom.isEmpty() ? Component.translatable(kind) : Component.literal(custom); }

    /** Loads this class, so its blocks and items are in the list when the registries open. */
    /** The well in the two faces of a wall socket: six wide for the thickest cable, four wide and this deep in the middle. */
    private static final double WELL = 2.1, WELL_FROM = 6, WELL_TO = 10;

    public static void register() {
        Cables.ownSocket = (state, side, point) -> {
            if (!States.is(state, WALL_SOCKET.block().get()) || side.getAxis() != state.getValue(MachineBlock.FACING).getAxis()) return 0;
            for (EnumFacing.Axis a : EnumFacing.Axis.values()) {
                double at = point[a.ordinal()];
                if (a != side.getAxis() && (at <= WELL_FROM || at >= WELL_TO)) return 0;
            }
            return WELL;
        };
    }
}

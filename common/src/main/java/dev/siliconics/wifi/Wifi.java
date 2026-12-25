package dev.siliconics.wifi;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Reg;
import dev.siliconics.cable.PartKind;
import dev.siliconics.security.Security;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;

/** Wi-Fi: the access point, the hand-held terminal that needs it or a quantum computer, the item display, and break-ins over the air. */
public final class Wifi {
    static final Config.Option<Integer> RANGE = Config.number("wifi.range", 16, 1, 256, "Blocks an access point reaches in every direction.");
    static final Config.Option<Integer> MODULE_RANGE = Config.number("wifi.rangePerModule", 8, 0, 128, "Blocks of range that each range module adds.");
    static final Config.Option<Integer> MAX_MODULES = Config.number("wifi.modules", 4, 0, 16, "Range modules that one access point takes.");
    static final Config.Option<Double> WATTS = Config.number("wifi.watts", 3.0, 0, 1_000, "Watts that an access point draws.");
    static final Config.Option<Double> DISPLAY_WATTS = Config.number("display.watts", 1.0, 0, 1_000, "Watts that an item display draws.");
    public static final Config.Option<Double> DISPLAY_DISTANCE = Config.clientNumber("display.distance", 24, 4, 64, "Blocks up to which item displays are drawn.");
    static final Config.Option<Integer> CAPACITY = Config.number("portable.capacity", 100_000, 100, 100_000_000, "FE that a portable terminal holds.");
    static final Config.Option<Integer> USE = Config.number("portable.energyPerTick", 5, 0, 100_000, "FE that a portable terminal uses each tick while its screen is open.");
    static final Config.Option<Integer> CHARGE = Config.number("portable.chargePerTick", 1, 0, 100_000, "FE that a powered access point gives a portable terminal in its range each tick.");

    public static final Config.Option<Integer> REMOTE_QUBITS = Config.number("portable.remoteQubits", 8, 0, 1_000_000, "Qubits an open portable terminal out of Wi-Fi range holds.");
    public static final Config.Option<Boolean> REMOTE_KEEP_LOADED = Config.flag("portable.remoteKeepLoaded", true, "A quantum computer that portable terminals reach from anywhere keeps its own chunk and the eight around it loaded.");

    public static final PartKind ACCESS_POINT = PartKind.add("wifi_ap", (cable, side) -> new AccessPoint(cable, side, Wifi.ACCESS_POINT));
    public static final PartKind DISPLAY = PartKind.add("item_display", (cable, side) -> new DisplayPart(cable, side, Wifi.DISPLAY));
    public static final Reg.Entry<Item> RANGE_MODULE = Reg.item("range_module");
    public static final Reg.Entry<PortableTerminalItem> PORTABLE = Reg.item("portable_terminal", p -> new PortableTerminalItem(p.stacksTo(1)));

    /** FE left in a portable terminal. */
    public static final Reg.Entry<DataComponentType<Integer>> ENERGY = Reg.changingComponent("portable_energy", ExtraCodecs.NON_NEGATIVE_INT, ByteBufCodecs.VAR_INT);
    /** The device a portable terminal was linked on. Its network is the one the terminal shows. */
    static final Reg.Entry<DataComponentType<Long>> LINK = Reg.component("portable_link", com.mojang.serialization.Codec.LONG, ByteBufCodecs.VAR_LONG);
    /** The view cards and the crafting grid of a portable terminal. */
    static final Reg.Entry<DataComponentType<ItemContainerContents>> CONTENTS = Reg.component("portable_contents", ItemContainerContents.CODEC, ItemContainerContents.STREAM_CODEC);

    private Wifi() {}

    /** FE a portable terminal holds when full, for the loader's chargers. */
    public static int capacity() { return CAPACITY.get(); }

    public static void register() {
        Packets.onServer("portable_open", (player, buf) -> PortableTerminalItem.openCarried(player));
        Hooks.SERVER_TICK.add(PortableTerminalItem::chargeNearby);
        Hooks.SERVER_STOPPING.add(server -> Coverage.clear());
        Security.airUse = Coverage::breakIn;
    }
}

package dev.siliconics.rack;

import dev.siliconics.gear.Gear;
import dev.siliconics.gear.Switch;
import dev.siliconics.nas.NasFeature;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Every kind of thing that goes in a rack: its item, how many rack units it takes and the picture on its front. */
public enum UnitType {
    SERVER(2, "unit_server", () -> Rack.SERVER.get()),
    NAS_4(2, "unit_nas", () -> NasFeature.NAS_4.block().get().asItem()),
    NAS_8(2, "unit_nas", () -> NasFeature.NAS_8.block().get().asItem()),
    NAS_12(3, "unit_nas_12", () -> NasFeature.NAS_12.block().get().asItem()),
    SWITCH_24(1, "unit_switch", () -> Gear.SWITCH_24.block().get().asItem()),
    SWITCH_48(1, "unit_switch", () -> Gear.SWITCH_48.get()),
    ROUTER(1, "unit_router", () -> Gear.ROUTER.block().get().asItem()),
    PATCH_PANEL(1, "unit_patch", () -> Rack.PATCH_PANEL.get()),
    POWER_STRIP(1, "unit_power_strip", () -> Rack.POWER_STRIP.get()),
    BATTERY(2, "unit_battery", () -> Rack.BATTERY.get()),
    FAN(1, "unit_fan", () -> Rack.FAN.get());

    /** In rack units, of which a rack has {@link RackEntity#UNITS}. */
    public final int height;
    public final String front;
    private final Supplier<Item> item;

    UnitType(int height, String front, Supplier<Item> item) { this.height = height; this.front = front; this.item = item; }

    /** Whether its front has network ports with lamps. */
    boolean ports() { return this == SWITCH_24 || this == SWITCH_48 || this == ROUTER; }

    public Item item() { return item.get(); }

    public static @Nullable UnitType of(ItemStack stack) {
        for (UnitType type : values()) if (stack.is(type.item())) return type;
        return null;
    }

    /** The model of a switch or router unit. */
    Switch.Model model() {
        return switch (this) {
            case SWITCH_24 -> Switch.Model.SWITCH_24;
            case SWITCH_48 -> Switch.Model.SWITCH_48;
            case ROUTER -> Switch.Model.ROUTER;
            default -> throw new IllegalStateException(this + " is not a switch");
        };
    }
}

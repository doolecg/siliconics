package dev.siliconics.rack;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.CableType;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.CustomData;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Stacks;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

/** Registers the server rack, the units that only go in a rack, and what a unit item remembers. */
public final class Rack {
    public static final Config.Option<Integer> BATTERY_FE = Config.number("rack.batteryFe", 720_000, 0, 1_000_000_000, "Energy a rack battery holds, in FE. The default runs a rack that draws 6,000 W for about a minute.");
    public static final Config.Option<Double> BATTERY_CHARGE_WATTS = Config.number("rack.batteryChargeWatts", 1_000.0, 0, 1_000_000, "Watts a rack battery takes while it charges.");
    public static final Config.Option<Double> FAN_COOLING = Config.number("rack.fanCoolingWatts", 300.0, 0, 100_000, "Heat each running fan unit takes from every computer in the rack, in watts.");
    public static final Config.Option<Double> FAN_WATTS = Config.number("power.fanUnitWatts", 15.0, 0, 100_000, "Watts a fan unit draws.");
    public static final Config.Option<Double> STRIP_WATTS = Config.number("power.powerStripWatts", 1.0, 0, 100_000, "Watts a power strip draws.");

    public static final Reg.Entry<RackBlock> BLOCK = Reg.block("server_rack", RackBlock::new, () -> MachineBlock.steel().noOcclusion());
    public static final Reg.Entry<BlockEntityType<RackEntity>> ENTITY = Reg.entity("server_rack", RackEntity::new, BLOCK);
    /** The upper half only passes cables, clicks and pictures on to the lower one. */
    public static final Reg.Entry<BlockEntityType<RackTopEntity>> TOP_ENTITY = Reg.entity("server_rack_top", RackTopEntity::new, BLOCK);

    /** Everything inside a unit that was taken out of a rack. */
    public static final Reg.Entry<DataComponentType<CustomData>> UNIT = Reg.component("unit", CustomData.CODEC, CustomData.STREAM_CODEC.cast());

    /** The unit a rack lead in hand has been plugged into. */
    public static final Reg.Entry<DataComponentType<LeadItem.Started>> STARTED = Reg.component("lead_started", LeadItem.Started.CODEC, LeadItem.Started.STREAM);
    public static final Reg.Entry<LeadItem> LEAD = Reg.item("rack_lead", p -> new LeadItem(p, CableType.CAT6A)), FIBRE_LEAD = Reg.item("fibre_rack_lead", p -> new LeadItem(p, CableType.FIBRE));

    public static final Reg.Entry<Item> SERVER = unit("rack_server");
    public static final Reg.Entry<Item> PATCH_PANEL = unit("patch_panel");
    public static final Reg.Entry<Item> POWER_STRIP = unit("power_strip");
    public static final Reg.Entry<Item> BATTERY = unit("battery_backup");
    public static final Reg.Entry<Item> FAN = unit("fan_unit");

    public static final Reg.Entry<MenuType<RackMenu>> MENU = Reg.menu("server_rack", RackMenu::new);
    public static final Reg.Entry<MenuType<PatchMenu>> PATCH_MENU = Reg.menu("patch_panel", PatchMenu::new);

    private Rack() {}

    private static Reg.Entry<Item> unit(String name) { return Reg.item(name, UnitItem::new); }

    public static void register() {
        Packets.onServer("back", (player, buf) -> RackEntity.back(player, buf.readVarInt()));
        Hooks.CRAFTED.add((player, used) -> handBack(player, used));
        Hooks.PLAYER_LEFT.add(RackEntity::forget);
        Hooks.SERVER_STOPPING.add(server -> RackEntity.forget(null));
    }

    public static ItemStack lead(CableType type) { return Stacks.of(type == CableType.FIBRE ? FIBRE_LEAD.get() : LEAD.get()); }

    /** What a unit item holds in its slots. */
    public static NonNullList<ItemStack> inside(ItemStack stack, HolderLookup.Provider registries) {
        NonNullList<ItemStack> items = NonNullList.withSize(32, ItemStack.EMPTY);
        CustomData data = Stacks.get(stack, UNIT.get());
        if (data != null) ContainerHelper.loadAllItems(data.copyTag(), items, registries);
        return items;
    }

    /** A unit used up as an ingredient gives back what was inside it, so that no drive or module is lost. */
    public static void handBack(EntityPlayerMP player, ItemStack used) {
        for (ItemStack stack : inside(used, Entities.registryAccess(player))) if (!stack.isEmpty()) Players.giveBack(player.inventory, stack.copy());
    }
}

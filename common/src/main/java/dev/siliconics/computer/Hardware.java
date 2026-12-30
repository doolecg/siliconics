package dev.siliconics.computer;

import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/** Registers the tower case and every part that goes in a computer. Their figures are in data files. */
public final class Hardware {
    public static final MachineBlock.Machine<TowerCase> TOWER = MachineBlock.machine("tower_case", TowerCase::new, false, Block.box(3, 0, 1, 13, 15.5, 15));
    public static final Reg.Entry<MenuType<ComputerMenu>> COMPUTER_MENU = Reg.menu("computer", ComputerMenu::new);
    public static final Reg.Entry<MenuType<DesktopMenu>> DESKTOP_MENU = Reg.menu("desktop", DesktopMenu::new);

    /** Which drive in the world's storage an item is. */
    public static final Reg.Entry<DataComponentType<DriveItem.Label>> DRIVE_LABEL = Reg.component("drive", DriveItem.Label.CODEC, DriveItem.Label.STREAM);
    /** Which OS drive an item is. A drive with this holds no items. */
    public static final Reg.Entry<DataComponentType<OsLabel>> OS_LABEL = Reg.component("os", OsLabel.CODEC, OsLabel.STREAM);

    private static final Map<String, Reg.Entry<? extends Item>> PARTS = new LinkedHashMap<>();
    static {
        for (String id : new String[] {"motherboard", "motherboard_workstation", "motherboard_server", "cpu_dual", "cpu_octo", "cpu_server", "cooler", "cooler_liquid",
                "psu", "psu_gold", "psu_server", "ram_4", "ram_16", "ram_64", "gpu", "gpu_server", "nic", "nic_10g", "nic_100g", "nic_800g"}) PARTS.put(id, Reg.item(id, HardwareItem::new));
        for (String id : new String[] {"hdd", "hdd_16", "hdd_64", "hdd_archive", "ssd_16", "ssd", "nvme", "ssd_enterprise",
                "quantum_drive", "quantum_drive_256", "quantum_drive_1p", "quantum_drive_4p", "quantum_drive_16p", "water_drive", "lava_drive", "cobblestone_drive"}) PARTS.put(id, Reg.item(id, DriveItem::new));
    }

    private Hardware() {}

    public static Item part(String id) { return PARTS.get(id).get(); }

    /** Also loads this class, so its blocks and items are in the list when the registries open. */
    public static void register() { OsDrives.register(); }
}

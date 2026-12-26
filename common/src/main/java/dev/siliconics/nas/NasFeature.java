package dev.siliconics.nas;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.shapes.Shapes;

/** Registers the NAS units, the tape library, the recovery bench and the broken parts, and holds their settings. */
public final class NasFeature {
    public static final Config.Option<Double> NAS_WATTS = Config.number("nas.watts", 20.0, 0, 100_000, "Watts a NAS draws without its drives.");
    public static final Config.Option<Double> TAPE_WATTS = Config.number("nas.tapeLibraryWatts", 30.0, 0, 100_000, "Watts a tape library draws.");
    public static final Config.Option<Integer> SNAPSHOTS_KEPT = Config.number("nas.snapshotsKept", 3, 1, 100, "Backups of one NAS that a target keeps before it replaces the oldest.");
    public static final Config.Option<Integer> HOUR_TICKS = Config.number("nas.hourlyTicks", 1_000, 20, 1_000_000, "Ticks between hourly backups. 1,000 is one hour of game time.");
    public static final Config.Option<Integer> DAY_TICKS = Config.number("nas.dailyTicks", 24_000, 20, 10_000_000, "Ticks between daily backups. 24,000 is one day of game time.");
    public static final Config.Option<Double> TAPE_TB = Config.number("nas.tapeTerabytes", 20.0, 0.001, 1_000_000, "Space on one backup tape, in TB.");
    public static final Config.Option<Integer> TAPE_SPEED = Config.number("nas.tapeItemsPerTick", 2, 1, 1_000_000, "Items a tape library writes or reads each tick.");
    public static final Config.Option<Integer> BENCH_FE = Config.number("nas.benchFePerTick", 4, 0, 100_000, "Energy a working recovery bench uses each tick.");
    public static final Config.Option<Integer> BENCH_INTAKE = Config.number("nas.benchFeIntake", 40, 1, 100_000, "Most energy a recovery bench draws from a power cable each tick.");

    public static final MachineBlock.Machine<NasEntity> NAS_4 = MachineBlock.machine("nas_4", (pos, state) -> new NasEntity(4, pos, state), false, null);
    public static final MachineBlock.Machine<NasEntity> NAS_8 = MachineBlock.machine("nas_8", (pos, state) -> new NasEntity(8, pos, state), false, null);
    public static final MachineBlock.Machine<NasEntity> NAS_12 = MachineBlock.machine("nas_12", (pos, state) -> new NasEntity(12, pos, state), false, null);
    public static final MachineBlock.Machine<TapeLibraryEntity> LIBRARY = MachineBlock.machine("tape_library", TapeLibraryEntity::new, false, null);
    public static final MachineBlock.Machine<RecoveryBenchEntity> BENCH = MachineBlock.machine("recovery_bench", RecoveryBenchEntity::new, true, Shapes.block());

    public static final Reg.Entry<MenuType<NasMenu>> MENU_4 = Reg.menu("nas_4", (id, inventory, extra) -> new NasMenu(4, id, inventory, extra));
    public static final Reg.Entry<MenuType<NasMenu>> MENU_8 = Reg.menu("nas_8", (id, inventory, extra) -> new NasMenu(8, id, inventory, extra));
    public static final Reg.Entry<MenuType<NasMenu>> MENU_12 = Reg.menu("nas_12", (id, inventory, extra) -> new NasMenu(12, id, inventory, extra));
    public static final Reg.Entry<MenuType<TapeMenu>> TAPE_MENU = Reg.menu("tape_library", TapeMenu::new);
    public static final Reg.Entry<MenuType<RecoveryMenu>> BENCH_MENU = Reg.menu("recovery_bench", RecoveryMenu::new);

    /** Which backups in the world's saved data a tape carries. */
    public static final Reg.Entry<DataComponentType<UUID>> TAPE_ID = Reg.component("tape", UUIDUtil.CODEC, UUIDUtil.STREAM_CODEC.cast());
    public static final Reg.Entry<Item> TAPE = Reg.item("backup_tape", p -> new Item(p.stacksTo(1)));

    public static final Reg.Entry<RecipeType<RecoveryRecipe>> RECOVERY = Reg.add(Registries.RECIPE_TYPE, "recovery", () -> new RecipeType<RecoveryRecipe>() {
        @Override public String toString() { return "siliconics:recovery"; }
    });
    public static final Reg.Entry<RecipeSerializer<RecoveryRecipe>> RECOVERY_SERIALIZER = Reg.add(Registries.RECIPE_SERIALIZER, "recovery", RecoveryRecipe::serializer);

    static {
        for (String id : new String[] {"broken_cpu", "broken_ram", "broken_board", "broken_psu", "broken_drive"}) Reg.item(id);
    }

    private NasFeature() {}

    static Reg.Entry<MenuType<NasMenu>> menu(int bays) { return bays <= 4 ? MENU_4 : bays <= 8 ? MENU_8 : MENU_12; }
    static MachineBlock.Machine<NasEntity> block(int bays) { return bays <= 4 ? NAS_4 : bays <= 8 ? NAS_8 : NAS_12; }

    /** Loads this class, so its entries are in the list when the registries open. */
    public static void register() { Hooks.SYNCED_RECIPES.add(RECOVERY); }
}

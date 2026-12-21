package dev.siliconics.terminal;

import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.cable.PartKind;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Terminals in both forms, the job and warning monitors and the view filter card. */
public final class Terminals {
    static final Config.Option<Double> WATTS = Config.number("terminal.watts", 5.0, 0, 1_000, "Watts that a terminal or a job monitor draws.");
    static final Config.Option<Boolean> NEEDS_COMPUTER = Config.flag("terminal.needsComputer", true, "Whether a terminal only works while a computer runs on its network.");
    public static final Config.Option<Integer> MAX_CRAFT = Config.number("terminal.maxCraftAmount", 1_000_000, 1, 100_000_000, "Most of one item that a player can ask to have crafted at once.");

    public static final MachineBlock.Machine<TerminalEntity> TERMINAL = MachineBlock.machine("terminal", TerminalEntity::plain, false, JobMonitorEntity.SHAPE);
    public static final MachineBlock.Machine<TerminalEntity> CRAFTING_TERMINAL = MachineBlock.machine("crafting_terminal", TerminalEntity::crafting, false, JobMonitorEntity.SHAPE);
    public static final MachineBlock.Machine<TerminalEntity> PATTERN_TERMINAL = MachineBlock.machine("pattern_terminal", TerminalEntity::pattern, false, JobMonitorEntity.SHAPE);
    public static final MachineBlock.Machine<JobMonitorEntity> JOB_MONITOR = MachineBlock.machine("job_monitor", JobMonitorEntity::new, false, JobMonitorEntity.SHAPE);

    public static final Reg.Entry<WarningMonitorBlock> WARNING_MONITOR = Reg.block("warning_monitor", WarningMonitorBlock::new, () -> MachineBlock.steel().noOcclusion());
    public static final Reg.Entry<BlockEntityType<WarningMonitorEntity>> WARNING_ENTITY = Reg.entity("warning_monitor", WarningMonitorEntity::new, WARNING_MONITOR);

    public static final PartKind WALL = PartKind.add("wall_terminal", (cable, side) -> new TerminalPart(cable, side, Terminals.WALL, TerminalKind.PLAIN));
    public static final PartKind CRAFTING_WALL = PartKind.add("crafting_wall_terminal", (cable, side) -> new TerminalPart(cable, side, Terminals.CRAFTING_WALL, TerminalKind.CRAFTING));
    public static final PartKind PATTERN_WALL = PartKind.add("pattern_wall_terminal", (cable, side) -> new TerminalPart(cable, side, Terminals.PATTERN_WALL, TerminalKind.PATTERN));

    public static final Reg.Entry<ViewFilterCard> VIEW_CARD = Reg.item("view_filter_card", ViewFilterCard::new);

    public static final Reg.Entry<MenuType<TerminalMenu>> MENU = Reg.menu("terminal", TerminalMenu::new);
    public static final Reg.Entry<MenuType<JobsMenu>> JOBS_MENU = Reg.menu("job_monitor", JobsMenu::new);
    public static final Reg.Entry<MenuType<WarningsMenu>> WARNINGS_MENU = Reg.menu("warning_monitor", WarningsMenu::new);
    public static final Reg.Entry<MenuType<ViewCardMenu>> CARD_MENU = Reg.menu("view_filter_card", ViewCardMenu::new);

    private Terminals() {}

    /** Loads this class, so its entries are in the list when the registries open. */
    public static void register() { TerminalPrefs.register(); Ghost.register(); }
}

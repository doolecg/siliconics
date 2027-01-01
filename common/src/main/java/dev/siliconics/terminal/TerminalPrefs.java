package dev.siliconics.terminal;

import dev.siliconics.Config;

/** What a player has chosen for their terminal screens. Declared here because the loader builds the config files early. */
public final class TerminalPrefs {
    /** 0 short, 1 tall, 2 as high as the window allows. */
    public static final Config.Option<Double> HEIGHT = Config.clientNumber("terminal.height", 1, 0, 2, "Height of the terminal grid: 0 short, 1 tall, 2 full.");
    public static final Config.Option<Double> SORT = Config.clientNumber("terminal.sort", 0, 0, 2, "Terminal sort order: 0 name, 1 count, 2 mod.");
    public static final Config.Option<Double> DESCENDING = Config.clientNumber("terminal.descending", 0, 0, 1, "1 to sort the terminal from last to first.");
    public static final Config.Option<Double> VIEW = Config.clientNumber("terminal.view", 0, 0, 2, "Terminal view: 0 all, 1 stored, 2 craftable.");
    public static final Config.Option<Boolean> JEI_SYNC = Config.clientFlag("terminal.jeiSync", false, "Keep the terminal search box and the JEI or EMI search box the same.");
    public static final Config.Option<Boolean> CRAFT_TOAST = Config.clientFlag("terminal.craftToast", true, "Show a message in the corner when something you ordered has been crafted.");

    private TerminalPrefs() {}

    static void register() {}
}

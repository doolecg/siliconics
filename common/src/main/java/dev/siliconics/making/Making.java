package dev.siliconics.making;

import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.RecipeSerializer;
import dev.siliconics.mc.RecipeType;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.SimpleRecipeSerializer;
import net.minecraft.item.Item;

/** The chip chain: its items, the lithography machine with its recipe type, and the generator. */
public final class Making {
    public static final Config.Option<Integer> LITHOGRAPHY_BUFFER = Config.number("lithography.buffer", 10_000, 1_000, 1_000_000, "FE the lithography machine holds.");
    public static final Config.Option<Integer> LITHOGRAPHY_INTAKE = Config.number("lithography.intake", 40, 1, 10_000, "Most FE each tick the lithography machine draws from a power cable.");
    public static final Config.Option<Integer> GENERATOR_OUTPUT = Config.number("generator.output", 40, 1, 10_000, "FE the generator makes each tick while it burns fuel.");
    public static final Config.Option<Integer> GENERATOR_BUFFER = Config.number("generator.buffer", 20_000, 1_000, 1_000_000, "FE the generator holds.");

    static {
        for (String id : new String[] {"raw_silicon", "silicon", "wafer", "chip_basic", "chip_advanced", "chip_elite", "chip_quantum", "network_chip"}) Reg.item(id);
        for (String id : new String[] {"mask_basic", "mask_advanced", "mask_elite"}) Reg.item(id, Making::mask);
    }
    public static final Reg.Entry<Item> QUANTUM_MASK = Reg.item("mask_quantum", Making::mask);

    private static Item mask(ItemProperties p) { return new BaseItem(p.stacksTo(1)); }

    public static final MachineBlock.Machine<Lithography> LITHOGRAPHY = MachineBlock.machine("lithography", Lithography::new, Shapes.block());
    public static final MachineBlock.Machine<Generator> GENERATOR = MachineBlock.machine("generator", Generator::new, null);
    public static final Reg.Entry<MenuType<LithographyMenu>> LITHOGRAPHY_MENU = Reg.menu("lithography", LithographyMenu::new);
    public static final Reg.Entry<MenuType<GeneratorMenu>> GENERATOR_MENU = Reg.menu("generator", GeneratorMenu::new);

    public static final Reg.Entry<RecipeType<LithographyRecipe>> RECIPE_TYPE = Reg.add(Registries.RECIPE_TYPE, "lithography", () -> new RecipeType<LithographyRecipe>() {
        @Override public String toString() { return "siliconics:lithography"; }
    });
    public static final Reg.Entry<RecipeSerializer<LithographyRecipe>> RECIPE_SERIALIZER =
            Reg.add(Registries.RECIPE_SERIALIZER, "lithography", () -> new SimpleRecipeSerializer<>(LithographyRecipe.MAP_CODEC, LithographyRecipe.STREAM_CODEC));

    private Making() {}

    /** Loads this class, so its blocks and items are in the list when the registries open. */
    public static void register() {}
}

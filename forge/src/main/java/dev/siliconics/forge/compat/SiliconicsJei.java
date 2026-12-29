package dev.siliconics.forge.compat;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.client.terminal.RecipeViewer;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.making.LithographyRecipe;
import dev.siliconics.making.Making;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiGraphics;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.Rect2i;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.Util;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.RecoveryRecipe;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.sensor.Sensing;
import dev.siliconics.terminal.TerminalMenu;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IAdvancedGuiHandler;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGhostIngredientHandler;
import mezz.jei.api.gui.IGuiIngredient;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import mezz.jei.api.recipe.IRecipeWrapper;
import mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import org.jspecify.annotations.Nullable;

/** JEI finds this class by its annotation, so without JEI nothing ever loads it. */
@JEIPlugin
public final class SiliconicsJei implements IModPlugin {
    private static final String LITHOGRAPHY = Siliconics.ID + ".lithography", RECOVERY = Siliconics.ID + ".recovery";

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        // The same places as on the screens of the machines, with the top left of their drawings at LEFT, 0.
        registration.addRecipeCategories(
                new Category<Wafer>(LITHOGRAPHY, "jei.siliconics.lithography", gui, Making.LITHOGRAPHY, 140, 76, Diagram.LITHOGRAPHY, Wafer.LEFT),
                new Category<Mended>(RECOVERY, "jei.siliconics.recovery", gui, NasFeature.BENCH, 144, 60, Diagram.BENCH, Mended.LEFT));
    }

    @Override public void register(IModRegistry registry) {
        registry.handleRecipes(LithographyRecipe.class, Wafer::new, LITHOGRAPHY);
        registry.handleRecipes(RecoveryRecipe.class, Mended::new, RECOVERY);
        registry.addRecipes(LithographyRecipe.all(null).stream().map(r -> r.value()).toList(), LITHOGRAPHY);
        registry.addRecipes(RecoveryRecipe.all(null).stream().map(r -> r.value()).toList(), RECOVERY);
        registry.addRecipeCatalyst(Stacks.of(Making.LITHOGRAPHY.block().get()), LITHOGRAPHY);
        registry.addRecipeCatalyst(Stacks.of(NasFeature.BENCH.block().get()), RECOVERY);

        // Machines whose work is not a list of recipes get a page that says what they do.
        info(registry, "generator", Making.GENERATOR);
        info(registry, "matter_condenser", Quantum.CONDENSER);
        info(registry, "scanner", Quantum.SCANNER);
        info(registry, "replicator", Quantum.REPLICATOR);
        info(registry, "world_loader", Pockets.LOADER);
        info(registry, "quantum_sensor", Sensing.SENSOR);
        info(registry, "ore_disk", Pockets.ORE_DISK.get());
        info(registry, "fluid_disk", Pockets.FLUID_DISK.get());
        info(registry, "growth_disk", Pockets.GROWTH_DISK.get());
        info(registry, "jump_disk", Pockets.JUMP_DISK.get());
        info(registry, "mob_disk", Pockets.MOB_DISK.get());

        IRecipeTransferHandlerHelper helper = registry.getJeiHelpers().recipeTransferHandlerHelper();
        registry.getRecipeTransferRegistry().addRecipeTransferHandler(new Move(helper, true), VanillaRecipeCategoryUid.CRAFTING);
        // Every other kind of recipe can only be written down as a processing recipe.
        registry.getRecipeTransferRegistry().addUniversalRecipeTransferHandler(new Move(helper, false));

        registry.addAdvancedGuiHandlers(new Aside());
        registry.addGhostIngredientHandler(SyncedScreen.class, new Drops());
        // A click on the drawing of a machine shows its recipes.
        registry.addRecipeClickArea(dev.siliconics.client.making.LithographyScreen.class, 77, 42, 31, 34, LITHOGRAPHY);
        registry.addRecipeClickArea(dev.siliconics.client.nas.BenchScreen.class, 72, 23, 28, 28, RECOVERY);
    }
    private static void info(IModRegistry registry, String name, MachineBlock.Machine<?> machine) { registry.addIngredientInfo(Stacks.of(machine.block().get()), VanillaTypes.ITEM, "jei.siliconics.info." + name); }
    private static void info(IModRegistry registry, String name, Item item) { registry.addIngredientInfo(new ItemStack(item), VanillaTypes.ITEM, "jei.siliconics.info." + name); }

    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        var filter = runtime.getIngredientFilter();
        RecipeViewer.Slot.current = new RecipeViewer() {
            @Override public String search() { return filter.getFilterText(); }
            @Override public void search(String text) { filter.setFilterText(text); }
        };
    }

    // ------------------------------------------------------------------ screens
    private static Rectangle area(Rect2i r) { return new Rectangle(r.x(), r.y(), r.width(), r.height()); }

    /** Tabs and drawers beside a window, which the item list must leave free. */
    private static final class Aside implements IAdvancedGuiHandler<GuiContainer> {
        @SuppressWarnings({"unchecked", "rawtypes"})
        @Override public Class<GuiContainer> getGuiContainerClass() { return (Class) SyncedScreen.class; }
        @Override public List<Rectangle> getGuiExtraAreas(GuiContainer screen) { return ((SyncedScreen<?>) screen).covered().stream().map(SiliconicsJei::area).toList(); }
    }
    @SuppressWarnings("rawtypes")
    private static final class Drops implements IGhostIngredientHandler<SyncedScreen> {
        @Override public <I> List<Target<I>> getTargets(SyncedScreen screen, I ingredient, boolean start) {
            ItemStack stack = stack(ingredient);
            if (stack.isEmpty()) return List.of();
            // Through the raw type the list would lose what it holds.
            SyncedScreen<?> known = screen;
            return known.drops().stream().<Target<I>>map(drop -> new Target<I>() {
                @Override public Rectangle getArea() { return area(drop.area()); }
                @Override public void accept(I dropped) { drop.take().accept(stack); }
            }).toList();
        }
        @Override public void onComplete() {}
        /** What a filter slot is given for a thing out of the list: for a fluid its bucket, which the server reads the fluid from. Empty for anything else. */
        private static ItemStack stack(Object ingredient) { return ingredient instanceof ItemStack item ? item : ingredient instanceof FluidStack fluid ? FluidUtil.getFilledBucket(fluid) : ItemStack.EMPTY; }
    }

    // ------------------------------------------------------------------ recipes into a terminal
    /** Hands the slots of a recipe to {@link Transfer}, and turns its answer into JEI's. */
    private record Move(IRecipeTransferHandlerHelper helper, boolean crafting) implements IRecipeTransferHandler<TerminalMenu> {
        @Override public Class<TerminalMenu> getContainerClass() { return TerminalMenu.class; }

        @Override public @Nullable IRecipeTransferError transferRecipe(TerminalMenu menu, IRecipeLayout layout, EntityPlayer player, boolean max, boolean doTransfer) {
            // Items and fluids are two lists with numbers of their own. The numbers of the item slots are what an error points at.
            List<Integer> places = new ArrayList<>();
            List<Transfer.Shown> in = new ArrayList<>(), out = new ArrayList<>();
            new TreeMap<>(layout.getItemStacks().getGuiIngredients()).forEach((place, slot) -> {
                if (slot.isInput()) places.add(place);
                (slot.isInput() ? in : out).add(new Transfer.Shown(items(slot), null, null));
            });
            new TreeMap<>(layout.getFluidStacks().getGuiIngredients()).forEach((place, slot) -> {
                FluidStack fluid = slot.getDisplayedIngredient();
                if (fluid != null) (slot.isInput() ? in : out).add(new Transfer.Shown(List.of(), fluid, null));
            });
            Gases.read(layout, in, out);
            Transfer.Refusal refusal = Transfer.run(menu, in, out, player, max, doTransfer, crafting);
            if (refusal == null) return null;
            if (refusal.missing().isEmpty()) return helper.createUserErrorWithTooltip(refusal.why().coded());
            return helper.createUserErrorForSlots(refusal.why().coded(), refusal.missing().stream().map(places::get).toList());
        }
        /** What the slot shows now first, as that is what the player sees. */
        private static List<ItemStack> items(IGuiIngredient<ItemStack> slot) {
            ItemStack shown = slot.getDisplayedIngredient();
            return Stream.concat(Stream.ofNullable(shown), slot.getAllIngredients().stream()).filter(s -> s != null && !s.isEmpty()).toList();
        }
    }
    /** Gases of Mekanism, whose class is only touched when it is there. */
    private static final class Gases {
        static void read(IRecipeLayout layout, List<Transfer.Shown> in, List<Transfer.Shown> out) { if (dev.siliconics.forge.ForgePlatform.chemicalMod() != null) There.read(layout, in, out); }
        private static final class There {
            static void read(IRecipeLayout layout, List<Transfer.Shown> in, List<Transfer.Shown> out) {
                for (IGuiIngredient<mekanism.api.gas.GasStack> slot : layout.getIngredientsGroup(mekanism.api.gas.GasStack.class).getGuiIngredients().values()) {
                    var gas = Transfer.chemical(Stream.ofNullable(slot.getDisplayedIngredient()));
                    if (gas != null) (slot.isInput() ? in : out).add(new Transfer.Shown(List.of(), null, gas));
                }
            }
        }
    }

    // ------------------------------------------------------------------ recipes of our machines
    private static List<ItemStack> many(ItemStack[] options, int count) { return Arrays.stream(options).map(s -> Stacks.copyWithCount(s, count)).toList(); }
    private static Component cost(long energy, int ticks) { return Component.translatable("jei.siliconics.cost", Text.count(energy), Text.number(ticks / 20.0)); }

    private abstract static class Page implements IRecipeWrapper {
        abstract int ticks();
        abstract void place(IGuiItemStackGroup slots, IDrawable frame);
        static void slot(IGuiItemStackGroup slots, IDrawable frame, int number, boolean in, int x, int y, List<ItemStack> what) {
            slots.init(number, in, x - 1, y - 1);
            slots.setBackground(number, frame);
            if (!what.isEmpty()) slots.set(number, what);
        }
        static void line(Component text, int y) { Fonts.draw(Minecraft.getMinecraft().fontRenderer, text.coded(), 0, y, 0xFF404040, false); }
    }
    private static final class Wafer extends Page {
        static final int LEFT = 19;
        private final LithographyRecipe r;
        Wafer(LithographyRecipe r) { this.r = r; }
        private List<ItemStack> second() { return r.second().map(p -> many(p.ingredient().getMatchingStacks(), p.count())).orElse(List.of()); }
        @Override int ticks() { return r.ticks(); }
        @Override public void getIngredients(IIngredients all) {
            all.setInputLists(VanillaTypes.ITEM, List.of(many(r.input().ingredient().getMatchingStacks(), r.input().count()), second(), List.of(Stacks.of(r.mask()))));
            all.setOutput(VanillaTypes.ITEM, r.result());
        }
        @Override void place(IGuiItemStackGroup slots, IDrawable frame) {
            slot(slots, frame, 0, true, LEFT - 18, 2, many(r.input().ingredient().getMatchingStacks(), r.input().count()));
            if (r.second().isPresent()) slot(slots, frame, 1, true, LEFT - 18, 37, second());
            // The mask is not used up, so it is not written into a pattern.
            slot(slots, frame, 2, false, LEFT + 38, 1, List.of(Stacks.of(r.mask())));
            slot(slots, frame, 3, false, LEFT + 104, 37, List.of(r.result()));
        }
        @Override public void drawInfo(Minecraft mc, int width, int height, int mouseX, int mouseY) {
            line(cost(r.energy(), r.ticks()), 58);
            if (r.clean()) line(Component.translatable("jei.siliconics.lithography.clean"), 67);
        }
    }
    private static final class Mended extends Page {
        static final int LEFT = 18;
        private final RecoveryRecipe r;
        Mended(RecoveryRecipe r) { this.r = r; }
        private List<ItemStack> broken() { return many(r.input().getMatchingStacks(), 1); }
        private List<ItemStack> out() { return r.repairs() ? broken() : r.results().stream().map(one -> new ItemStack(one.item())).toList(); }
        @Override int ticks() { return r.ticks(); }
        @Override public void getIngredients(IIngredients all) {
            List<List<ItemStack>> in = new ArrayList<>(List.of(broken()));
            for (RecoveryRecipe.Material m : r.materials()) in.add(many(m.item().getMatchingStacks(), m.count()));
            all.setInputLists(VanillaTypes.ITEM, in);
            all.setOutputLists(VanillaTypes.ITEM, List.of(out()));
        }
        @Override void place(IGuiItemStackGroup slots, IDrawable frame) {
            slot(slots, frame, 0, true, LEFT - 17, 8, broken());
            for (int i = 0; i < RecoveryBenchEntity.MATERIALS; i++) {
                RecoveryRecipe.Material m = i < r.materials().size() ? r.materials().get(i) : null;
                slot(slots, frame, 1 + i, true, LEFT + 19 + 20 * i, 30, m == null ? List.of() : many(m.item().getMatchingStacks(), m.count()));
            }
            int last = 1 + RecoveryBenchEntity.MATERIALS;
            slot(slots, frame, last, false, LEFT + 109, 8, out());
            int all = r.results().stream().mapToInt(RecoveryRecipe.Result::weight).sum();
            slots.addTooltipCallback((slot, in, shown, tip) -> {
                if (slot == last && !in) r.results().stream().filter(one -> shown.getItem() == one.item()).findFirst()
                        .ifPresent(one -> tip.add(Component.translatable("jei.siliconics.recovery.chance", Math.round(100.0 * one.weight() / all)).coded()));
            });
        }
        @Override public void drawInfo(Minecraft mc, int width, int height, int mouseX, int mouseY) { line(cost((long) r.ticks() * NasFeature.BENCH_FE.get(), r.ticks()), 51); }
    }

    private static final class Category<P extends Page> implements IRecipeCategory<P> {
        private final String uid, title;
        private final IDrawable empty, icon, frame;
        private final Diagram diagram;
        private final int left;
        private int ticks = 20;

        Category(String uid, String title, IGuiHelper gui, MachineBlock.Machine<?> machine, int width, int height, Diagram diagram, int left) {
            this.uid = uid;
            this.title = title;
            empty = gui.createBlankDrawable(width, height);
            icon = gui.createDrawableIngredient(Stacks.of(machine.block().get()));
            frame = gui.getSlotDrawable();
            this.diagram = diagram;
            this.left = left;
        }
        @Override public String getUid() { return uid; }
        @Override public String getTitle() { return Component.translatable(title).getString(); }
        @Override public String getModName() { return "Siliconics"; }
        @Override public IDrawable getBackground() { return empty; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public void setRecipe(IRecipeLayout layout, P page, IIngredients all) {
            page.place(layout.getItemStacks(), frame);
            ticks = page.ticks();
        }
        /** The machine at work, over and over, at its own speed. */
        @Override public void drawExtras(Minecraft mc) {
            long whole = ticks * 50L;
            GuiGraphics gui = new GuiGraphics();
            diagram.draw(new GuiGraphicsExtractor(gui, 0, 0), left, 0, (Util.getMillis() % whole + 1) / (double) whole);
            gui.finish();
        }
    }
}

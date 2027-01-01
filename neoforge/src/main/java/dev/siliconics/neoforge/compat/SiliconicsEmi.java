package dev.siliconics.neoforge.compat;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiDragDropHandler;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiInfoRecipe;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.VanillaEmiRecipeCategories;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.client.terminal.RecipeViewer;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.making.LithographyMenu;
import dev.siliconics.making.LithographyRecipe;
import dev.siliconics.making.Making;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.RecoveryRecipe;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.sensor.Sensing;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.Terminals;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/**
 * The same pages, places and transfers as the JEI plug-in, for EMI. EMI finds this class by its annotation and only on the
 * client, so without EMI, and on a server, nothing ever loads it.
 */
@EmiEntrypoint
public final class SiliconicsEmi implements EmiPlugin {
    private static final int TEXT = 0xFF404040;
    /** The pages a click on a machine opens. EMI reads its plug-ins again after every reload, so these change, and the listener is added once. */
    private static @Nullable EmiRecipeCategory lithographyPage, recoveryPage;
    private static boolean listening;

    @Override public void register(EmiRegistry registry) {
        EmiRecipeCategory lithography = category("lithography", Making.LITHOGRAPHY.block().get());
        EmiRecipeCategory recovery = category("recovery", NasFeature.BENCH.block().get());
        lithographyPage = lithography;
        recoveryPage = recovery;
        if (!listening) NeoForge.EVENT_BUS.addListener(SiliconicsEmi::clicked);
        listening = true;
        registry.addCategory(lithography);
        registry.addCategory(recovery);
        registry.addWorkstation(lithography, EmiStack.of(Making.LITHOGRAPHY.block().get()));
        registry.addWorkstation(recovery, EmiStack.of(NasFeature.BENCH.block().get()));
        for (RecipeHolder<LithographyRecipe> r : registry.getRecipeManager().getAllRecipesFor(Making.RECIPE_TYPE.get())) registry.addRecipe(new Lithography(lithography, r));
        for (RecipeHolder<RecoveryRecipe> r : registry.getRecipeManager().getAllRecipesFor(NasFeature.RECOVERY.get())) registry.addRecipe(new Recovery(recovery, r));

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

        registry.addGenericExclusionArea((screen, out) -> {
            if (screen instanceof SyncedScreen<?> synced) for (Rect2i r : synced.covered()) out.accept(new Bounds(r.getX(), r.getY(), r.getWidth(), r.getHeight()));
        });
        registry.addRecipeHandler(Terminals.MENU.get(), new TerminalHandler());
        // A slot that shows a fluid is that fluid to the viewer, not the bucket in it.
        registry.addGenericStackProvider((screen, x, y) -> {
            Slot slot = screen instanceof SyncedScreen<?> synced ? synced.slotAt(x, y) : null;
            ResKey key = slot == null ? null : Keys.marked(slot.getItem());
            if (key == null) return EmiStackInteraction.EMPTY;
            var patch = Keys.in(Minecraft.getInstance().level.registryAccess()).patch(key);
            return new EmiStackInteraction(EmiStack.of(Keys.fluid(key), patch == null ? DataComponentPatch.EMPTY : patch), null, false);
        });
        // Generic, so that every subclass of the screen is asked.
        registry.addGenericDragDropHandler(new EmiDragDropHandler.BoundsBased<Screen>((screen, out) -> {
            if (screen instanceof SyncedScreen<?> synced) for (SyncedScreen.Drop drop : synced.drops()) {
                Rect2i r = drop.area();
                out.accept(new Bounds(r.getX(), r.getY(), r.getWidth(), r.getHeight()), dragged -> {
                    ItemStack stack = stack(dragged);
                    if (!stack.isEmpty()) drop.take().accept(stack);
                });
            }
        }) {
            // No frames for a thing that no slot takes.
            @Override public void render(Screen screen, EmiIngredient dragged, GuiGraphics gui, int mouseX, int mouseY, float delta) {
                if (!stack(dragged).isEmpty()) super.render(screen, dragged, gui, mouseX, mouseY, delta);
            }
        });

        RecipeViewer.Slot.current = new RecipeViewer() {
            @Override public String name() { return "EMI"; }
            @Override public String search() { return EmiApi.getSearchText(); }
            @Override public boolean typing() { return EmiApi.isSearchFocused(); }
            @Override public void search(String text) { EmiApi.setSearchText(text); }
        };
    }

    /** A click on the drawing of a machine shows its recipes. EMI has no areas for that, as JEI has. */
    private static void clicked(ScreenEvent.MouseButtonPressed.Pre e) {
        if (e.getButton() != 0 || !(e.getScreen() instanceof SyncedScreen<?> screen)) return;
        Rect2i at = RecipePages.drawing(screen.getMenu());
        if (at == null || !at.contains((int) e.getMouseX() - screen.getGuiLeft(), (int) e.getMouseY() - screen.getGuiTop())) return;
        EmiApi.displayRecipeCategory(screen.getMenu() instanceof LithographyMenu ? lithographyPage : recoveryPage);
        e.setCanceled(true);
    }

    /**
     * What a filter slot is given for a thing out of the list: for a fluid its bucket, which the server reads the fluid from,
     * or the marked stack of a fluid that has none. Empty for anything else.
     */
    private static ItemStack stack(EmiIngredient dragged) {
        List<EmiStack> stacks = dragged.getEmiStacks();
        if (stacks.isEmpty()) return ItemStack.EMPTY;
        if (!(stacks.getFirst().getKey() instanceof Fluid fluid)) return stacks.getFirst().getItemStack();
        return fluid.getBucket() != Items.AIR ? new ItemStack(fluid.getBucket())
                : Keys.in(Minecraft.getInstance().level.registryAccess()).shown(ResKey.fluid(BuiltInRegistries.FLUID.getKey(fluid).toString()));
    }

    /** Named with the same text as the JEI pages, so both viewers read alike. */
    private static EmiRecipeCategory category(String name, ItemLike icon) {
        return new EmiRecipeCategory(Siliconics.id(name), EmiStack.of(icon)) {
            @Override public Component getName() { return Component.translatable("jei.siliconics." + name); }
        };
    }

    private static void info(EmiRegistry registry, String name, MachineBlock.Machine<?> machine) { info(registry, name, machine.block().get()); }
    /** The slash tells EMI that no data pack holds this page. Without it EMI marks the page as faulty. */
    private static void info(EmiRegistry registry, String name, ItemLike thing) {
        registry.addRecipe(new EmiInfoRecipe(List.of(EmiStack.of(thing)), List.of(Component.translatable("jei.siliconics.info." + name)), Siliconics.id("/info/" + name)));
    }

    private static EmiIngredient counted(net.minecraft.world.item.crafting.Ingredient ingredient, int count) { return EmiIngredient.of(ingredient, count); }

    // ------------------------------------------------------------------ pages
    private static final class Lithography extends BasicEmiRecipe {
        // The same places as on the screen of the machine, with the top left of its drawing at LEFT, 0.
        private static final int LEFT = 19;
        private final RecipeHolder<LithographyRecipe> holder;

        Lithography(EmiRecipeCategory category, RecipeHolder<LithographyRecipe> holder) {
            super(category, holder.id(), 140, 76);
            this.holder = holder;
            LithographyRecipe r = holder.value();
            inputs.add(counted(r.input().ingredient(), r.input().count()));
            r.second().ifPresent(p -> inputs.add(counted(p.ingredient(), p.count())));
            catalysts.add(EmiStack.of(r.mask().value()));
            outputs.add(EmiStack.of(r.result()));
        }

        @Override public RecipeHolder<?> getBackingRecipe() { return holder; }

        @Override public void addWidgets(WidgetHolder widgets) {
            LithographyRecipe r = holder.value();
            widgets.addDrawable(0, 0, 140, 76, (gui, mouseX, mouseY, delta) ->
                    Diagram.LITHOGRAPHY.draw(new GuiGraphicsExtractor(gui, mouseX, mouseY), LEFT, 0, RecipePages.progress(r.ticks())));
            // EMI places a slot by its frame, JEI by the item inside it.
            widgets.addSlot(inputs.getFirst(), LEFT - 19, 1);
            if (inputs.size() > 1) widgets.addSlot(inputs.get(1), LEFT - 19, 36);
            widgets.addSlot(catalysts.getFirst(), LEFT + 37, 0).catalyst(true);
            widgets.addSlot(outputs.getFirst(), LEFT + 103, 36).recipeContext(this);
            widgets.addText(RecipePages.cost(r.energy(), r.ticks()), 0, 58, TEXT, false);
            if (r.clean()) widgets.addText(Component.translatable("jei.siliconics.lithography.clean"), 0, 67, TEXT, false);
        }
    }

    private static final class Recovery extends BasicEmiRecipe {
        private static final int LEFT = 18;
        private final RecipeHolder<RecoveryRecipe> holder;
        private final EmiIngredient made;

        Recovery(EmiRecipeCategory category, RecipeHolder<RecoveryRecipe> holder) {
            super(category, holder.id(), 144, 60);
            this.holder = holder;
            RecoveryRecipe r = holder.value();
            EmiIngredient broken = EmiIngredient.of(r.input());
            inputs.add(broken);
            for (RecoveryRecipe.Material m : r.materials()) inputs.add(counted(m.item(), m.count()));
            if (r.repairs()) {
                outputs.addAll(broken.getEmiStacks());
                made = broken;
            } else {
                int all = r.results().stream().mapToInt(RecoveryRecipe.Result::weight).sum();
                for (RecoveryRecipe.Result one : r.results()) outputs.add(EmiStack.of(one.item()).setChance((float) one.weight() / all));
                made = EmiIngredient.of(outputs);
            }
        }

        @Override public RecipeHolder<?> getBackingRecipe() { return holder; }

        @Override public void addWidgets(WidgetHolder widgets) {
            RecoveryRecipe r = holder.value();
            widgets.addDrawable(0, 0, 144, 60, (gui, mouseX, mouseY, delta) ->
                    Diagram.BENCH.draw(new GuiGraphicsExtractor(gui, mouseX, mouseY), LEFT, 0, RecipePages.progress(r.ticks())));
            widgets.addSlot(inputs.getFirst(), LEFT - 18, 7);
            for (int i = 0; i < RecoveryBenchEntity.MATERIALS; i++) {
                EmiIngredient material = i + 1 < inputs.size() ? inputs.get(i + 1) : EmiStack.EMPTY;
                widgets.addSlot(material, LEFT + 18 + 20 * i, 29);
            }
            widgets.addSlot(made, LEFT + 108, 7).recipeContext(this);
            widgets.addText(RecipePages.cost((long) r.ticks() * NasFeature.BENCH_FE.get(), r.ticks()), 0, 51, TEXT, false);
        }
    }

    // ------------------------------------------------------------------ terminals
    /** Puts a recipe into a crafting terminal, or writes it down in a pattern terminal, as the JEI plug-in does. */
    private static final class TerminalHandler implements EmiRecipeHandler<TerminalMenu> {
        /** Not {@code EmiPlayerInventory.of}, which asks the handler of the open screen, and that is this one. */
        @Override public EmiPlayerInventory getInventory(AbstractContainerScreen<TerminalMenu> screen) {
            return new EmiPlayerInventory(Minecraft.getInstance().player.getInventory().items.stream().map(EmiStack::of).toList());
        }
        @Override public boolean supportsRecipe(EmiRecipe recipe) { return true; }

        @Override public boolean canCraft(EmiRecipe recipe, EmiCraftContext<TerminalMenu> context) { return refusal(recipe, context, false) == null; }

        @Override public boolean craft(EmiRecipe recipe, EmiCraftContext<TerminalMenu> context) {
            if (refusal(recipe, context, true) != null) return false;
            Minecraft.getInstance().setScreen(context.getScreen());
            return true;
        }

        @Override public List<ClientTooltipComponent> getTooltip(EmiRecipe recipe, EmiCraftContext<TerminalMenu> context) {
            Transfer.Refusal refusal = refusal(recipe, context, false);
            return refusal == null ? List.of() : List.of(ClientTooltipComponent.create(refusal.why().getVisualOrderText()));
        }

        private static Transfer.@Nullable Refusal refusal(EmiRecipe recipe, EmiCraftContext<TerminalMenu> context, boolean doTransfer) {
            var player = Minecraft.getInstance().player;
            if (player == null) return null;
            boolean crafting = recipe.getCategory() == VanillaEmiRecipeCategories.CRAFTING;
            return Transfer.run(context.getScreenHandler(), shown(recipe.getInputs()), shown(new ArrayList<>(recipe.getOutputs())), player,
                    context.getAmount() > 1, doTransfer, crafting);
        }

        private static List<Transfer.Shown> shown(List<? extends EmiIngredient> slots) {
            List<Transfer.Shown> out = new ArrayList<>();
            for (EmiIngredient slot : slots) {
                List<ItemStack> items = new ArrayList<>();
                FluidStack fluid = FluidStack.EMPTY;
                for (EmiStack s : slot.getEmiStacks()) {
                    if (s.getKey() instanceof Fluid f && fluid.isEmpty()) fluid = new FluidStack(f.builtInRegistryHolder(), (int) Math.min(Integer.MAX_VALUE, s.getAmount()), s.getComponentChanges());
                    else if (!s.getItemStack().isEmpty()) items.add(s.getItemStack().copyWithCount((int) Math.max(1, Math.min(Integer.MAX_VALUE, slot.getAmount()))));
                }
                ResAmount chemical = Transfer.chemical(slot.getEmiStacks().stream().map(EmiStack::getKey));
                out.add(new Transfer.Shown(items, fluid, chemical == null ? null : new ResAmount(chemical.key(), Math.max(1, slot.getAmount()))));
            }
            return out;
        }
    }
}

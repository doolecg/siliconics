package dev.siliconics.neoforge.compat;

import dev.siliconics.Siliconics;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.RecoveryRecipe;
import java.util.Collection;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Shows in JEI what the recovery bench repairs and what it makes of broken parts. */
@JeiPlugin
public final class RecoveryJei implements IModPlugin {
    static IRecipeHolderType<RecoveryRecipe> type() { return IRecipeType.create(NasFeature.RECOVERY.get()); }

    @Override public Identifier getPluginUid() { return Siliconics.id("recovery"); }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper()));
    }
    private static Collection<RecipeHolder<RecoveryRecipe>> shown = List.of();
    @Override public void registerRecipes(IRecipeRegistration registration) {
        shown = RecoveryRecipe.received();
        registration.addRecipes(type(), List.copyOf(shown));
    }
    /** Adds the recipes that were not here yet when JEI asked. */
    static void arrived(IRecipeManager recipes) {
        List<RecipeHolder<RecoveryRecipe>> late = RecoveryRecipe.received().stream().filter(r -> !shown.contains(r)).toList();
        shown = RecoveryRecipe.received();
        if (!late.isEmpty()) recipes.addRecipes(type(), late);
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) { registration.addCraftingStation(type(), NasFeature.BENCH.block().get()); }

    private static final class Category implements IRecipeCategory<RecipeHolder<RecoveryRecipe>> {
        // The same places as on the screen of the bench, with the top left of its drawing at LEFT, 0.
        private static final int LEFT = 18;
        private final IDrawable icon;

        Category(IGuiHelper gui) { icon = gui.createDrawableItemLike(NasFeature.BENCH.block().get()); }

        @Override public IRecipeType<RecipeHolder<RecoveryRecipe>> getRecipeType() { return type(); }
        @Override public Component getTitle() { return Component.translatable("jei.siliconics.recovery"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 144; }
        @Override public int getHeight() { return 60; }

        @Override public void setRecipe(IRecipeLayoutBuilder layout, RecipeHolder<RecoveryRecipe> holder, IFocusGroup focuses) {
            RecoveryRecipe r = holder.value();
            List<ItemStack> broken = r.input().items().map(ItemStack::new).toList();
            layout.addInputSlot(LEFT - 17, 8).setStandardSlotBackground().addItemStacks(broken);
            for (int i = 0; i < RecoveryBenchEntity.MATERIALS; i++) {
                var slot = layout.addInputSlot(LEFT + 19 + 20 * i, 30).setStandardSlotBackground();
                if (i >= r.materials().size()) continue;
                RecoveryRecipe.Material m = r.materials().get(i);
                slot.addItemStacks(m.item().items().map(item -> new ItemStack(item, m.count())).toList());
            }
            var out = layout.addOutputSlot(LEFT + 109, 8).setStandardSlotBackground();
            if (r.repairs()) {
                out.addItemStacks(broken);
                return;
            }
            out.addItemStacks(r.results().stream().map(one -> new ItemStack(one.item())).toList());
            int all = r.results().stream().mapToInt(RecoveryRecipe.Result::weight).sum();
            out.addRichTooltipCallback((slot, tip) -> slot.getDisplayedItemStack().ifPresent(shown -> r.results().stream().filter(one -> shown.is(one.item()))
                    .findFirst().ifPresent(one -> tip.add(Component.translatable("jei.siliconics.recovery.chance", Math.round(100.0 * one.weight() / all))))));
        }

        @Override public void draw(RecipeHolder<RecoveryRecipe> holder, IRecipeSlotsView slots, GuiGraphicsExtractor g, double mouseX, double mouseY) {
            Diagram.BENCH.draw(g, LEFT, 0, LithographyJei.progress(holder.value().ticks()));
        }

        @Override public void createRecipeExtras(IRecipeExtrasBuilder extras, RecipeHolder<RecoveryRecipe> holder, IFocusGroup focuses) {
            int ticks = holder.value().ticks();
            extras.addText(LithographyJei.cost((long) ticks * NasFeature.BENCH_FE.get(), ticks), 144, 9).setPosition(0, 51);
        }
    }
}

package dev.siliconics.forge.compat;

import dev.siliconics.Siliconics;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.nas.RecoveryBenchEntity;
import dev.siliconics.nas.RecoveryRecipe;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.RecipeHolder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Shows in JEI what the recovery bench repairs and what it makes of broken parts. */
@JeiPlugin
public final class RecoveryJei implements IModPlugin {
    private static final RecipeType<RecoveryRecipe> TYPE = RecipeType.create(Siliconics.ID, "recovery", RecoveryRecipe.class);
    static RecipeType<RecoveryRecipe> type() { return TYPE; }

    @Override public ResourceLocation getPluginUid() { return Siliconics.id("recovery"); }
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper()));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) { registration.addRecipes(type(), RecoveryRecipe.all(Minecraft.getInstance().level).stream().map(RecipeHolder::value).toList()); }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) { registration.addRecipeCatalysts(type(), NasFeature.BENCH.block().get()); }

    private static final class Category implements IRecipeCategory<RecoveryRecipe> {
        // The same places as on the screen of the bench, with the top left of its drawing at LEFT, 0.
        private static final int LEFT = 18;
        private final IDrawable icon;

        Category(IGuiHelper gui) { icon = gui.createDrawableItemLike(NasFeature.BENCH.block().get()); }

        @Override public RecipeType<RecoveryRecipe> getRecipeType() { return type(); }
        @Override public Component getTitle() { return Component.translatable("jei.siliconics.recovery"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 144; }
        @Override public int getHeight() { return 60; }

        @Override public void setRecipe(IRecipeLayoutBuilder layout, RecoveryRecipe r, IFocusGroup focuses) {
            List<ItemStack> broken = Arrays.stream(r.input().getItems()).map(ItemStack::copy).toList();
            layout.addInputSlot(LEFT - 17, 8).setStandardSlotBackground().addItemStacks(broken);
            for (int i = 0; i < RecoveryBenchEntity.MATERIALS; i++) {
                var slot = layout.addInputSlot(LEFT + 19 + 20 * i, 30).setStandardSlotBackground();
                if (i >= r.materials().size()) continue;
                RecoveryRecipe.Material m = r.materials().get(i);
                slot.addItemStacks(Arrays.stream(m.item().getItems()).map(item -> item.copyWithCount(m.count())).toList());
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

        @Override public void draw(RecoveryRecipe r, IRecipeSlotsView slots, GuiGraphics gui, double mouseX, double mouseY) {
            GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, (int) mouseX, (int) mouseY);
            Diagram.BENCH.draw(g, LEFT, 0, RecipePages.progress(r.ticks()));
        }

        @Override public void createRecipeExtras(IRecipeExtrasBuilder extras, RecoveryRecipe r, IFocusGroup focuses) {
            int ticks = r.ticks();
            extras.addText(RecipePages.cost((long) ticks * NasFeature.BENCH_FE.get(), ticks), 144, 9).setPosition(0, 51);
        }
    }
}

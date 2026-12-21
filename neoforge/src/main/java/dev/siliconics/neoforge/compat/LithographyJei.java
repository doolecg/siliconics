package dev.siliconics.neoforge.compat;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.making.LithographyRecipe;
import dev.siliconics.making.Making;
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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Shows the lithography recipes in JEI. JEI finds this class by its annotation, so nothing loads it without JEI. */
@JeiPlugin
public final class LithographyJei implements IModPlugin {
    /** Made when asked for, because the game's recipe type does not exist before registration. */
    static RecipeType<RecipeHolder<LithographyRecipe>> type() { return RecipeType.createFromVanilla(Making.RECIPE_TYPE.get()); }

    @Override public ResourceLocation getPluginUid() { return Siliconics.id("lithography"); }

    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(type(), List.copyOf(LithographyRecipe.all(Minecraft.getInstance().level)));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(type(), Making.LITHOGRAPHY.block().get());
    }

    private static final class Category implements IRecipeCategory<RecipeHolder<LithographyRecipe>> {
        private final IDrawable icon;

        Category(IGuiHelper gui) { icon = gui.createDrawableItemLike(Making.LITHOGRAPHY.block().get()); }

        @Override public RecipeType<RecipeHolder<LithographyRecipe>> getRecipeType() { return type(); }
        @Override public Component getTitle() { return Component.translatable("jei.siliconics.lithography"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 140; }
        @Override public int getHeight() { return 76; }

        // The same places as on the screen of the machine, with the top left of its drawing at LEFT, 0.
        private static final int LEFT = 19;

        @Override public void setRecipe(IRecipeLayoutBuilder layout, RecipeHolder<LithographyRecipe> holder, IFocusGroup focuses) {
            LithographyRecipe r = holder.value();
            layout.addInputSlot(LEFT - 18, 2).setStandardSlotBackground()
                    .addItemStacks(Arrays.stream(r.input().ingredient().getItems()).map(i -> i.copyWithCount(r.input().count())).toList());
            r.second().ifPresent(p -> layout.addInputSlot(LEFT - 18, 37).setStandardSlotBackground()
                    .addItemStacks(Arrays.stream(p.ingredient().getItems()).map(i -> i.copyWithCount(p.count())).toList()));
            layout.addSlot(mezz.jei.api.recipe.RecipeIngredientRole.CATALYST, LEFT + 38, 1).setStandardSlotBackground().addItemStack(new ItemStack(r.mask()));
            layout.addOutputSlot(LEFT + 104, 37).setStandardSlotBackground().addItemStack(r.result());
        }

        @Override public void draw(RecipeHolder<LithographyRecipe> holder, IRecipeSlotsView slots, GuiGraphics gui, double mouseX, double mouseY) {
            GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, (int) mouseX, (int) mouseY);
            Diagram.LITHOGRAPHY.draw(g, LEFT, 0, progress(holder.value().ticks()));
        }

        @Override public void createRecipeExtras(IRecipeExtrasBuilder extras, RecipeHolder<LithographyRecipe> holder, IFocusGroup focuses) {
            LithographyRecipe r = holder.value();
            extras.addText(cost(r.energy(), r.ticks()), 140, 9).setPosition(0, 58);
            if (r.clean()) extras.addText(Component.translatable("jei.siliconics.lithography.clean"), 140, 9).setPosition(0, 67);
        }
    }

    static Component cost(long energy, int ticks) { return Component.translatable("jei.siliconics.cost", Text.count(energy), Text.number(ticks / 20.0)); }

    /** How far work that takes so many ticks has come, over and over, so a page shows the machine at its own speed. */
    static double progress(int ticks) {
        long whole = ticks * 50L;
        return (Util.getMillis() % whole + 1) / (double) whole;
    }
}

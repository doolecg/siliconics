package dev.siliconics.neoforge.compat;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.client.terminal.RecipeViewer;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.making.LithographyMenu;
import dev.siliconics.making.Making;
import dev.siliconics.nas.RecoveryMenu;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.sensor.Sensing;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.helpers.IPlatformFluidHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** JEI finds this class by its annotation, so without JEI nothing ever loads it. */
@JeiPlugin
public final class SiliconicsJei implements IModPlugin {
    @Override public Identifier getPluginUid() { return Siliconics.id("jei"); }

    /** Machines whose work is not a list of recipes get a page that says what they do. */
    @Override public void registerRecipes(IRecipeRegistration registration) {
        info(registration, "generator", Making.GENERATOR);
        info(registration, "matter_condenser", Quantum.CONDENSER);
        info(registration, "scanner", Quantum.SCANNER);
        info(registration, "replicator", Quantum.REPLICATOR);
        info(registration, "world_loader", Pockets.LOADER);
        info(registration, "quantum_sensor", Sensing.SENSOR);
        registration.addIngredientInfo(Pockets.ORE_DISK.get(), Component.translatable("jei.siliconics.info.ore_disk"));
        registration.addIngredientInfo(Pockets.FLUID_DISK.get(), Component.translatable("jei.siliconics.info.fluid_disk"));
        registration.addIngredientInfo(Pockets.GROWTH_DISK.get(), Component.translatable("jei.siliconics.info.growth_disk"));
        registration.addIngredientInfo(Pockets.JUMP_DISK.get(), Component.translatable("jei.siliconics.info.jump_disk"));
        registration.addIngredientInfo(Pockets.MOB_DISK.get(), Component.translatable("jei.siliconics.info.mob_disk"));
    }
    private static void info(IRecipeRegistration registration, String name, MachineBlock.Machine<?> machine) {
        registration.addIngredientInfo(machine.block().get(), Component.translatable("jei.siliconics.info." + name));
    }

    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        var helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(new CraftingTransfer(helper), RecipeTypes.CRAFTING);
        registration.addUniversalRecipeTransferHandler(new ProcessingTransfer(helper));
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        var fluids = registration.getJeiHelpers().getPlatformFluidHelper();
        registration.addGenericGuiContainerHandler(SyncedScreen.class, new IGuiContainerHandler<SyncedScreen<?>>() {
            /** A slot that shows a fluid is that fluid to the viewer, not the bucket in it. */
            @Override public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(IClickableIngredientFactory factory, SyncedScreen<?> screen, double mouseX, double mouseY) {
                Slot slot = screen.slotAt(mouseX, mouseY);
                ResKey key = slot == null ? null : Keys.marked(slot.getItem());
                return key == null ? Optional.empty() : fluid(factory, fluids, key, new Rect2i(screen.window().getX() + slot.x, screen.window().getY() + slot.y, 16, 16));
            }
            @Override public List<Rect2i> getGuiExtraAreas(SyncedScreen<?> screen) { return screen.covered(); }
            /** A click on the drawing of a machine shows its recipes. */
            @Override public Collection<IGuiClickableArea> getGuiClickableAreas(SyncedScreen<?> screen, double mouseX, double mouseY) {
                if (screen.getMenu() instanceof LithographyMenu) return List.of(IGuiClickableArea.createBasic(77, 42, 31, 34, LithographyJei.type()));
                if (screen.getMenu() instanceof RecoveryMenu) return List.of(IGuiClickableArea.createBasic(72, 23, 28, 28, RecoveryJei.type()));
                return List.of();
            }
        });
        // JEI asks this one for every subclass of the screen as well.
        registration.addGhostIngredientHandler(SyncedScreen.class, new IGhostIngredientHandler<SyncedScreen>() {
            @Override public <I> List<Target<I>> getTargetsTyped(SyncedScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
                ItemStack stack = stack(ingredient);
                if (stack.isEmpty()) return List.of();
                // Through the raw type the list would lose what it holds.
                SyncedScreen<?> known = screen;
                return known.drops().stream().<Target<I>>map(drop -> new Target<I>() {
                    @Override public Rect2i getArea() { return drop.area(); }
                    @Override public void accept(I dropped) { drop.take().accept(stack); }
                }).toList();
            }
            @Override public void onComplete() {}
        });
    }

    private static <T> Optional<IClickableIngredient<T>> fluid(IClickableIngredientFactory factory, IPlatformFluidHelper<T> fluids, ResKey key, Rect2i area) {
        var patch = Keys.in(Minecraft.getInstance().level.registryAccess()).patch(key);
        T fluid = fluids.create(Keys.fluid(key).builtInRegistryHolder(), fluids.bucketVolume(), patch == null ? DataComponentPatch.EMPTY : patch);
        return factory.createBuilder(fluids.getFluidIngredientType(), fluid).buildWithArea(area);
    }

    /**
     * What a filter slot is given for a thing out of the list: for a fluid its bucket, which the server reads the fluid from,
     * or the marked stack of a fluid that has none. Empty for anything else.
     */
    private static ItemStack stack(ITypedIngredient<?> ingredient) {
        return ingredient.getItemStack()
                .or(() -> JeiFluids.of(ingredient).map(fluid -> BuiltInRegistries.ITEM.getOptional(fluid.getBucket()).filter(i -> i != Items.AIR).map(ItemStack::new)
                        .orElseGet(() -> Keys.in(Minecraft.getInstance().level.registryAccess()).shown(ResKey.fluid(BuiltInRegistries.FLUID.getKey(fluid).toString())))))
                .orElse(ItemStack.EMPTY);
    }

    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        var filter = runtime.getIngredientFilter();
        RecipeViewer.Slot.current = new RecipeViewer() {
            @Override public String search() { return filter.getFilterText(); }
            @Override public void search(String text) { filter.setFilterText(text); }
            @Override public boolean typing() { return runtime.getIngredientListOverlay().hasKeyboardFocus(); }
            @Override public void recipesArrived() {
                LithographyJei.arrived(runtime.getRecipeManager());
                RecoveryJei.arrived(runtime.getRecipeManager());
            }
        };
    }

    @Override public void onRuntimeUnavailable() { RecipeViewer.Slot.current = null; }
}

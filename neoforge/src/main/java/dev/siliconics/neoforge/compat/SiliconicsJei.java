package dev.siliconics.neoforge.compat;

import dev.siliconics.Siliconics;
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
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** JEI finds this class by its annotation, so without JEI nothing ever loads it. */
@JeiPlugin
public final class SiliconicsJei implements IModPlugin {
    @Override public ResourceLocation getPluginUid() { return Siliconics.id("jei"); }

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
        registration.addGenericGuiContainerHandler(SyncedScreen.class, new IGuiContainerHandler<SyncedScreen<?>>() {
            @Override public List<Rect2i> getGuiExtraAreas(SyncedScreen<?> screen) { return screen.covered(); }
            /** A click on the drawing of a machine shows its recipes. */
            @Override public Collection<IGuiClickableArea> getGuiClickableAreas(SyncedScreen<?> screen, double mouseX, double mouseY) {
                if (screen.getMenu() instanceof LithographyMenu) return List.of(IGuiClickableArea.createBasic(77, 42, 31, 34, LithographyJei.type()));
                if (screen.getMenu() instanceof RecoveryMenu) return List.of(IGuiClickableArea.createBasic(72, 23, 28, 28, RecoveryJei.type()));
                return List.of();
            }
        });
    }

    @Override public void onRuntimeAvailable(IJeiRuntime runtime) {
        var filter = runtime.getIngredientFilter();
        RecipeViewer.Slot.current = new RecipeViewer() {
            @Override public String search() { return filter.getFilterText(); }
            @Override public void search(String text) { filter.setFilterText(text); }
        };
    }

    @Override public void onRuntimeUnavailable() { RecipeViewer.Slot.current = null; }
}

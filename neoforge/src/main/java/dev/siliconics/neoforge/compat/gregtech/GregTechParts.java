package dev.siliconics.neoforge.compat.gregtech;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntCircuitIngredient;
import com.gregtechceu.gtceu.api.recipe.lookup.ingredient.MapIngredientTypeManager;
import com.gregtechceu.gtceu.api.recipe.lookup.ingredient.item.ItemStackMapIngredient;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.data.item.GTItems;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** The parts that a GregTech multiblock can be built with. They exist only with GregTech there, so this class is named only then. */
public final class GregTechParts {
    private GregTechParts() {}

    static final GTRegistrate PARTS = GTRegistrate.create(Siliconics.ID);

    /** Call while the mod is made, before anything is registered. */
    public static void install(IEventBus bus) {
        // It would add them to the search tab, which already takes them from ours, and the game stops at the second one.
        PARTS.defaultCreativeTab((ResourceKey<CreativeModeTab>) null);
        PARTS.registerEventListeners(bus);
        List<MachineDefinition> made = new ArrayList<>();
        // GregTech makes its materials and machines when the first registry is filled. We come after it, as the order in our mods.toml says: any earlier, what a hull is made of is not there.
        bus.addListener((RegisterEvent e) -> {
            if (!made.isEmpty()) return;
            made.add(part("stocking_bus", StockingBus::new, PartAbility.IMPORT_ITEMS));
            made.add(part("stocking_hatch", StockingHatch::new, PartAbility.IMPORT_FLUIDS));
        });
        Reg.tab(out -> made.forEach(m -> out.accept(m.asStack())));
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(GregTechParts::circuits));
    }

    /**
     * GregTech 7.0.2 forgot to tell its recipe search about circuits, so no machine finds a recipe that needs one, and setting a circuit
     * is of no use. This is the line it added later (its change 3612). A GregTech that has it is left alone.
     */
    private static void circuits() {
        if (!MapIngredientTypeManager.getFrom(IntCircuitIngredient.circuit(1).getCustomIngredient(), ItemRecipeCapability.CAP).isEmpty()) return;
        MapIngredientTypeManager.registerMapIngredient(IntCircuitIngredient.class, circuit ->
                List.of(new ItemStackMapIngredient(GTItems.PROGRAMMED_CIRCUIT.asStack(), circuit.toVanilla())));
    }

    private static MachineDefinition part(String name, Function<IMachineBlockEntity, MetaMachine> make, PartAbility ability) {
        return PARTS.machine(name, MachineDefinition::new, make, MetaMachineBlock::new, MetaMachineItem::new, PartEntity::new)
                .tier(GTValues.EV).rotationState(RotationState.ALL).abilities(ability)
                .colorOverlayTieredHullModel(Siliconics.id("block/" + name)).modelProperty(Stock.ACTIVE, false)
                .tooltips(Component.translatable("block.siliconics." + name + ".hint")).register();
    }
}

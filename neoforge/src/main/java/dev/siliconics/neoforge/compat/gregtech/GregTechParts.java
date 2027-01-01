package dev.siliconics.neoforge.compat.gregtech;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.data.pack.GTDynamicDataPack;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;

/** The parts that a GregTech multiblock can be built with. They exist only with GregTech there, so this class is named only then. */
public final class GregTechParts {
    private GregTechParts() {}

    private static final GTRegistrate PARTS = GTRegistrate.create(Siliconics.ID);
    static {
        // It would add them to the search tab, which already takes them from ours, and the game stops at the second one.
        PARTS.defaultCreativeTab((ResourceKey<CreativeModeTab>) null);
    }

    public static final MachineEntry<MachineDefinition> BUS = PARTS.machine("stocking_bus", StockingBus::new)
            .tier(GTValues.EV).rotationState(RotationState.ALL).abilities(PartAbility.IMPORT_ITEMS)
            .colorOverlayTieredHullModel(Siliconics.id("block/stocking_bus")).modelProperty(GTMachineModelProperties.IS_ACTIVE, false)
            .tooltips(Component.translatable("block.siliconics.stocking_bus.hint")).register();
    public static final MachineEntry<MachineDefinition> HATCH = PARTS.machine("stocking_hatch", StockingHatch::new)
            .tier(GTValues.EV).rotationState(RotationState.ALL).abilities(PartAbility.IMPORT_FLUIDS)
            .colorOverlayTieredHullModel(Siliconics.id("block/stocking_hatch")).modelProperty(GTMachineModelProperties.IS_ACTIVE, false)
            .tooltips(Component.translatable("block.siliconics.stocking_hatch.hint")).register();

    /** Call while the mod is made, before anything is registered. */
    public static void install() {
        // GregTech makes what its machines drop, but only hands it out for the mods in this list.
        GTDynamicDataPack.addNamespace(Siliconics.ID);
        Reg.tab(out -> {
            out.accept(BUS.asStack());
            out.accept(HATCH.asStack());
        });
    }
}

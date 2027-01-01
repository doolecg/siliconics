package dev.siliconics.forge.compat.gregtech;

import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.eventbus.api.IEventBus;

/** The parts that a GregTech multiblock can be built with. They exist only with GregTech there, so this class is named only then. */
public final class GregTechParts {
    private GregTechParts() {}

    /** Call while the mod is made, before anything is registered. */
    public static void install(IEventBus bus) {
        GTRegistrate parts = GTRegistrate.create(Siliconics.ID);
        // It would add them to the search tab, which already takes them from ours, and the game stops at the second one.
        parts.defaultCreativeTab((ResourceKey<CreativeModeTab>) null);
        parts.registerEventListeners(bus);
        List<MachineDefinition> made = new ArrayList<>();
        // GregTech takes new machines only while it says so.
        bus.addGenericListener(MachineDefinition.class, (GTCEuAPI.RegisterEvent<ResourceLocation, MachineDefinition> e) -> {
            made.add(part(parts, "stocking_bus", StockingBus::new, PartAbility.IMPORT_ITEMS));
            made.add(part(parts, "stocking_hatch", StockingHatch::new, PartAbility.IMPORT_FLUIDS));
        });
        Reg.tab(out -> made.forEach(m -> out.accept(m.asStack())));
    }

    private static MachineDefinition part(GTRegistrate parts, String name, Function<IMachineBlockEntity, MetaMachine> make, PartAbility ability) {
        return parts.machine(name, MachineDefinition::new, make, MetaMachineBlock::new, MetaMachineItem::new, PartEntity::new)
                .tier(GTValues.EV).rotationState(RotationState.ALL).abilities(ability)
                .colorOverlayTieredHullModel(Siliconics.id("block/" + name)).modelProperty(GTMachineModelProperties.IS_ACTIVE, false)
                .tooltips(Component.translatable("block.siliconics." + name + ".hint")).register();
    }
}

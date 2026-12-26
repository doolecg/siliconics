package dev.siliconics.energy;

import com.mojang.serialization.Codec;
import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Large stores of energy: battery banks, which join up into one store, and the capacitor, which gives back all it holds in one burst. */
public final class Energy {
    private Energy() {}

    private static Config.Option<Long> fe(String name, long standard, String comment) { return Config.number("energy." + name, standard, 1, 1_000_000_000_000L, comment); }

    public static final Config.Option<Long>
            BANK_FE = fe("bankFe", 20_000_000, "FE one battery bank holds."),
            BANK_RATE = fe("bankBlockFePerTick", 20_000, "FE one battery bank takes in and gives out each tick at most. Banks that join add theirs up."),
            ADVANCED_BANK_FE = fe("advancedBankFe", 160_000_000, "FE one advanced battery bank holds."),
            ADVANCED_BANK_RATE = fe("advancedBankBlockFePerTick", 160_000, "FE one advanced battery bank takes in and gives out each tick at most. Banks that join add theirs up."),
            CAPACITOR_FE = fe("capacitorFe", 4_000_000, "FE one capacitor holds."),
            CAPACITOR_RATE = fe("capacitorFePerTick", 40_000, "FE a capacitor takes from a power cable each tick. It can give all it holds at once.");

    /** FE in a store that was picked up. */
    public static final Reg.Entry<DataComponentType<Long>> CHARGE = Reg.component("charge", Codec.LONG, ByteBufCodecs.VAR_LONG);

    public static final Reg.Entry<BankBlock> BANK = bank("battery_bank", BANK_FE, () -> Energy.BANK_TYPE.get()),
            ADVANCED_BANK = bank("advanced_battery_bank", ADVANCED_BANK_FE, () -> Energy.ADVANCED_BANK_TYPE.get());
    public static final Reg.Entry<StoreBlock> CAPACITOR = Reg.bareBlock("capacitor", p -> new StoreBlock(p, () -> Energy.CAPACITOR_TYPE.get(), Block.box(1, 0, 1, 15, 16, 15)), () -> MachineBlock.steel().noOcclusion());
    static { item("capacitor", CAPACITOR, CAPACITOR_FE); }
    public static final Reg.Entry<BlockEntityType<BankEntity>> BANK_TYPE = Reg.entity("battery_bank", (pos, state) -> new BankEntity(BankTier.BASIC, pos, state), BANK),
            ADVANCED_BANK_TYPE = Reg.entity("advanced_battery_bank", (pos, state) -> new BankEntity(BankTier.ADVANCED, pos, state), ADVANCED_BANK);
    public static final Reg.Entry<BlockEntityType<CapacitorEntity>> CAPACITOR_TYPE = Reg.entity("capacitor", CapacitorEntity::new, CAPACITOR);
    public static final Reg.Entry<MenuType<StoreMenu>> MENU = Reg.menu("energy_store", StoreMenu::new);
    public static final Reg.Entry<MenuType<BankMenu>> BANK_MENU = Reg.menu("power_bank", BankMenu::new);

    static final Reg.Entry<RecipeSerializer<TransmuteRecipe>> UPGRADE = Reg.add(Registries.RECIPE_SERIALIZER, "upgrade", UpgradeRecipe::serializer);

    private static Reg.Entry<BankBlock> bank(String name, Config.Option<Long> holds, Supplier<BlockEntityType<?>> type) {
        Reg.Entry<BankBlock> block = Reg.bareBlock(name, p -> new BankBlock(p, type), MachineBlock::steel);
        item(name, block, holds);
        return block;
    }
    private static void item(String name, Reg.Entry<? extends Block> block, Config.Option<Long> holds) {
        Reg.item(name, p -> new StoreItem(block.get(), p.useBlockDescriptionPrefix(), holds));
    }

    /** Loads this class, so that its blocks and settings are in their lists in time. */
    public static void register() {}
}

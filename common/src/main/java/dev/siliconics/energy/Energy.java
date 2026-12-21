package dev.siliconics.energy;

import com.mojang.serialization.Codec;
import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Large stores of energy: the battery bank, which holds much, and the capacitor, which gives it back in one burst. */
public final class Energy {
    private Energy() {}

    private static Config.Option<Long> fe(String name, long standard, String comment) { return Config.number("energy." + name, standard, 1, 1_000_000_000_000L, comment); }

    public static final Config.Option<Long>
            BANK_FE = fe("bankFe", 20_000_000, "FE one battery bank holds."),
            BANK_RATE = fe("bankFePerTick", 10_000, "FE a battery bank takes from a power cable each tick, and the most it gives back."),
            CAPACITOR_FE = fe("capacitorFe", 4_000_000, "FE one capacitor holds."),
            CAPACITOR_RATE = fe("capacitorFePerTick", 40_000, "FE a capacitor takes from a power cable each tick. It can give all it holds at once.");

    /** FE in a store that was picked up. */
    public static final Reg.Entry<DataComponentType<Long>> CHARGE = Reg.component("charge", Codec.LONG, ByteBufCodecs.VAR_LONG);

    public static final Reg.Entry<StoreBlock> BANK = store("battery_bank", false), CAPACITOR = store("capacitor", true);
    public static final Reg.Entry<BlockEntityType<EnergyStore>> BANK_TYPE = Reg.entity("battery_bank", (pos, state) -> new EnergyStore(pos, state, false), BANK),
            CAPACITOR_TYPE = Reg.entity("capacitor", (pos, state) -> new EnergyStore(pos, state, true), CAPACITOR);
    public static final Reg.Entry<MenuType<StoreMenu>> MENU = Reg.menu("energy_store", StoreMenu::new);

    private static Reg.Entry<StoreBlock> store(String name, boolean burst) {
        Reg.Entry<StoreBlock> block = Reg.bareBlock(name, p -> new StoreBlock(p, burst ? () -> Energy.CAPACITOR_TYPE.get() : () -> Energy.BANK_TYPE.get(), burst ? Block.box(1, 0, 1, 15, 16, 15) : null),
                () -> burst ? MachineBlock.steel().noOcclusion() : MachineBlock.steel());
        Reg.item(name, p -> new StoreItem(block.get(), p.useBlockDescriptionPrefix(), burst));
        return block;
    }

    /** Loads this class, so that its blocks and settings are in their lists in time. */
    public static void register() {}
}

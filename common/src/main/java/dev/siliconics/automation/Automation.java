package dev.siliconics.automation;

import dev.siliconics.Config;
import dev.siliconics.Reg;
import dev.siliconics.platform.Platform;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.GraphCodecs;
import java.util.Map;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.item.component.ItemContainerContents;

/** Port plates, the cards that go in them, the fabricator, the memory reader, the card holder, the config stick and the cable cover. */
public final class Automation {
    /** Jobs, world ports and machine cards count fluids by this. A fluid card has its own limit. */
    public static final Config.Option<Integer> FLUID = Config.number("cards.fluidPerMove", 250, 1, 64_000, "Thousandths of a bucket that jobs, world ports and machine cards move where they would move one item.");
    static final Config.Option<Integer>
            ITEMS_MOST = Config.number("cards.itemsPerRun", 96, 1, 1_000_000, "Items a card with four modules moves in one run. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that."),
            FLUID_MOST = Config.number("cards.fluidPerRun", 12_000, 1, 1_000_000_000, "Thousandths of a bucket a fluid card with four modules moves in one run. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that."),
            SPEED_TICKS = Config.number("cards.ticksPerSpeedModule", 1, 0, 20, "Ticks each speed module takes off the wait between two runs of a busy world card or machine card."),
            PROGRAM = Config.number("tasks.itemsPerTick", 64, 1, 65_536, "Items a scheduled task of a computer moves in one tick at most. For fluids it is this many times cards.fluidPerMove.");
    static final Config.Option<Long>
            POWER_MOST = Config.number("cards.powerPerTick", 153_600L, 96, 1_000_000_000_000L, "FE a power card with four modules moves each tick. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that."),
            ADVANCED_POWER_MOST = Config.number("cards.advancedPowerPerTick", 2_000_000L, 96, 1_000_000_000_000L, "FE an advanced power card with four modules moves each tick. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that.");
    public static final Config.Option<Integer> FEED = Config.number("plate.feedFePerTick", 1_000, 1, 1_000_000, "FE per tick a plate gives its block from a power cable.");

    public static final Reg.Entry<DataComponentType<CardSettings>> SETTINGS = Reg.component("card_settings", CardSettings.CODEC, ByteBufCodecs.fromCodecWithRegistries(CardSettings.CODEC));
    public static final Reg.Entry<DataComponentType<ItemContainerContents>> MODULES = Reg.component("card_modules", ItemContainerContents.CODEC, ItemContainerContents.STREAM_CODEC);
    public static final Reg.Entry<DataComponentType<ItemContainerContents>> STICKS = Reg.component("card_sticks", ItemContainerContents.CODEC, ItemContainerContents.STREAM_CODEC);
    public static final Reg.Entry<DataComponentType<Map<ResKey, Long>>> TRAY_CONTENTS =
            Reg.component("tray_contents", GraphCodecs.AMOUNTS, ByteBufCodecs.fromCodecWithRegistries(GraphCodecs.AMOUNTS));
    public static final Reg.Entry<DataComponentType<PortPlate.Kept>> PLATE_CARDS = Reg.component("plate_cards", PortPlate.Kept.CODEC, ByteBufCodecs.fromCodecWithRegistries(PortPlate.Kept.CODEC));
    public static final Reg.Entry<DataComponentType<ConfigStick.Copy>> COPY = Reg.component("card_copy", ConfigStick.Copy.CODEC, ByteBufCodecs.fromCodecWithRegistries(ConfigStick.Copy.CODEC));
    public static final Reg.Entry<DataComponentType<ItemContainerContents>> HELD = Reg.component("card_holder", ItemContainerContents.CODEC, ItemContainerContents.STREAM_CODEC);

    public static final PartKind PLATE = PartKind.add("port_plate", PortPlate::new);
    public static final Reg.Entry<Item> BLANK_CARD = Reg.item("blank_card");
    public static final Reg.Entry<CardItem> ITEM_CARD = card("item_card", CardKind.ITEM), FLUID_CARD = card("fluid_card", CardKind.FLUID),
            POWER_CARD = card("power_card", CardKind.POWER), ADVANCED_POWER_CARD = card("advanced_power_card", CardKind.POWER), REDSTONE_CARD = card("redstone_card", CardKind.REDSTONE),
            MACHINE_CARD = card("machine_card", CardKind.MACHINE), WORLD_CARD = card("world_card", CardKind.WORLD);
    public static final Reg.Entry<Item> SPEED_MODULE = Reg.item("speed_module"), EFFICIENCY_MODULE = Reg.item("efficiency_module"), STACK_MODULE = Reg.item("stack_module"),
            FUZZY_MODULE = Reg.item("fuzzy_module"), EXTRA_FILTER_MODULE = Reg.item("extra_filter_module");
    /** Only GregTech gives it something to do, so only then is it in the creative tab. It is always registered, as servers and players must agree on the items. */
    public static final Reg.Entry<Item> CIRCUIT_MODULE = Reg.hiddenItem("circuit_module", Item::new);
    static {
        Reg.tab(out -> { if (Platform.GET.modLoaded("gtceu")) out.accept(new ItemStack(CIRCUIT_MODULE.get())); });
    }
    /** What is written on a filter item. */
    public static final Reg.Entry<DataComponentType<Filter>> FILTER = Reg.component("filter", Filter.CODEC, ByteBufCodecs.fromCodecWithRegistries(Filter.CODEC));
    public static final Reg.Entry<FilterItem> LIST_FILTER = Reg.item("list_filter", p -> new FilterItem(p, false)), ADVANCED_FILTER = Reg.item("advanced_filter", p -> new FilterItem(p, true));
    public static final Reg.Entry<ConfigStick> CONFIG_STICK = Reg.item("config_stick", p -> new ConfigStick(p.stacksTo(1)));
    public static final Reg.Entry<CardHolder> CARD_HOLDER = Reg.item("card_holder", p -> new CardHolder(p.stacksTo(1)));
    public static final Reg.Entry<CableCover> COVER = Reg.item("cable_cover", CableCover::new);
    public static final MachineBlock.Machine<Fabricator> FABRICATOR = MachineBlock.machine("fabricator", Fabricator::new, false, Shapes.block());
    public static final MachineBlock.Machine<MemoryReader> MEMORY_READER = MachineBlock.machine("memory_reader", MemoryReader::new, false, null);

    public static final Reg.Entry<StorageInterface.InterfaceBlock> STORAGE_INTERFACE = Reg.block("storage_interface", p -> new StorageInterface.InterfaceBlock(p, () -> Automation.STORAGE_INTERFACE_ENTITY.get()), MachineBlock::steel);
    public static final Reg.Entry<BlockEntityType<StorageInterface>> STORAGE_INTERFACE_ENTITY = Reg.entity("storage_interface", StorageInterface::new, STORAGE_INTERFACE);

    public static final Reg.Entry<MenuType<PlateMenu>> PLATE_MENU = Reg.menu("port_plate", PlateMenu::new);
    public static final Reg.Entry<MenuType<FilterMenu>> FILTER_MENU = Reg.menu("filter", FilterMenu::new);
    public static final Reg.Entry<MenuType<FabricatorMenu>> FABRICATOR_MENU = Reg.menu("fabricator", FabricatorMenu::new);
    public static final Reg.Entry<MenuType<MemoryReaderMenu>> MEMORY_READER_MENU = Reg.menu("memory_reader", MemoryReaderMenu::new);
    public static final Reg.Entry<MenuType<CardHolderMenu>> HOLDER_MENU = Reg.menu("card_holder", CardHolderMenu::new);

    private Automation() {}

    private static Reg.Entry<CardItem> card(String name, CardKind kind) { return Reg.item(name, p -> new CardItem(p, kind)); }

    static boolean isModule(ItemStack stack) {
        return stack.is(SPEED_MODULE.get()) || stack.is(STACK_MODULE.get()) || stack.is(FUZZY_MODULE.get()) || stack.is(EXTRA_FILTER_MODULE.get()) || stack.is(CIRCUIT_MODULE.get()) || FilterItem.is(stack);
    }

    public static void register() {
        RecipeFiles.register();
        Laying.plate = () -> PLATE;
        CableEntity.coverItem = () -> new ItemStack(COVER.get());
    }
}

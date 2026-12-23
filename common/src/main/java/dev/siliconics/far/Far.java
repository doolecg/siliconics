package dev.siliconics.far;

import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.computer.HardwareItem;
import dev.siliconics.core.radio.RadioSettings;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Radio relays and entangled links: the two ways to join networks without a cable. */
public final class Far {
    /** How often relays and links look at the world again, in ticks. */
    static final int CLOCK = 20;

    static final Config.Option<Double> RAIN = Config.number("radio.rainFactor", RadioSettings.DEFAULT.rainFactor(), 0, 1, "Share of its speed that a radio link keeps while it rains at either dish.");
    static final Config.Option<Double> THUNDER = Config.number("radio.thunderFactor", RadioSettings.DEFAULT.thunderFactor(), 0, 1, "Share of its speed that a radio link keeps in a thunderstorm.");
    static final Config.Option<Integer> RELAYS = Config.number("radio.relaysPerPlayer", RadioSettings.DEFAULT.relaysPerPlayer(), 0, 1_000, "Relay computers that may keep chunks loaded for each player.");
    static final Config.Option<Integer> MAX_DISTANCE = Config.number("link.maxDistance", 0, 0, 60_000_000, "Largest distance in blocks between an entangled link or a jump pad and its target. 0 sets no limit.");
    static final Config.Option<Boolean> OTHER_DIMENSIONS = Config.flag("link.otherDimensions", true, "Whether entangled links and jump pads may reach into other dimensions.");
    static final Config.Option<Double> GB_PER_QUBIT = Config.number("link.gbPerQubit", 1.0, 0.001, 1_000, "Speed in Gb that each qubit gives to two networks joined by entangled links.");

    public static final Reg.Entry<Item> RADIO_BASIC = Reg.item("radio_card_basic", HardwareItem::new);
    public static final Reg.Entry<Item> RADIO_ADVANCED = Reg.item("radio_card_advanced", HardwareItem::new);

    static final Reg.Entry<DishBlock> DISH = Reg.block("dish", p -> new DishBlock(p, () -> Far.dishEntity.get()), () -> MachineBlock.steel().noOcclusion());
    static final Reg.Entry<BlockEntityType<DishEntity>> dishEntity = Reg.entity("dish", DishEntity::new, DISH);
    public static final Reg.Entry<MenuType<DishMenu>> DISH_MENU = Reg.menu("dish", DishMenu::new);

    static final Reg.Entry<LinkBlock> LINK = Reg.block("entangled_link", p -> new LinkBlock(p, () -> Far.linkEntity.get()), () -> MachineBlock.steel().noOcclusion());
    static final Reg.Entry<BlockEntityType<LinkEntity>> linkEntity = Reg.entity("entangled_link", LinkEntity::new, LINK);
    static final Reg.Entry<LinkTool> TOOL = Reg.item("link_tool", p -> new LinkTool(p.stacksTo(1)));

    private Far() {}

    public static void register() {
        LinkTool.register();
        Hooks.SERVER_TICK.add(server -> { if (server.getTickCount() % CLOCK == 0) Relays.tick(server); });
        Hooks.SERVER_STARTED.add(Relays::started);
        Hooks.SERVER_STOPPING.add(server -> Relays.stopping());
    }
}

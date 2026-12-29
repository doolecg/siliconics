package dev.siliconics.security;

import dev.siliconics.Hooks;
import dev.siliconics.Reg;
import dev.siliconics.cable.PartKind;
import dev.siliconics.mc.MenuType;
import net.minecraft.entity.player.EntityPlayerMP;

/** Registers the rights screen, the access key and the intrusion kit. */
public final class Security {
    public static final Reg.Entry<AccessKey> ACCESS_KEY = Reg.item("access_key", p -> new AccessKey(p.stacksTo(1)));
    public static final PartKind INTRUSION_KIT = PartKind.add("intrusion_kit", IntrusionKit::new, IntrusionKitItem::new);
    public static final Reg.Entry<MenuType<AccessMenu>> ACCESS_MENU = Reg.menu("access", AccessMenu::new);
    public static final Reg.Entry<MenuType<HackMenu>> HACK_MENU = Reg.menu("hack", HackMenu::new);

    /** What using a kit in the air does, set by the feature that can reach a network from afar. True if it did something. */
    public static java.util.function.Predicate<EntityPlayerMP> airUse = player -> false;

    private Security() {}

    public static void register() {
        Protection.register();
        AccessMenu.settings();
        Hacks.register();
        Hooks.SERVER_STOPPING.add(server -> Hacks.clear());
    }
}

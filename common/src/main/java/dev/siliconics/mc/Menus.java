package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The same for windows that may not be the mod's own. */
public final class Menus {
    private Menus() {}
    public static @Nullable MenuType<?> getType(net.minecraft.inventory.Container m) { return m instanceof BaseMenu own ? own.getType() : null; }
    public static ItemStack getCarried(net.minecraft.inventory.Container m) { return m instanceof BaseMenu own ? own.getCarried() : ItemStack.EMPTY; }
    public static void setCarried(net.minecraft.inventory.Container m, ItemStack s) { if (m instanceof BaseMenu own) own.setCarried(s); }
    public static void clicked(net.minecraft.inventory.Container m, int slot, int button, ClickType input, EntityPlayer who) { m.slotClick(slot, button, input, who); }
    public static void setByPlayer(Slot slot, ItemStack now, ItemStack before) { slot.putStack(now); }
}

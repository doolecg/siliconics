package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** What newer versions can do with an inventory. */
public final class Containers {
    private Containers() {}
    public static void dropContents(World level, BlockPos pos, IInventory box) { InventoryHelper.dropInventoryItems(level, pos, box); }
    public static void dropContents(World level, BlockPos pos, NonNullList<ItemStack> items) { for (ItemStack s : items) dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), s); }
    public static void dropItemStack(World level, double x, double y, double z, ItemStack stack) { if (!stack.isEmpty()) InventoryHelper.spawnItemStack(level, x, y, z, stack); }
    public static int countItem(IInventory box, Item item) {
        int n = 0;
        for (int i = 0; i < box.getSizeInventory(); i++) if (box.getStackInSlot(i).getItem() == item) n += box.getStackInSlot(i).getCount();
        return n;
    }
    public static int maxStackSize(IInventory box, ItemStack stack) { return Math.min(box.getInventoryStackLimit(), stack.getMaxStackSize()); }
    /** Whether a block entity is still in its place, and the player near enough. */
    public static boolean stillValidBlockEntity(TileEntity e, EntityPlayer player) {
        return e.getWorld() != null && !e.isInvalid() && e.getWorld().getTileEntity(e.getPos()) == e && player.world == e.getWorld() && Players.canInteractWithBlock(player, e.getPos(), 4);
    }
}

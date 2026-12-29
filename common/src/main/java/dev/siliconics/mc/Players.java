package dev.siliconics.mc;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** What newer versions can do with a player. */
public final class Players {
    private Players() {}
    public static Component displayName(EntityPlayer p) { return Component.of(p.getDisplayName()); }
    public static boolean canInteractWithBlock(EntityPlayer p, BlockPos pos, double more) {
        double reach = p.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue() + more;
        Vec3d eye = p.getPositionEyes(1);
        double x = Math.max(Math.max(pos.getX() - eye.x, eye.x - pos.getX() - 1), 0), y = Math.max(Math.max(pos.getY() - eye.y, eye.y - pos.getY() - 1), 0), z = Math.max(Math.max(pos.getZ() - eye.z, eye.z - pos.getZ() - 1), 0);
        return x * x + y * y + z * z < reach * reach;
    }
    public static boolean contains(InventoryPlayer inv, Predicate<ItemStack> that) {
        for (int i = 0; i < inv.getSizeInventory(); i++) if (that.test(inv.getStackInSlot(i))) return true;
        return false;
    }
    /** Into the inventory, or to the ground when that is full. */
    public static void giveBack(InventoryPlayer inv, ItemStack stack) { if (!stack.isEmpty()) inv.placeItemBackInInventory(inv.player.world, stack); }
    public static void displayClientMessage(EntityPlayer p, Component text, boolean aboveBar) { p.sendStatusMessage(text.vanilla(), aboveBar); }
    public static void sendSystemMessage(EntityPlayer p, Component text) { p.sendMessage(text.vanilla()); }
    /** Whether the game's own protection lets this player change that block. */
    public static boolean mayInteract(EntityPlayerMP p, World level, BlockPos pos) { return level.isBlockModifiable(p, pos); }
    /** A right click on a block, as the game does it for a player. */
    public static EnumActionResult useItemOn(net.minecraft.server.management.PlayerInteractionManager by, EntityPlayerMP p, World level, ItemStack stack, EnumHand hand, BlockHitResult hit) {
        Vec3d in = hit.getLocation().subtract(new Vec3d(hit.getBlockPos()));
        return by.processRightClickBlock(p, level, stack, hand, hit.getBlockPos(), hit.getDirection(), (float) in.x, (float) in.y, (float) in.z);
    }
    public static void openMenu(EntityPlayerMP p, MenuProvider menu) { dev.siliconics.platform.Platform.GET.openMenu(p, menu, buf -> {}); }
    public static void setRespawnPosition(EntityPlayerMP p, ResourceKey<World> level, BlockPos pos, float yaw, boolean forced, boolean tell) {
        Integer n = Levels.number(level);
        if (n != null) p.setSpawnChunk(pos, forced, n);
    }
    public static boolean teleportTo(EntityPlayerMP p, WorldServer level, double x, double y, double z, Set<?> relative, float yaw, float pitch) {
        return Entities.changeDimension(p, new DimensionTransition(level, new Vec3d(x, y, z), Vec3d.ZERO, yaw, pitch, DimensionTransition.DO_NOTHING)) != null;
    }
    /** Who is in this dimension now. */
    public static List<EntityPlayerMP> in(WorldServer level) { return level.playerEntities.stream().filter(EntityPlayerMP.class::isInstance).map(EntityPlayerMP.class::cast).toList(); }
}

package dev.siliconics.cable;

import dev.siliconics.block.HandTool;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.security.Protection;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;

/** Steel sleeve around a bundle. */
public final class Conduit extends HandTool {
    public Conduit(ItemProperties properties) { super(properties); }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        if (!(context.getLevel().getTileEntity(context.getClickedPos()) instanceof CableEntity c) || c.conduit() || c.framed() || c.strands().isEmpty()) return EnumActionResult.PASS;
        if (!context.getLevel().isRemote) {
            // A conduit hides the cables and shields them, so only those who may rewire them put it on.
            if (context.getPlayer() instanceof EntityPlayerMP p && !Protection.mayRewire(p, c)) {
                Players.displayClientMessage(p, Component.translatable("siliconics.refused.rewire"), true);
                return EnumActionResult.SUCCESS;
            }
            c.conduit(true);
            if (context.getPlayer() == null || !context.getPlayer().isCreative()) stack.shrink(1);
        }
        return EnumActionResult.SUCCESS;
    }
}

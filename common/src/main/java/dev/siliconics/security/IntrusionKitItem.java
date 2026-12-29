package dev.siliconics.security;

import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.PartKind;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.UseOnContext;
import java.util.function.Supplier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

/** Clips the kit on a cable. Unlike other parts it needs no right to rewire, and it starts a break-in at once. */
final class IntrusionKitItem extends HandTool {
    private final Supplier<PartKind> kind;

    IntrusionKitItem(ItemProperties properties, Supplier<PartKind> kind) { super(properties); this.kind = kind; }

    /** Used in the air, the kit tries to break in over whatever reaches this far. */
    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        return player instanceof EntityPlayerMP p && Security.airUse.test(p) ? EnumActionResult.SUCCESS : EnumActionResult.PASS;
    }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() == null || !(context.getLevel().getTileEntity(context.getClickedPos()) instanceof CableEntity cable)) return EnumActionResult.PASS;
        CableEntity.Target t = cable.target(context.getPlayer());
        // A kit that is there already answers the click itself.
        if (t != null && t.part() != null && t.part().kind == kind.get()) return EnumActionResult.PASS;
        if (!(context.getPlayer() instanceof EntityPlayerMP player)) return EnumActionResult.SUCCESS;
        String problem = Hacks.plant(player, cable, t, context.getClickedFace());
        if (problem != null) Players.displayClientMessage(player, Component.translatable(problem), true);
        else if (!player.isCreative()) stack.shrink(1);
        return EnumActionResult.SUCCESS;
    }
}

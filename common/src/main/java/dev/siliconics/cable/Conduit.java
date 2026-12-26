package dev.siliconics.cable;

import dev.siliconics.block.HandTool;
import dev.siliconics.security.Protection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/** Steel sleeve around a bundle. */
public final class Conduit extends HandTool {
    public Conduit(Properties properties) { super(properties); }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        if (!(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof CableEntity c) || c.conduit() || c.framed() || c.strands().isEmpty()) return InteractionResult.PASS;
        if (!context.getLevel().isClientSide()) {
            // A conduit hides the cables and shields them, so only those who may rewire them put it on.
            if (context.getPlayer() instanceof ServerPlayer p && !Protection.mayRewire(p, c)) {
                p.displayClientMessage(Component.translatable("siliconics.refused.rewire"), true);
                return InteractionResult.SUCCESS;
            }
            c.conduit(true);
            if (context.getPlayer() == null || !context.getPlayer().isCreative()) stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }
}

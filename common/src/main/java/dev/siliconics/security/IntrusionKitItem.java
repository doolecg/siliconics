package dev.siliconics.security;

import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.PartKind;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Clips the kit on a cable. Unlike other parts it needs no right to rewire, and it starts a break-in at once. */
final class IntrusionKitItem extends HandTool {
    private final Supplier<PartKind> kind;

    IntrusionKitItem(Properties properties, Supplier<PartKind> kind) { super(properties); this.kind = kind; }

    /** Used in the air, the kit tries to break in over whatever reaches this far. */
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        return player instanceof ServerPlayer p && Security.airUse.test(p) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        if (context.getPlayer() == null || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof CableEntity cable)) return InteractionResult.PASS;
        CableEntity.Target t = cable.target(context.getPlayer());
        // A kit that is there already answers the click itself.
        if (t != null && t.part() != null && t.part().kind == kind.get()) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        String problem = Hacks.plant(player, cable, t, context.getClickedFace());
        if (problem != null) player.displayClientMessage(Component.translatable(problem), true);
        else if (!player.isCreative()) stack.shrink(1);
        return InteractionResult.SUCCESS;
    }
}

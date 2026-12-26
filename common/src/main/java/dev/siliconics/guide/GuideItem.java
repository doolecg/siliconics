package dev.siliconics.guide;

import net.minecraft.world.item.ItemStack;
import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public final class GuideItem extends Item {
    public GuideItem(Properties properties) { super(properties); }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) Guide.open.accept(null);
        return InteractionResult.SUCCESS;
    }
}

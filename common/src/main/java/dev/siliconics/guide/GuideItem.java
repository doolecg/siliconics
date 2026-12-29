package dev.siliconics.guide;

import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Results;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

public final class GuideItem extends BaseItem {
    public GuideItem(ItemProperties properties) { super(properties); }

    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        if (level.isRemote) Guide.open.accept(null);
        return EnumActionResult.SUCCESS;
    }
}

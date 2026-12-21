package dev.siliconics.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.siliconics.rack.Rack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The crafter block has no player and fires no event, so what a rack unit holds would be lost when it is used up. It comes out
 * with the other things a recipe leaves.
 */
@Mixin(CrafterBlock.class)
abstract class CrafterBlockMixin {
    @ModifyExpressionValue(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;getRemainingItems(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/core/NonNullList;"))
    private NonNullList<ItemStack> siliconics$contents(NonNullList<ItemStack> left, BlockState state, ServerLevel level, BlockPos pos, @Local CraftingInput input) {
        NonNullList<ItemStack> all = NonNullList.create();
        all.addAll(left);
        for (ItemStack used : input.items()) for (ItemStack held : Rack.inside(used, level.registryAccess())) if (!held.isEmpty()) all.add(held.copy());
        return all;
    }
}

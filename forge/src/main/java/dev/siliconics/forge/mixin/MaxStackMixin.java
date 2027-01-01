package dev.siliconics.forge.mixin;

import dev.siliconics.mc.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A stack that says it stacks less than its item does, such as a unit that holds things. */
@Mixin(ItemStack.class)
abstract class MaxStackMixin {
    @Inject(method = "getMaxStackSize", at = @At("HEAD"), cancellable = true)
    private void siliconics$fewer(CallbackInfoReturnable<Integer> answer) {
        Integer most = ((ItemStack) (Object) this).get(DataComponents.MAX_STACK_SIZE);
        if (most != null) answer.setReturnValue(most);
    }
}

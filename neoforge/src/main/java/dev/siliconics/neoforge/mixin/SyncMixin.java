package dev.siliconics.neoforge.mixin;

import com.lowdragmc.lowdraglib.syncdata.TypedPayloadRegistries;
import com.lowdragmc.lowdraglib.syncdata.payload.ObjectTypedPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * GregTech 7 sends what a machine looks like through LDLib 1.0.35.a, which fills one and the same object for every machine.
 * A packet is only read or written later, so of two machines that change in one tick both got the look of the second. A part
 * of a multiblock then has the look of its controller, and nothing of it is drawn. Here each gets an object of its own.
 */
@Pseudo
@Mixin(targets = "com.lowdragmc.lowdraglib.syncdata.accessor.ObjectTypedPayloadAccessor", remap = false)
abstract class SyncMixin {
    // Not required, so that a version of that mod which changed the method is left alone and does not stop the game.
    @Inject(method = "createEmpty()Lcom/lowdragmc/lowdraglib/syncdata/payload/ObjectTypedPayload;", at = @At("RETURN"), cancellable = true, require = 0)
    private void siliconics$own(CallbackInfoReturnable<ObjectTypedPayload<?>> made) {
        if (TypedPayloadRegistries.create(made.getReturnValue().getType()) instanceof ObjectTypedPayload<?> own) made.setReturnValue(own);
    }
}

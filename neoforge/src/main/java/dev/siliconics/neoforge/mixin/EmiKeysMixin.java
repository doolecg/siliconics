package dev.siliconics.neoforge.mixin;

import dev.siliconics.client.KeyBinds;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** EMI reads keys and buttons before the screen or any event does, so a key of ours is asked for here first. */
@Pseudo
@Mixin(targets = "dev.emi.emi.screen.EmiScreenManager", remap = false)
public abstract class EmiKeysMixin {
    @Inject(method = "keyPressed(III)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void siliconics$key(int key, int scancode, int modifiers, CallbackInfoReturnable<Boolean> back) {
        if (Minecraft.getInstance().screen instanceof KeyBinds.Shortcuts screen && screen.shortcut(new KeyEvent(key, scancode, modifiers))) back.setReturnValue(true);
    }

    @Inject(method = "mouseClicked(DDI)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void siliconics$button(double x, double y, int button, CallbackInfoReturnable<Boolean> back) {
        if (Minecraft.getInstance().screen instanceof KeyBinds.Shortcuts screen && screen.shortcut(new MouseButtonEvent(x, y, button))) back.setReturnValue(true);
    }
}

package dev.siliconics.mc;

import net.minecraft.client.gui.toasts.GuiToast;
import net.minecraft.client.gui.toasts.IToast;

/** A message in the corner of the screen. */
public interface Toast extends IToast {
    /** Whether it stays. */
    boolean render(GuiGraphics g, GuiToast toasts, long shownMs);
    Object getToken();
    default int width() { return 160; }
    default int height() { return 32; }
    @Override default Object getType() { return getToken(); }
    @Override default Visibility draw(GuiToast toasts, long shownMs) { return render(new GuiGraphics(), toasts, shownMs) ? Visibility.SHOW : Visibility.HIDE; }
}

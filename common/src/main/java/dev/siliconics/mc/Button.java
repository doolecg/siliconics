package dev.siliconics.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;

/** A button in the game's own look, for its own screens. */
public final class Button extends AbstractWidget {
    private final GuiButton look;
    private final Runnable press;
    public Button(int x, int y, int width, int height, Component label, Runnable press) {
        super(x, y, width, height, label);
        look = new GuiButton(0, x, y, width, height, label.coded());
        this.press = press;
    }
    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) { look.enabled = active; look.drawButton(Minecraft.getMinecraft(), mouseX, mouseY, partialTick); }
    @Override public void onClick(double mouseX, double mouseY) { press.run(); }
}

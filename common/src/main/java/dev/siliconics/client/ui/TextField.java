package dev.siliconics.client.ui;

import dev.siliconics.mc.Component;
import dev.siliconics.mc.EditBox;
import dev.siliconics.mc.GuiGraphics;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import net.minecraft.client.Minecraft;

/** The game's text box in the look of the mod, as high as a button. */
public final class TextField extends EditBox {
    public TextField(int x, int y, int w, Component label) {
        super(Minecraft.getMinecraft().fontRenderer, x, y, w, Layout.BUTTON, label);
        setTextColor(Theme.TEXT);
        setTextColorUneditable(Theme.MUTED);
    }

    @Override public void setHint(Component hint) { super.setHint(hint.copy().withColor(Theme.MUTED)); }

    @Override public void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        if (!isVisible()) return;
        Theme.draw(g, "search_box", getX(), getY(), getWidth(), getHeight());
        if (isFocused()) g.outline(getX(), getY(), getWidth(), getHeight(), Theme.WARN);
        super.renderWidget(gui, mouseX, mouseY, partialTick);
    }
}

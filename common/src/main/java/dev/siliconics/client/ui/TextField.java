package dev.siliconics.client.ui;

import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** The game's text box in the look of the mod, as high as a button. */
public final class TextField extends EditBox {
    public TextField(int x, int y, int w, Component label) {
        super(Minecraft.getInstance().font, x, y, w, Layout.BUTTON, label);
        setTextColor(Theme.TEXT);
        setTextColorUneditable(Theme.MUTED);
        // So that the game does not draw its own frame. The text is put back where it is inside one.
        setBordered(false);
    }

    @Override public void onClick(double mouseX, double mouseY) { super.onClick(mouseX - 4, mouseY); }
    @Override public int getInnerWidth() { return getWidth() - 8; }
    @Override public void setHint(Component hint) { super.setHint(hint.copy().withStyle(s -> s.withColor(Theme.MUTED))); }

    @Override public void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        if (!isVisible()) return;
        Theme.draw(g, "search_box", getX(), getY(), getWidth(), getHeight());
        if (isFocused()) g.outline(getX(), getY(), getWidth(), getHeight(), Theme.WARN);
        int x = getX(), y = getY();
        setX(x + 4);
        setY(y + (getHeight() - 8) / 2);
        super.renderWidget(gui, mouseX, mouseY, partialTick);
        setX(x);
        setY(y);
    }
}

package dev.siliconics.client.ui;

import dev.siliconics.menu.Layout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** The game's text box in the look of the mod, as high as a button. */
public final class TextField extends EditBox {
    public TextField(int x, int y, int w, Component label) {
        super(Minecraft.getInstance().font, x, y, w, Layout.BUTTON, label);
        setTextColor(Theme.TEXT);
        setTextColorUneditable(Theme.MUTED);
    }

    /** False, so that the game does not draw its own frame. The text stays where it is inside one. */
    @Override public boolean isBordered() { return false; }
    @Override public int getInnerWidth() { return getWidth() - 8; }
    @Override public void setHint(Component hint) { super.setHint(hint.copy().withColor(Theme.MUTED)); }

    @Override public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (!isVisible()) return;
        Theme.draw(g, "search_box", getX(), getY(), getWidth(), getHeight());
        if (isFocused()) g.outline(getX(), getY(), getWidth(), getHeight(), Theme.WARN);
        super.extractWidgetRenderState(g, mouseX, mouseY, partialTick);
    }
}

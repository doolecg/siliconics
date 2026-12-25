package dev.siliconics.mc;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;

/** A field for several lines without the frame, the scroll bar and the count of letters round it. Newer lines have a setting for that. */
public final class PlainTextBox extends MultiLineEditBox {
    public PlainTextBox(Font font, int x, int y, int width, int height, Component hint, Component name) { super(font, x, y, width, height, hint, name); }
    @Override protected void renderBackground(GuiGraphics g) {}
    @Override protected void renderDecorations(GuiGraphics g) {}
}

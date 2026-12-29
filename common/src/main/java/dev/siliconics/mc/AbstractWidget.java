package dev.siliconics.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundHandler;

/** A thing with a place in a window that is drawn and can be clicked. */
public abstract class AbstractWidget implements GuiEventListener {
    private int x, y;
    protected int width, height;
    private Component message;
    private boolean hovered, focused;
    public boolean active = true, visible = true;

    protected AbstractWidget(int x, int y, int width, int height, Component message) { this.x = x; this.y = y; this.width = width; this.height = height; this.message = message; }

    public final void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (!visible) return;
        hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height && !g.cut(mouseX, mouseY);
        renderWidget(g, mouseX, mouseY, partialTick);
    }
    protected abstract void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick);

    public int getX() { return x; }
    public void setX(int to) { x = to; }
    public int getY() { return y; }
    public void setY(int to) { y = to; }
    public int getWidth() { return width; }
    public void setWidth(int to) { width = to; }
    public int getHeight() { return height; }
    public int getRight() { return x + width; }
    public int getBottom() { return y + height; }
    public Component getMessage() { return message; }
    public void setMessage(Component to) { message = to; }
    public boolean isHovered() { return hovered; }
    public boolean isHoveredOrFocused() { return hovered || focused; }
    public boolean isActive() { return visible && active; }
    @Override public boolean isFocused() { return focused; }
    @Override public void setFocused(boolean on) { focused = on; }
    @Override public boolean isMouseOver(double mx, double my) { return isActive() && mx >= x && my >= y && mx < x + width && my < y + height; }

    public void onClick(double mouseX, double mouseY) {}
    protected void onDrag(double mouseX, double mouseY, double dx, double dy) {}
    public void playDownSound(SoundHandler sounds) { sounds.playSound(PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1)); }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || !isMouseOver(mx, my)) return false;
        playDownSound(Minecraft.getMinecraft().getSoundHandler());
        onClick(mx, my);
        return true;
    }
    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button != 0) return false;
        onDrag(mx, my, dx, dy);
        return true;
    }
}

package dev.siliconics.mc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** The window of a container. It turns the calls of 1.12.2 into those of newer versions. */
public abstract class AbstractContainerScreen<M extends net.minecraft.inventory.Container> extends GuiContainer implements MenuAccess<M> {
    protected final M menu;
    protected final Component title;
    protected final Minecraft minecraft = Minecraft.getMinecraft();
    protected FontRenderer font = minecraft.fontRenderer;
    private final Widgets widgets = new Widgets();
    private List<Slot> hidden = List.of();
    private char typed;

    protected AbstractContainerScreen(M menu, InventoryPlayer inventory, Component title) { super(menu); this.menu = menu; this.title = title; }
    @Override public M getMenu() { return menu; }

    protected void init() {}
    protected void containerTick() {}
    public void onClose() { minecraft.player.closeScreen(); }
    /** False while the window shows something else in the place of its slots. */
    protected boolean showsSlots() { return true; }
    protected <W extends GuiEventListener> W addRenderableWidget(W w) { widgets.children.add(w); return w; }
    public List<GuiEventListener> children() { return widgets.children; }
    protected void rebuildWidgets() { widgets.clear(); super.initGui(); init(); }
    public @Nullable GuiEventListener getFocused() { return widgets.focused(); }
    public void setFocused(@Nullable GuiEventListener to) { widgets.focus(to); }

    protected abstract void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY);
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTick);
    }
    protected void renderTooltip(GuiGraphics g, int x, int y) { renderHoveredToolTip(x, y); }
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) { return Screen.getTooltipFromItem(minecraft, stack); }
    protected void slotClicked(@Nullable Slot slot, int number, int button, ClickType type) { super.handleMouseClick(slot, number, button, type); }
    protected boolean hasClickedOutside(double x, double y, int left, int top, int button) { return x < left || y < top || x >= left + xSize || y >= top + ySize; }

    public boolean mouseClicked(double x, double y, int button) {
        if (widgets.clicked(x, y, button)) return true;
        try {
            super.mouseClicked((int) x, (int) y, button);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return true;
    }
    public boolean mouseReleased(double x, double y, int button) { widgets.released(x, y, button); super.mouseReleased((int) x, (int) y, button); return true; }
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (widgets.dragged(x, y, button, dx, dy)) return true;
        super.mouseClickMove((int) x, (int) y, button, 0);
        return true;
    }
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) { return widgets.scrolled(x, y, scrollX, scrollY); }
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key != Keyboard.KEY_ESCAPE && widgets.key(key, modifiers)) return true;
        if (key == Keyboard.KEY_ESCAPE || minecraft.gameSettings.keyBindInventory.isActiveAndMatches(key)) { onClose(); return true; }
        try {
            super.keyTyped(typed, key);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return true;
    }
    public boolean charTyped(char typed, int modifiers) { return widgets.typed(typed, modifiers); }

    // ------------------------------------------------------------------ as the game calls them
    @Override public final void initGui() { Keyboard.enableRepeatEvents(true); font = fontRenderer; rebuildWidgets(); }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); super.onGuiClosed(); }
    @Override public final void updateScreen() { super.updateScreen(); containerTick(); }
    @Override public final void drawScreen(int mouseX, int mouseY, float partialTick) {
        GuiGraphics g = new GuiGraphics();
        render(g, mouseX, mouseY, partialTick);
        g.finish();
    }
    @Override protected final void drawGuiContainerBackgroundLayer(float partialTick, int mouseX, int mouseY) {
        GuiGraphics g = new GuiGraphics();
        renderBg(g, partialTick, mouseX, mouseY);
        widgets.draw(g, mouseX, mouseY, partialTick);
        GlStateManager.color(1, 1, 1, 1);
        // The game draws every slot of the container after this.
        hidden = menu.inventorySlots;
        if (!showsSlots()) menu.inventorySlots = List.of();
    }
    @Override protected final void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        menu.inventorySlots = hidden;
        renderLabels(new GuiGraphics(), mouseX, mouseY);
        GlStateManager.color(1, 1, 1, 1);
    }
    @Override protected final boolean hasClickedOutside(int x, int y, int left, int top) { return hasClickedOutside(x, y, left, top, Mouse.getEventButton()); }
    @Override protected final void handleMouseClick(@Nullable Slot slot, int number, int button, ClickType type) { slotClicked(slot, number, button, type); }
    @Override protected final void mouseClicked(int x, int y, int button) { widgets.moved(x, y); mouseClicked((double) x, (double) y, button); }
    @Override protected final void mouseReleased(int x, int y, int button) { mouseReleased((double) x, (double) y, button); }
    @Override protected final void mouseClickMove(int x, int y, int button, long since) { double[] by = widgets.moved(x, y); mouseDragged(x, y, button, by[0], by[1]); }
    @Override public final void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Integer.signum(Mouse.getEventDWheel());
        if (wheel != 0) mouseScrolled(Clients.mouseX(), Clients.mouseY(), 0, wheel);
    }
    @Override protected final void keyTyped(char c, int key) {
        int held = KeyEvent.held();
        typed = c;
        keyPressed(key, 0, held);
        if (StringUtil.isAllowedChatCharacter(c) && mc.currentScreen == this) charTyped(c, held);
    }
}

package dev.siliconics.mc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** A window that is no container. It turns the calls of 1.12.2 into those of newer versions. */
public abstract class Screen extends GuiScreen {
    protected final Component title;
    protected final Minecraft minecraft = Minecraft.getMinecraft();
    protected FontRenderer font = minecraft.fontRenderer;
    private final Widgets widgets = new Widgets();
    protected Screen(Component title) { this.title = title; }

    /** Lays out the window. Called each time it is sized. */
    protected void init() {}
    public void tick() {}
    public boolean isPauseScreen() { return true; }
    public void onClose() { Clients.setScreen(minecraft, null); }
    protected <W extends GuiEventListener> W addRenderableWidget(W w) { widgets.children.add(w); return w; }
    public List<GuiEventListener> children() { return widgets.children; }
    protected void rebuildWidgets() { widgets.clear(); init(); }
    public @Nullable GuiEventListener getFocused() { return widgets.focused(); }
    public void setFocused(@Nullable GuiEventListener to) { widgets.focus(to); }

    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) { drawDefaultBackground(); }
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        widgets.draw(g, mouseX, mouseY, partialTick);
    }
    public boolean mouseClicked(double x, double y, int button) { return widgets.clicked(x, y, button); }
    public boolean mouseReleased(double x, double y, int button) { return widgets.released(x, y, button); }
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return widgets.dragged(x, y, button, dx, dy); }
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) { return widgets.scrolled(x, y, scrollX, scrollY); }
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == Keyboard.KEY_ESCAPE) { onClose(); return true; }
        return widgets.key(key, modifiers);
    }
    public boolean charTyped(char typed, int modifiers) { return widgets.typed(typed, modifiers); }

    // ------------------------------------------------------------------ as the game calls them
    @Override public final void initGui() { Keyboard.enableRepeatEvents(true); font = fontRenderer; rebuildWidgets(); }
    @Override public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }
    @Override public final void updateScreen() { tick(); }
    @Override public final boolean doesGuiPauseGame() { return isPauseScreen(); }
    @Override public final void drawScreen(int mouseX, int mouseY, float partialTick) {
        GuiGraphics g = new GuiGraphics();
        render(g, mouseX, mouseY, partialTick);
        g.finish();
    }
    @Override protected final void mouseClicked(int x, int y, int button) { mouseClicked((double) x, (double) y, button); }
    @Override protected final void mouseReleased(int x, int y, int button) { mouseReleased((double) x, (double) y, button); }
    @Override protected final void mouseClickMove(int x, int y, int button, long since) { double[] by = widgets.moved(x, y); mouseDragged(x, y, button, by[0], by[1]); }
    @Override public final void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Integer.signum(Mouse.getEventDWheel());
        if (wheel != 0) mouseScrolled(Clients.mouseX(), Clients.mouseY(), 0, wheel);
    }
    @Override protected final void keyTyped(char typed, int key) {
        int held = KeyEvent.held();
        keyPressed(key, 0, held);
        if (StringUtil.isAllowedChatCharacter(typed) && mc.currentScreen == this) charTyped(typed, held);
    }

    /** What an item says of itself when a player points at it. */
    public static List<Component> getTooltipFromItem(Minecraft mc, ItemStack stack) {
        List<Component> out = new ArrayList<>();
        for (String line : stack.getTooltip(mc.player, mc.gameSettings.advancedItemTooltips ? ITooltipFlag.TooltipFlags.ADVANCED : ITooltipFlag.TooltipFlags.NORMAL)) {
            Component words = Component.literal(line);
            out.add(out.isEmpty() ? words.withStyle(stack.getItem().getForgeRarity(stack).getColor()) : words.withStyle(TextFormatting.GRAY));
        }
        return out;
    }
}

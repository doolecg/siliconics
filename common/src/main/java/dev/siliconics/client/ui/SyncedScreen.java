package dev.siliconics.client.ui;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.block.Sides;
import dev.siliconics.block.Upgrades;
import dev.siliconics.client.sound.SoundClient;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.SlotPainter;
import dev.siliconics.mc.GuiPipeline;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Fits;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Base of every screen: a dark window with a title bar, status lights and a speaker that silences its block at the right of it, tabs on its left edge and an optional
 * drawer at its right edge. Subclasses draw in window coordinates, so 0, 0 is the top left corner of the window.
 */
public abstract class SyncedScreen<M extends SyncedMenu> extends AbstractContainerScreen<M> implements SlotPainter {
    /** A status light. Hovering shows its name and figures and clicking it opens the drawer, if the screen has one. */
    protected record Light(Component label, Supplier<Theme.Level> level, Supplier<List<Component>> figures) {}
    /** How far a box lies above the window, and its tooltip above the box. */
    private static final int BOX_DEPTH = 350, TIP_DEPTH = 200;
    private List<Component> boxLines = List.of();
    /** Lies over everything behind a box. */
    private static final int VEIL = 0xA0101114;
    protected static final int TITLE = 20, DRAWER = 118;
    private static final int LIGHT = 7;
    /** The speaker at the right end of the title bar, with the gap before it. */
    protected static final int SPEAKER = 15;

    private final List<Light> lights = new ArrayList<>();
    private final List<UiButton> buttons = new ArrayList<>();
    protected boolean drawerOpen;
    /** The map of the sides: a cell for each, laid out as a cube unfolds, with the front in the middle row. */
    private static final int CELL = 20, CELL_STEP = CELL + 2, MAP_W = 2 * Layout.MARGIN + 4 * CELL_STEP - 2, MAP_H = 2 * Layout.MARGIN + Layout.LINE + 3 * CELL_STEP - 2, IN = 0xFF58B7E0, OUT = Theme.WARN;
    private boolean sidesOpen;
    private String sidesFront = "";
    private int sidesY;
    /** Returns from a screen to the one it was opened from. */
    public static Consumer<SyncedMenu> back = menu -> {};
    private int tabs;

    protected SyncedScreen(M menu, Inventory inventory, Component title, int width, int height) {
        super(menu, inventory, title);
        imageWidth = width;
        imageHeight = height;
    }

    // The container checks shortcuts after a text widget declines the key press.
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        GuiEventListener focused = getFocused();
        if (focused != null && typing(focused) && keyCode != GLFW.GLFW_KEY_ESCAPE) {
            focused.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Whether the focused widget handles keys as text input. */
    protected boolean typing(GuiEventListener focused) { return focused instanceof EditBox box && box.canConsumeInput(); }

    /** Adds buttons, tabs and text boxes. Called each time the window is sized. */
    protected void build() {}
    /** Draws what lies under the items in the slots. */
    protected abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY);
    /** Draws what lies over the slots, and tooltips. */
    protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
    /** The number the window writes on a filled slot in place of the game's own, or null to leave it to the game. */
    protected @Nullable String slotCount(Slot slot, ItemStack stack) { return null; }
    /** True while a box lies over the window, which then does not see the pointer. */
    protected boolean boxed() { return false; }
    private int boxX, boxY, boxWide, boxHigh;
    private boolean inBox;
    /** Darkens what is there and starts a box of this size in the middle of the window. What follows is drawn from its corner, until {@link #endBox}. */
    protected final void startBox(GuiGraphicsExtractor g, int wide, int high) {
        boxX = (imageWidth - wide) / 2;
        boxY = (imageHeight - high) / 2;
        boxWide = wide;
        boxHigh = high;
        g.gui().flush();
        g.pose().pushMatrix();
        // This version sorts by depth. Items in slots lie 250 up and their numbers 300, and all of that stays under the veil.
        g.gui().pose().translate(0, 0, BOX_DEPTH);
        g.fill(0, 0, width, height, VEIL);
        inBox = true;
        toBox(g);
        Theme.window(g, 0, 0, wide, high, false);
    }
    private void toBox(GuiGraphicsExtractor g) {
        g.pose().pushMatrix();
        g.pose().translate(leftPos + boxX, topPos + boxY);
    }
    protected final void endBox(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
        if (!boxLines.isEmpty()) {
            // At once, and above the items of the box. One that waits for the end of the frame would lie under them.
            g.gui().pose().translate(0, 0, TIP_DEPTH);
            g.gui().renderComponentTooltip(font, boxLines, g.mouseX(), g.mouseY());
            boxLines = List.of();
        }
        g.pose().popMatrix();
        g.gui().flush();
        inBox = false;
    }
    /** A tooltip from inside the box, drawn when the box is closed. */
    protected final void boxTip(GuiGraphicsExtractor g, List<Component> lines) { boxLines = lines; }
    /** A place on the screen, counted from the corner of the box. */
    protected final double boxX(double x) { return x - leftPos - boxX; }
    protected final double boxY(double y) { return y - topPos - boxY; }
    protected final boolean onBox(double x, double y) { return boxX(x) >= 0 && boxX(x) < boxWide && boxY(y) >= 0 && boxY(y) < boxHigh; }
    /** What the tooltip of a filled slot says. */
    protected List<Component> slotLines(Slot slot, ItemStack stack) {
        return Keys.marked(stack) == null ? super.getTooltipFromContainerItem(stack) : List.of(Keys.in(minecraft.player.level().registryAccess()).name(stack));
    }
    /** Draws the inside of the drawer. Its top left corner is 0, 0 and it is {@link #DRAWER} wide. */
    protected void drawDrawer(GuiGraphicsExtractor g) {}
    /** 0 for a screen without a drawer. */
    protected int drawerHeight() { return 0; }
    protected Component heading() { return title; }
    /** False for a slot that {@link #draw} gives a look of its own. */
    protected boolean plain(Slot slot) { return true; }
    /** True for the screens of quantum machines, whose windows have a violet strip instead of an orange one. */
    protected boolean quantum() { return false; }

    /** A slot with a number of the window's own, or holding the mark of a fluid, is drawn here. Any other is left to the game. */
    @Override public boolean paints(GuiGraphics gui, Slot slot) {
        ItemStack stack = slot.getItem();
        String count = stack.isEmpty() ? null : slotCount(slot, stack);
        if (count == null && Keys.marked(stack) == null) return false;
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, 0, 0);
        g.pose().pushMatrix();
        // As high as the game draws what lies in a slot.
        gui.pose().translate(0, 0, 100);
        if (!FluidPicture.marked(g, stack, slot.x, slot.y)) {
            g.item(stack, slot.x, slot.y);
            g.itemDecorations(font, stack, slot.x, slot.y, "");
        }
        // Over the item, which lies higher than the slot, and still under the tooltip.
        gui.pose().translate(0, 0, 200);
        if (count != null) Theme.slotCount(g, font, count, slot.x, slot.y, 0xFFFFFFFF);
        g.pose().popMatrix();
        return true;
    }

    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        return hoveredSlot != null && hoveredSlot.getItem() == stack ? slotLines(hoveredSlot, stack) : super.getTooltipFromContainerItem(stack);
    }

    /** Nothing behind a box is under the pointer: no lit slot and no tooltip of one. */
    @Override protected boolean isHovering(int left, int top, int w, int h, double x, double y) { return !boxed() && super.isHovering(left, top, w, h, x, y); }

    /** A fluid's tooltip goes without the stack, so that nothing is said about the item that holds its mark. */
    @Override protected void renderTooltip(GuiGraphics gui, int x, int y) {
        if (boxed()) return;
        ItemStack stack = hoveredSlot == null ? ItemStack.EMPTY : hoveredSlot.getItem();
        if (hoveredSlot != null && stack.isEmpty() && menu.getCarried().isEmpty()) emptyTip(gui, hoveredSlot, x, y);
        else if (Keys.marked(stack) == null) super.renderTooltip(gui, x, y);
        else if (menu.getCarried().isEmpty()) gui.renderComponentTooltip(font, slotLines(hoveredSlot, stack), x, y);
    }

    /** What the tooltip of an empty slot says: its name, which stands above what fits, and what goes below that. Empty for a slot without a tooltip. */
    protected List<Component> emptySlot(Slot slot) { return List.of(); }

    private List<ItemStack> candidates = List.of();
    private @Nullable Slot asked;
    private Fits fits = new Fits(List.of());
    private int askedAt;
    private void emptyTip(GuiGraphics gui, Slot slot, int x, int y) {
        List<Component> lines = slot.container == menu.upgrades() ? upgradeLines(false) : emptySlot(slot);
        if (lines.isEmpty()) return;
        int now = minecraft.player.tickCount;
        // What fits can change under the pointer, such as when someone else takes the motherboard out.
        if (slot != asked || now != askedAt) {
            if (candidates.isEmpty()) candidates = Fits.candidates(minecraft.player.level().registryAccess());
            fits = Fits.of(slot, candidates);
            asked = slot;
            askedAt = now;
        }
        gui.renderTooltip(font, lines, fits.items().isEmpty() ? Optional.empty() : Optional.of(fits), x, y);
    }

    @Override protected final void init() {
        super.init();
        if (drawerOpen) {
            leftPos = Math.max(0, Math.min(leftPos, width - imageWidth - DRAWER + 2));
        }
        lights.clear();
        buttons.clear();
        tabs = 0;
        build();
        tab(tabs, Text.of("rack.back"), () -> back.accept(menu)).shown(() -> menu.back);
        button(imageWidth - Layout.WORDS - Theme.width("speaker") + 1, 7, Theme.width("speaker"), Theme.height("speaker"), Text.of("sound"), () -> { if (Sounds.SILENT.get()) SoundClient.silence(); else menu.mute(); })
                .flat(() -> Sounds.SILENT.get() || menu.muted() ? "speaker_off" : "speaker").shown(menu::speaks).usable(() -> Sounds.SILENT.get() || menu.mayMute())
                .tip(() -> List.of(Text.of(Sounds.SILENT.get() ? "sound.off" : menu.muted() ? "sound.block.off" : "sound.block.on"),
                        Text.of(Sounds.SILENT.get() ? "sound.tip" : menu.mayMute() ? "sound.block.tip" : "refused.manage").copy().withStyle(ChatFormatting.GRAY)));
    }

    protected final void light(Component label, Supplier<Theme.Level> level, Supplier<List<Component>> figures) { lights.add(new Light(label, level, figures)); }
    /** Adds a button at a place in the window. */
    protected final UiButton button(int x, int y, int w, int h, Component label, Runnable press) {
        UiButton b = new UiButton(leftPos + x, topPos + y, w, h, label, press).covered(this::boxed);
        buttons.add(b);
        return addRenderableWidget(b);
    }
    /** Adds a text box at a place in the window. */
    protected final TextField field(int x, int y, int w, Component label) { return addRenderableWidget(new TextField(leftPos + x, topPos + y, w, label)); }
    protected interface Step { long by(boolean big); }

    /** Four buttons, 86 wide in all, that lower and raise a number by a small or a large step. */
    protected final void stepper(int x, int y, LongSupplier value, Step step, LongConsumer set, BooleanSupplier shown) {
        String[] signs = {"--", "-", "+", "++"};
        for (int i = 0; i < 4; i++) {
            boolean big = i == 0 || i == 3;
            int direction = i < 2 ? -1 : 1;
            button(x + i * 22, y, 20, Layout.BUTTON, Component.literal(signs[i]), () -> set.accept(value.getAsLong() + direction * step.by(big))).shown(shown)
                    .tip(() -> List.of(Component.literal((direction < 0 ? "-" : "+") + step.by(big))));
        }
    }
    private boolean emptying;
    /** The two numbers of a store: which is filled first and which is emptied first. The button before the steps says which one they change. */
    protected final void priorities(int x, int steps, int y, LongSupplier fill, LongSupplier take, LongConsumer setFill, LongConsumer setTake, BooleanSupplier shown) {
        button(x, y, steps - x - Layout.GAP, Layout.BUTTON, Component.empty(), () -> emptying = !emptying)
                .label(() -> Text.of(emptying ? "storage.take" : "storage.fill", (emptying ? take : fill).getAsLong()))
                .tip(() -> List.of(Text.of(emptying ? "storage.take.tip" : "storage.fill.tip"), Text.of("storage.other", Text.of(emptying ? "storage.fill" : "storage.take", (emptying ? fill : take).getAsLong()))))
                .shown(shown);
        stepper(steps, y, () -> (emptying ? take : fill).getAsLong(), big -> big ? 10 : 1, to -> (emptying ? setTake : setFill).accept(to), shown);
    }
    /** A tab that opens the map of the machine's sides, on which a player sets what it does at each of them. */
    protected final void sides(int row, String front) {
        sidesFront = front;
        sidesY = TITLE + 4 + (row + 1) * 24;
        tab(row, Text.of("sides"), () -> sidesOpen = !sidesOpen).on(() -> sidesOpen).tip(() -> sidesOpen ? List.of() : List.of(Text.of("sides.tip")));
    }
    /** Adds a tab on the left edge. {@code row} 0 is the highest. */
    protected final UiButton tab(int row, Component label, Runnable press) {
        int w = Math.max(24, font.width(label) + 12);
        tabs = Math.max(tabs, row + 1);
        return button(-w + 2, TITLE + 4 + row * 24, w, Layout.TAB, label, press).tab();
    }
    /** Keeps the highest rows of the left edge free of the tab that leads back. */
    protected final void leaveRows(int rows) { tabs = Math.max(tabs, rows); }
    /** True while the pointer is in this part of the window, or of the box while that is drawn. */
    protected final boolean over(int x, int y, int w, int h) { return inBox ? isHovering(boxX + x, boxY + y, w, h) : !boxed() && isHovering(x, y, w, h); }
    private boolean isHovering(int x, int y, int w, int h) {
        var window = minecraft.getWindow();
        double mx = minecraft.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth() - leftPos,
                my = minecraft.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight() - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    /**
     * A sunken box, {@link Layout#STATUS} high, that says what a machine is doing: a light, words, and a figure at its right end.
     * The words come first: without room for both, the figure is left out. Words that are cut are shown under the pointer.
     */
    protected final void status(GuiGraphicsExtractor g, int x, int y, int w, Theme.Level light, Component words, int colour, @Nullable Component figure) {
        Theme.draw(g, "inset", x, y, w, Layout.STATUS);
        Theme.led(g, light, x + 4, y + 6);
        int left = x + 4 + 6 + Layout.GAP, room = x + w - Layout.PAD - left;
        Theme.text(g, font, Theme.fit(font, words, room), left, y + 5, colour);
        if (font.width(words) > room && over(x, y, w, Layout.STATUS)) tip(g, List.of(words));
        if (figure != null && font.width(words) + Layout.GAP + font.width(figure) <= room) Theme.textRight(g, font, figure, left + room, y + 5, Theme.TEXT);
    }
    /** A sunken box with words that may need more than one line. What does not fit in {@code lines} of them is shown under the pointer. */
    protected final void note(GuiGraphicsExtractor g, int x, int y, int w, int lines, Component words, int colour) {
        Theme.draw(g, "inset", x, y, w, Layout.note(lines));
        words(g, x + Layout.PAD, y + Layout.PAD, w - 2 * Layout.PAD, lines, words, colour);
    }
    /** The same words without a box. */
    protected final void words(GuiGraphicsExtractor g, int x, int y, int w, int lines, Component words, int colour) {
        var split = font.split(words, w);
        boolean cut = split.size() > lines;
        for (int i = 0; i < (cut ? lines - 1 : split.size()); i++) g.text(font, split.get(i), x, y + i * Layout.LINE, colour, true);
        if (!cut) return;
        String rest = font.getSplitter().splitLines(words, w, Style.EMPTY).stream().skip(lines - 1).map(FormattedText::getString).collect(Collectors.joining(" "));
        Theme.text(g, font, Theme.fit(font, Component.literal(rest), w), x, y + (lines - 1) * Layout.LINE, colour);
        if (over(x, y, w, lines * Layout.LINE)) tip(g, List.of(words));
    }
    protected final void tip(GuiGraphicsExtractor g, List<Component> lines) {
        if (inBox) boxLines = lines;
        else if (!lines.isEmpty()) g.setComponentTooltipForNextFrame(font, lines, g.mouseX(), g.mouseY());
    }

    /** Places on the screen that other windows, such as JEI's item list, must leave free. */
    public List<Rect2i> covered() {
        List<Rect2i> out = new ArrayList<>();
        for (UiButton b : buttons) if (b.visible && (b.getX() < leftPos || b.getX() + b.getWidth() > leftPos + imageWidth)) out.add(new Rect2i(b.getX(), b.getY(), b.getWidth(), b.getHeight()));
        if (drawerOpen) out.add(new Rect2i(leftPos + imageWidth - 2, topPos + TITLE + 2, DRAWER, drawerHeight()));
        if (sidesOpen) out.add(new Rect2i(leftPos + 2 - MAP_W, topPos + sidesY, MAP_W, MAP_H));
        if (menu.upgrades() != null) out.add(new Rect2i(leftPos + imageWidth, topPos + Layout.UPGRADES_Y, Layout.UPGRADES_WIDE, Layout.UPGRADES_HIGH));
        return out;
    }
    public Rect2i window() { return new Rect2i(leftPos, topPos, imageWidth, imageHeight); }
    /** The slot at a place on the screen, or null. */
    public @Nullable Slot slotAt(double x, double y) {
        if (boxed()) return null;
        for (Slot s : menu.slots) if (s.isActive() && x >= leftPos + s.x && x < leftPos + s.x + 16 && y >= topPos + s.y && y < topPos + s.y + 16) return s;
        return null;
    }
    /** A place on the screen that takes a thing dragged there, and what to do with it. */
    public record Drop(Rect2i area, Consumer<ItemStack> take) {}
    /** The places a recipe viewer may drop something on, in screen coordinates. */
    public List<Drop> drops() { return List.of(); }

    private static int cellX(Sides.Face face) { return 2 - MAP_W + Layout.MARGIN + CELL_STEP * switch (face) { case LEFT -> 0; case RIGHT -> 2; case BACK -> 3; default -> 1; }; }
    private int cellY(Sides.Face face) { return sidesY + Layout.MARGIN + Layout.LINE + CELL_STEP * switch (face) { case TOP -> 0; case BOTTOM -> 2; default -> 1; }; }
    private boolean inSides(double x, double y) { return sidesOpen && x >= leftPos + 2 - MAP_W && x < leftPos && y >= topPos + sidesY && y < topPos + sidesY + MAP_H; }
    private Sides.@Nullable Face sideAt(double x, double y) {
        if (!inSides(x, y)) return null;
        for (Sides.Face f : Sides.Face.values()) if (x - leftPos >= cellX(f) && x - leftPos < cellX(f) + CELL && y - topPos >= cellY(f) && y - topPos < cellY(f) + CELL) return f;
        return null;
    }

    private void drawSides(GuiGraphicsExtractor g) {
        Theme.draw(g, "panel_plain", 2 - MAP_W, sidesY, MAP_W + 2, MAP_H);
        Theme.text(g, font, Text.of("sides"), 2 - MAP_W + Layout.MARGIN + 1, sidesY + Layout.MARGIN, Theme.TEXT);
        Sides.Face under = sideAt(g.mouseX(), g.mouseY());
        for (Sides.Face f : Sides.Face.values()) {
            int x = cellX(f), y = cellY(f);
            Sides.Mode mode = menu.side(f);
            // The frame takes the colour of the way things go. For both it is half and half.
            int first = mode.in() ? IN : mode.out() ? OUT : f == under ? Theme.DIM : Theme.SLOT, second = mode.out() ? OUT : first;
            g.fill(x, y, x + CELL, y + CELL / 2, first);
            g.fill(x, y + CELL / 2, x + CELL, y + CELL, second);
            ResourceLocation face = Siliconics.id("textures/block/" + (f == Sides.Face.FRONT ? sidesFront : f == Sides.Face.TOP || f == Sides.Face.BOTTOM ? "machine_top" : "machine_side") + ".png");
            g.blit(GuiPipeline.TEXTURED, face, x + 2, y + 2, 0, 0, 16, 16, 16, 16, 16, 16);
            if (mode != Sides.Mode.NONE) g.fill(x + 2, y + 2, x + 18, y + 18, 0x90171619);
            if (mode.in()) arrow(g, x + (mode.out() ? 3 : 7), y + 5, true, IN);
            if (mode.out()) arrow(g, x + (mode.in() ? 11 : 7), y + 5, false, OUT);
            if (f == under) g.outline(x, y, CELL, CELL, 0xFFFFFFFF);
        }
        if (under != null) {
            Sides.Mode mode = menu.side(under);
            tip(g, List.of(Text.of("sides.side", Text.of("sides." + under.name().toLowerCase(Locale.ROOT)), Text.of("sides.mode." + mode.name().toLowerCase(Locale.ROOT))),
                    Text.of("sides.mode." + mode.name().toLowerCase(Locale.ROOT) + ".tip").copy().withStyle(ChatFormatting.GRAY), Text.of("sides.click").copy().withStyle(ChatFormatting.DARK_GRAY),
                    Text.of("sides.reset").copy().withStyle(ChatFormatting.DARK_GRAY)));
        }
    }
    /** An arrow 6 wide and 10 high, down into the machine or up out of it. */
    private static void arrow(GuiGraphicsExtractor g, int x, int y, boolean down, int colour) {
        g.fill(x + 2, y + (down ? 0 : 4), x + 4, y + (down ? 6 : 10), colour);
        for (int i = 0; i < 3; i++) g.fill(x + i, y + (down ? 6 + i : 3 - i), x + 6 - i, y + (down ? 7 + i : 4 - i), colour);
    }

    private boolean inUpgrades(double x, double y) {
        return menu.upgrades() != null && x >= leftPos + imageWidth && x < leftPos + imageWidth + Layout.UPGRADES_WIDE
                && y >= topPos + Layout.UPGRADES_Y && y < topPos + Layout.UPGRADES_Y + Layout.UPGRADES_HIGH;
    }
    /** Without this a click beside a module slot would throw what is held into the world. */
    @Override protected boolean hasClickedOutside(double x, double y, int left, int top, int button) { return super.hasClickedOutside(x, y, left, top, button) && !inUpgrades(x, y) && !inSides(x, y); }

    /** Beside the slots of the strip: what they take and what the modules in them do. */
    private void upgradeTip(GuiGraphicsExtractor g) {
        Upgrades modules = menu.upgrades();
        if (modules == null || !inUpgrades(g.mouseX(), g.mouseY()) || hoveredSlot != null) return;
        tip(g, upgradeLines(true));
    }
    /** @param takes whether to say what the slots take, for a place without the pictures of it */
    private List<Component> upgradeLines(boolean takes) {
        Upgrades modules = menu.upgrades();
        List<Component> lines = new ArrayList<>(List.of(Text.of("upgrades")));
        if (takes) lines.add(Text.of(modules.powered ? "upgrades.takes" : "upgrades.takes_speed").copy().withStyle(ChatFormatting.GRAY));
        if (modules.speed() > 1) lines.add(Text.of("upgrades.speed", Text.number(modules.speed())).copy().withStyle(ChatFormatting.GRAY));
        if (modules.cost() < 1) lines.add(Text.of("upgrades.energy", Text.percent(modules.cost())).copy().withStyle(ChatFormatting.GRAY));
        return lines;
    }

    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }

    @Override protected final void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        for (UiButton b : buttons) b.refresh();
        g.pose().pushMatrix();
        g.pose().translate(leftPos, topPos);
        if (drawerOpen) {
            g.pose().pushMatrix();
            g.pose().translate(imageWidth - 2, TITLE + 2);
            Theme.draw(g, "panel_plain", 0, 0, DRAWER, drawerHeight());
            drawDrawer(g);
            g.pose().popMatrix();
        }
        if (sidesOpen) drawSides(g);
        // Tucked under the edge of the window, which hides its left border.
        if (menu.upgrades() != null) Theme.draw(g, "panel_plain", imageWidth - 4, Layout.UPGRADES_Y, Layout.UPGRADES_WIDE + 4, Layout.UPGRADES_HIGH);
        Theme.window(g, 0, 0, imageWidth, imageHeight, quantum());
        if (!lights.isEmpty()) Theme.draw(g, "led_bezel", lightsLeft() - 2, 7, lights.size() * LIGHT + 3, 10);
        draw(g, mouseX - leftPos, mouseY - topPos);
        for (Slot s : menu.slots) if (s.isActive() && plain(s)) Theme.slot(g, s.x - 1, s.y - 1);
        g.pose().popMatrix();
    }

    private int lightsLeft() { return imageWidth - Layout.WORDS - SPEAKER - lights.size() * LIGHT; }

    @Override protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        int x = lightsLeft();
        Theme.title(g, font, heading(), 0, 0, x - Layout.WORDS - 2 - Layout.GAP);
        for (Light l : lights) {
            Theme.led(g, l.level.get(), x, 9);
            if (over(x, 5, LIGHT, 14)) {
                List<Component> lines = new ArrayList<>(l.figures.get());
                lines.add(0, l.label);
                tip(g, lines);
            }
            x += LIGHT;
        }
        drawOver(g, mouseX - leftPos, mouseY - topPos);
        upgradeTip(g);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        Sides.Face side = sideAt(event.x(), event.y());
        if (side != null) {
            SoundClient.type();
            if (hasShiftDown()) menu.resetSides();
            else menu.turnSide(side, !event.isLeftMouse());
            return true;
        }
        if (drawerHeight() > 0 && !lights.isEmpty() && event.isLeftMouse() && over(lightsLeft(), 5, lights.size() * LIGHT, 14)) {
            drawerOpen = !drawerOpen;
            rebuildWidgets();
            return true;
        }
        // A click anywhere else takes the cursor out of a text box.
        GuiEventListener focused = getFocused();
        if (focused != null && !focused.isMouseOver(event.x(), event.y())) setFocused(null);
        return super.mouseClicked(event.x(), event.y(), event.button());
    }
}

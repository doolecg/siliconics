package dev.siliconics.client.guide;

import dev.siliconics.core.Maths;
import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.core.guide.Playback;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.guide.GuideScene;
import dev.siliconics.menu.Layout;
import java.util.List;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Plays the scenes of one item over the whole screen. The caption stands beside the block it is about, and the bar at the bottom has a piece for each step. */
final class SceneScreen extends Screen {
    private static final int HEAD = 30, FOOT = 46, MARGIN = 12, CAPTION = 150, BAR = 5;
    private static final int SHADE = 0xE0171619, BOX = 0xF0232226, BUTTON = 60, WIDE_BUTTON = 90;

    private final GuideIndex book;
    private final List<String> scenes;
    private final ItemStack item;
    private final @Nullable Screen parent;
    private int chosen;
    private ScenePlayer player;
    private float partial;
    private boolean turning;

    /** @param item what was pointed at, or empty when the scene was opened from its page */
    SceneScreen(GuideIndex book, List<String> scenes, ItemStack item, @Nullable Screen parent) {
        super(Component.translatable(book.scenes().get(scenes.get(0)).title()));
        this.book = book;
        this.scenes = scenes;
        this.item = item;
        this.parent = parent;
        player = new ScenePlayer(scene());
    }

    private GuideScene scene() { return book.scenes().get(scenes.get(chosen)); }
    private Playback play() { return player.play(); }

    private void choose(int scene) {
        chosen = Math.floorMod(scene, scenes.size());
        player = new ScenePlayer(scene());
    }

    @Override protected void init() {
        int y = height - MARGIN - Layout.BUTTON, step = BUTTON + Layout.SPLIT, x = (width - 3 * step + Layout.SPLIT) / 2;
        addRenderableWidget(new UiButton(x, y, BUTTON, Layout.BUTTON, Component.translatable("siliconics.guide.previous"), () -> play().from(play().step() - 1)));
        addRenderableWidget(new UiButton(x + step, y, BUTTON, Layout.BUTTON, Component.empty(), play()::toggle).label(() -> Component.translatable("siliconics.guide." + (play().playing() ? "pause" : over() ? "again" : "play"))));
        addRenderableWidget(new UiButton(x + 2 * step, y, BUTTON, Layout.BUTTON, Component.translatable("siliconics.guide.next"), () -> play().from(play().step() + 1)));
        if (scenes.size() > 1) {
            addRenderableWidget(new UiButton(width - MARGIN - WIDE_BUTTON, y, WIDE_BUTTON, Layout.BUTTON, Component.translatable("siliconics.guide.other_scene"), () -> choose(chosen + 1))
                    .tip(() -> List.of(Component.translatable(book.scenes().get(scenes.get((chosen + 1) % scenes.size())).title()))));
        }
        String page = item.isEmpty() ? null : book.page(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
        if (page != null) addRenderableWidget(new UiButton(MARGIN, y, WIDE_BUTTON, Layout.BUTTON, Component.translatable("siliconics.guide.read"), () -> minecraft.setScreen(new GuideScreen(book, page))));
    }

    private boolean over() { return play().step() == scene().steps().size() - 1 && !play().playing(); }

    @Override public void tick() { player.tick(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }

    // ------------------------------------------------------------------ drawing
    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        background(gui, mouseX, mouseY, partialTick);
        super.render(gui, mouseX, mouseY, partialTick);
    }

    /** On this version a screen draws its own background, before its widgets. */
    private void background(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        partial = minecraft.getFrameTime();
        g.fill(0, 0, width, height, SHADE);
        double[] mark = player.view(g, font, 0, HEAD, width, height - HEAD - FOOT, partial);
        g.nextStratum();
        head(g);
        caption(g, mark);
        bar(g);
    }

    private void head(GuiGraphicsExtractor g) {
        int x = MARGIN;
        if (!item.isEmpty()) {
            Theme.slot(g, x, 9);
            g.item(item, x + 1, 10);
            x += 24;
        }
        Component title = Component.translatable(scene().title()).withStyle(s -> s.withBold(true));
        Theme.text(g, font, title, x, item.isEmpty() ? 14 : 9, Theme.TEXT);
        if (!item.isEmpty()) Theme.text(g, font, item.getHoverName(), x, 20, Theme.DIM);
        Theme.textRight(g, font, Component.translatable("siliconics.guide.keys"), width - MARGIN, 14, Theme.DIM);
    }

    private void caption(GuiGraphicsExtractor g, double @Nullable [] mark) {
        List<FormattedCharSequence> lines = font.split(Component.translatable(scene().steps().get(play().step()).caption()), CAPTION);
        int w = lines.stream().mapToInt(font::width).max().orElse(0) + 2 * Layout.PAD, h = Layout.note(lines.size());
        int x = (width - w) / 2, y = height - FOOT - h - 4;
        if (mark != null) {
            // On the side with more room, and above the block, so that it covers as little of the scene as it can.
            boolean right = mark[0] < width / 2.0 + 1;
            x = (int) Maths.clamp(right ? mark[0] + width / 8.0 : mark[0] - width / 8.0 - w, MARGIN, width - MARGIN - w);
            y = (int) Maths.clamp(mark[1] - height / 5.0 - h, HEAD + 4, height - FOOT - h - 4);
            ScenePlayer.pointer(g, mark, right ? x : x + w, y + h - 1);
        }
        g.fill(x, y, x + w, y + h, BOX);
        g.outline(x, y, w, h, Theme.EDGE);
        for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x + Layout.PAD, y + Layout.PAD + i * Layout.LINE, Theme.TEXT, true);
    }

    /** Each piece is as long as its step, so the bar moves at one speed. */
    private void bar(GuiGraphicsExtractor g) {
        int y = height - FOOT + 8, at = 0, total = total();
        for (int i = 0; i < scene().steps().size(); i++) {
            int ticks = scene().steps().get(i).ticks(), from = edge(at, total), to = edge(at + ticks, total) - 2;
            g.fill(from, y, to, y + BAR, Theme.EDGE);
            double share = i < play().step() ? 1 : i > play().step() ? 0 : Math.min(1, (play().time() + (play().playing() ? partial : 0)) / ticks);
            if (share > 0) g.fill(from, y, from + (int) Math.round((to - from) * share), y + BAR, Theme.WARN);
            at += ticks;
        }
    }
    private int total() { return scene().steps().stream().mapToInt(GuideScene.Step::ticks).sum(); }
    private int edge(int ticks, int total) { return MARGIN + (width - 2 * MARGIN) * ticks / total; }

    // ------------------------------------------------------------------ input
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (super.mouseClicked(event.x(), event.y(), event.button())) return true;
        int bar = height - FOOT + 8;
        if (event.y() >= bar - 3 && event.y() < bar + BAR + 3) {
            int at = 0, total = total();
            for (int i = 0; i < scene().steps().size(); i++) {
                at += scene().steps().get(i).ticks();
                if (event.x() < edge(at, total)) { play().from(i); return true; }
            }
        }
        turning = event.y() > HEAD && event.y() < height - FOOT;
        return turning;
    }
    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (!turning) return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
        player.drag(dx, dy);
        return true;
    }
    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) { MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button); turning = false; return super.mouseReleased(event.x(), event.y(), event.button()); }
    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0; player.zoom(scrollY); return true; }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        switch (event.key()) {
            case InputConstants.KEY_LEFT, InputConstants.KEY_A -> play().from(play().step() - 1);
            case InputConstants.KEY_RIGHT, InputConstants.KEY_D -> play().from(play().step() + 1);
            case InputConstants.KEY_SPACE -> play().toggle();
            default -> { return super.keyPressed(event.key(), event.scancode(), event.modifiers()); }
        }
        return true;
    }
}

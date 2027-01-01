package dev.siliconics.client;

import dev.siliconics.core.Maths;
import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.cron.Typing;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.gui.components.Whence;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import dev.siliconics.mc.CharacterEvent;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;

/** Where a script is written. Unlike the game's own box it numbers its lines, marks the one that is wrong, and tells where its cursor is. */
final class ScriptBox extends AbstractWidget {
    private static final int LINE = 9, GUTTER = 18, PAD = 3, BLINK = 300, DOUBLE_CLICK = 250, WRONG = 0x50E0605A;
    private static final Pattern WORD = Pattern.compile("\\S+");
    private static final Set<String> KEYWORDS = Set.of("every", "when", "do", "end", "move", "craft", "keep", "if", "then", "else", "signal", "echo", "warn", "from", "to", "in", "at", "message", "mail", "send"),
            CLOSES = Set.of("do", "then", "else", "end");

    /** Opens up what the game's field keeps for its own package. Its lines are never wrapped. */
    private static final class Field extends MultilineTextField {
        Field(Font font) { super(font, 100_000); }
        int from() { return getSelected().beginIndex(); }
        int to() { return getSelected().endIndex(); }
        /** Selects the run of letters around the cursor, as newer lines do on a double click. */
        void selectWordAtCursor() {
            String text = value();
            int from = cursor(), to = from;
            while (from > 0 && !Character.isWhitespace(text.charAt(from - 1))) from--;
            while (to < text.length() && !Character.isWhitespace(text.charAt(to))) to++;
            setSelecting(false);
            seekCursor(Whence.ABSOLUTE, from);
            setSelecting(true);
            seekCursor(Whence.ABSOLUTE, to);
            setSelecting(false);
        }
    }

    private final Font font;
    private final Field field;
    private final Component hint;
    /** Called after something was typed, and not after the cursor alone has moved. */
    private final Runnable typed;
    private int panX, panY;
    private long touched, clicked;
    /** The line to mark, counted from 1, or 0. */
    int wrong;

    ScriptBox(Font font, int x, int y, int w, int h, Component name, Component hint, int limit, Consumer<String> changed, Runnable typed, String text) {
        super(x, y, w, h, name);
        this.font = font;
        this.hint = hint;
        this.typed = typed;
        field = new Field(font);
        field.setCharacterLimit(limit);
        field.setValue(text);
        field.setValueListener(changed);
        field.setCursorListener(this::follow);
    }

    String text() { return field.value(); }
    int cursor() { return field.cursor(); }
    void set(Typing.Edited to) {
        field.setValue(to.text());
        field.setSelecting(false);
        field.seekCursor(Whence.ABSOLUTE, to.cursor());
    }
    /** Puts a word in the place of the one that was begun. */
    void finish(String begun, String word) {
        String text = text();
        int from = cursor() - begun.length();
        boolean last = cursor() >= text.length() || text.charAt(cursor()) == '\n';
        String whole = word + (last && !CLOSES.contains(word) ? " " : "");
        set(new Typing.Edited(text.substring(0, from) + whole + text.substring(cursor()), from + whole.length()));
        align();
        typed.run();
    }

    private int lineStart() { return text().lastIndexOf('\n', cursor() - 1) + 1; }
    private int row() { return (int) text().substring(0, cursor()).chars().filter(c -> c == '\n').count(); }
    private int left() { return getX() + GUTTER + PAD - panX; }
    private int top() { return getY() + PAD - panY; }
    /** Where the place so many letters before the cursor is on the screen. */
    int cursorX(int back) { return left() + font.width(text().substring(lineStart(), cursor() - back)); }
    int cursorY() { return top() + row() * LINE; }

    /** Keeps the cursor in view. */
    private void follow() {
        touched = Util.getMillis();
        int x = font.width(text().substring(lineStart(), cursor())), y = row() * LINE, wide = getWidth() - GUTTER - 2 * PAD - 4, tall = getHeight() - 2 * PAD;
        panX = Maths.clamp(panX, Math.max(0, x - wide), x);
        panY = Maths.clamp(panY, Math.max(0, y + LINE - tall), y);
    }
    private void align() {
        Typing.Edited to = Typing.align(text(), cursor());
        if (!to.text().equals(text())) set(to);
    }

    // ------------------------------------------------------------------ keys and mouse
    boolean capturesInput() { return visible && isFocused(); }
    @Override public boolean charTyped(char codePoint, int modifiers) {
        CharacterEvent event = new CharacterEvent(codePoint, modifiers);
        if (!capturesInput() || !event.isAllowedChatCharacter()) return false;
        field.insertText(event.codepointAsString());
        align();
        typed.run();
        return true;
    }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (!capturesInput()) return false;
        String before = text();
        if (event.isConfirmation()) field.insertText(Typing.lineBreak(before, field.from()));
        else if (event.key() == InputConstants.KEY_TAB && !event.hasShiftDown()) field.insertText("  ");
        else if (!field.keyPressed(event.key())) return false;
        if (!text().equals(before)) typed.run();
        return true;
    }
    @Override public void onClick(double mouseX, double mouseY) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, 0);
        // 1.21.1 does not say which clicks are double, so a second click this soon after the first is taken as one.
        long now = Util.getMillis();
        boolean doubleClick = now - clicked < DOUBLE_CLICK;
        clicked = now;
        if (doubleClick) {
            seek(event);
            field.selectWordAtCursor();
        } else {
            field.setSelecting(event.hasShiftDown());
            seek(event);
        }
    }
    @Override protected void onDrag(double mouseX, double mouseY, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, 0);
        field.setSelecting(true);
        seek(event);
        field.setSelecting(event.hasShiftDown());
    }
    private void seek(MouseButtonEvent event) { field.seekCursorToPoint(event.x() - left(), event.y() - top()); }
    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        panY = Maths.clamp(panY - (int) (scrollY * 2 * LINE), 0, Math.max(0, field.getLineCount() * LINE - getHeight() + 2 * PAD));
        return true;
    }
    @Override public void playDownSound(SoundManager sounds) {}

    // ------------------------------------------------------------------ drawing
    @Override protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        boolean empty = text().isEmpty() && !isFocused();
        String[] lines = (empty ? hint.getString() : text()).split("\n", -1);
        int from = field.from(), to = field.to(), start = 0;
        g.enableScissor(getX(), getY(), (getX() + getWidth()), (getY() + getHeight()));
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int y = top() + i * LINE;
            if (y > getY() - LINE && y < (getY() + getHeight())) {
                boolean bad = !empty && i + 1 == wrong;
                if (bad) g.fill(getX(), y - 1, (getX() + getWidth()), y + LINE - 1, WRONG);
                g.enableScissor(getX() + GUTTER, getY(), (getX() + getWidth()), (getY() + getHeight()));
                if (empty) g.text(font, line, left(), y, Theme.DIM, false);
                else words(g, line, y);
                int a = Maths.clamp(from - start, 0, line.length()), b = Maths.clamp(to - start, 0, line.length());
                if (a < b) g.textHighlight(left() + font.width(line.substring(0, a)), y - 1, left() + font.width(line.substring(0, b)), y + LINE - 1, true);
                g.disableScissor();
                String number = Integer.toString(i + 1);
                g.text(font, number, getX() + GUTTER - 4 - font.width(number), y, bad ? Theme.BAD : Theme.EDGE, false);
            }
            start += line.length() + 1;
        }
        if (isFocused() && (Util.getMillis() - touched) / BLINK % 2 == 0) g.fill(cursorX(0), cursorY() - 1, cursorX(0) + 1, cursorY() + LINE - 1, Theme.GOLD);
        g.disableScissor();
    }

    /** The words of the language in gold, so that a misspelt one stands out. */
    private void words(GuiGraphicsExtractor g, String line, int y) {
        if (line.stripLeading().startsWith("#")) {
            g.text(font, line, left(), y, Theme.DIM, false);
            return;
        }
        Matcher word = WORD.matcher(line);
        boolean speech = false;
        while (word.find()) {
            String is = word.group().toLowerCase(Locale.ROOT);
            g.text(font, word.group(), left() + font.width(line.substring(0, word.start())), y, !speech && KEYWORDS.contains(is) ? Theme.GOLD : Theme.TEXT, false);
            speech |= is.equals("echo") || is.equals("warn") || is.equals("mail") || is.equals("send");
        }
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput out) {
        out.add(NarratedElementType.TITLE, getMessage());
        out.add(NarratedElementType.USAGE, Component.literal(text()));
    }
}

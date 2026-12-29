package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/** A text of several lines with a cursor and a selection, without a look of its own. */
public class MultilineTextField {
    public record StringView(int beginIndex, int endIndex) {}
    public static final int LINE = 9;
    private final FontRenderer font;
    private final int width;
    private final List<StringView> lines = new ArrayList<>(List.of(new StringView(0, 0)));
    private String value = "";
    private int cursor, mark, longest = Integer.MAX_VALUE;
    private boolean selecting;
    private Consumer<String> changed = text -> {};
    private Runnable moved = () -> {};

    public MultilineTextField(FontRenderer font, int width) { this.font = font; this.width = width; }

    public String value() { return value; }
    public int cursor() { return cursor; }
    public int getLineCount() { return lines.size(); }
    public StringView line(int i) { return lines.get(i); }
    /** The line the cursor is in. */
    public int row() {
        for (int i = lines.size() - 1; i > 0; i--) if (cursor >= lines.get(i).beginIndex) return i;
        return 0;
    }
    public StringView getSelected() { return new StringView(Math.min(cursor, mark), Math.max(cursor, mark)); }
    public void setCharacterLimit(int to) { longest = to; }
    public void setValueListener(Consumer<String> to) { changed = to; }
    public void setCursorListener(Runnable to) { moved = to; }
    /** While this is on, the place the selection began stays as the cursor moves. */
    public void setSelecting(boolean on) { selecting = on; }

    public void setValue(String to) {
        value = to.length() > longest ? to.substring(0, longest) : to;
        cursor = mark = value.length();
        reflow();
    }
    /** Puts a text in the place of what is selected. */
    public void insertText(String text) {
        StringView over = getSelected();
        StringBuilder in = new StringBuilder();
        for (char c : text.replace("\r\n", "\n").toCharArray()) if (c == '\n' || StringUtil.isAllowedChatCharacter(c)) in.append(c);
        int room = longest - value.length() + over.endIndex - over.beginIndex;
        if (in.length() > room) in.setLength(Math.max(0, room));
        if (in.isEmpty() && over.beginIndex == over.endIndex) return;
        value = value.substring(0, over.beginIndex) + in + value.substring(over.endIndex);
        cursor = mark = over.beginIndex + in.length();
        reflow();
    }
    private void delete(int to) {
        if (cursor == mark) mark = Math.clamp(to, 0, value.length());
        insertText("");
    }
    private void reflow() {
        lines.clear();
        int from = 0;
        for (String whole : value.split("\n", -1)) {
            int begin = from, end = from + whole.length();
            while (true) {
                int fits = font.trimStringToWidth(value.substring(begin, end), width).length();
                if (begin + fits >= end) { lines.add(new StringView(begin, end)); break; }
                int space = value.lastIndexOf(' ', begin + fits), cut = space > begin ? space + 1 : begin + Math.max(1, fits);
                lines.add(new StringView(begin, cut));
                begin = cut;
            }
            from = end + 1;
        }
        changed.accept(value);
        moved.run();
    }

    public void seekCursor(int to) {
        cursor = Math.clamp(to, 0, value.length());
        if (!selecting) mark = cursor;
        moved.run();
    }
    /** @param x and y from the top left corner of the text */
    public void seekCursorToPoint(double x, double y) {
        StringView line = lines.get(Math.clamp((int) Math.floor(y / LINE), 0, lines.size() - 1));
        seekCursor(line.beginIndex + font.trimStringToWidth(value.substring(line.beginIndex, end(line)), Math.max(0, (int) Math.floor(x) + 1)).length());
    }
    /** The last place of the cursor in a line. After a line that was broken, that is before the letter it was broken at. */
    private int end(StringView line) { return line.endIndex < value.length() && value.charAt(line.endIndex) != '\n' ? Math.max(line.beginIndex, line.endIndex - 1) : line.endIndex; }
    private void row(int by) {
        int row = row(), x = font.getStringWidth(value.substring(lines.get(row).beginIndex, cursor));
        if (row + by < 0) seekCursor(0);
        else if (row + by >= lines.size()) seekCursor(value.length());
        else seekCursorToPoint(x, (row + by) * LINE);
    }
    private int word(int way) {
        int at = cursor;
        if (way < 0) {
            while (at > 0 && Character.isWhitespace(value.charAt(at - 1))) at--;
            while (at > 0 && !Character.isWhitespace(value.charAt(at - 1))) at--;
        } else {
            while (at < value.length() && !Character.isWhitespace(value.charAt(at))) at++;
            while (at < value.length() && Character.isWhitespace(value.charAt(at))) at++;
        }
        return at;
    }

    public boolean keyPressed(int key) {
        boolean control = GuiScreen.isCtrlKeyDown();
        selecting = GuiScreen.isShiftKeyDown();
        StringView chosen = getSelected();
        if (GuiScreen.isKeyComboCtrlA(key)) { mark = 0; cursor = value.length(); return true; }
        if (GuiScreen.isKeyComboCtrlC(key)) { GuiScreen.setClipboardString(value.substring(chosen.beginIndex, chosen.endIndex)); return true; }
        if (GuiScreen.isKeyComboCtrlX(key)) { GuiScreen.setClipboardString(value.substring(chosen.beginIndex, chosen.endIndex)); insertText(""); return true; }
        if (GuiScreen.isKeyComboCtrlV(key)) { insertText(GuiScreen.getClipboardString()); return true; }
        switch (key) {
            case Keyboard.KEY_LEFT -> seekCursor(control ? word(-1) : !selecting && chosen.beginIndex < chosen.endIndex ? chosen.beginIndex : cursor - 1);
            case Keyboard.KEY_RIGHT -> seekCursor(control ? word(1) : !selecting && chosen.beginIndex < chosen.endIndex ? chosen.endIndex : cursor + 1);
            case Keyboard.KEY_UP -> { if (!control) row(-1); }
            case Keyboard.KEY_DOWN -> { if (!control) row(1); }
            case Keyboard.KEY_PRIOR -> seekCursor(0);
            case Keyboard.KEY_NEXT -> seekCursor(value.length());
            case Keyboard.KEY_HOME -> seekCursor(control ? 0 : lines.get(row()).beginIndex);
            case Keyboard.KEY_END -> seekCursor(control ? value.length() : end(lines.get(row())));
            case Keyboard.KEY_BACK -> delete(control ? word(-1) : cursor - 1);
            case Keyboard.KEY_DELETE -> delete(control ? word(1) : cursor + 1);
            case Keyboard.KEY_RETURN, Keyboard.KEY_NUMPADENTER -> insertText("\n");
            default -> { return false; }
        }
        return true;
    }
}

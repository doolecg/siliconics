package dev.siliconics.mc;

import java.util.function.Consumer;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ChatAllowedCharacters;
import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;

/** A field for one line of text. Its words start four pixels in. It draws no frame of its own. */
public class EditBox extends AbstractWidget {
    private static final int IN = 4, BLINK = 300;
    private final FontRenderer font;
    private String value = "";
    private int longest = 32, first, cursor, mark, colour = 0xFFE0E0E0, locked = 0xFF707070;
    private long touched;
    private Consumer<String> changed = text -> {};
    private @Nullable Component hint;

    public EditBox(FontRenderer font, int x, int y, int width, int height, Component label) { super(x, y, width, height, label); this.font = font; }

    public String getValue() { return value; }
    public void setResponder(Consumer<String> to) { changed = to; }
    public void setMaxLength(int to) {
        longest = to;
        if (value.length() > to) setValue(value.substring(0, to));
    }
    public void setHint(Component to) { hint = to; }
    public void setTextColor(int to) { colour = to; }
    public void setTextColorUneditable(int to) { locked = to; }
    public boolean isVisible() { return visible; }
    public void setVisible(boolean to) { visible = to; }
    public int getInnerWidth() { return width - 2 * IN; }
    public boolean canConsumeInput() { return isVisible() && isFocused() && active; }

    public void setValue(String to) {
        value = to.length() > longest ? to.substring(0, longest) : to;
        place(value.length(), false);
        changed.accept(value);
    }
    public void moveCursorToStart(boolean select) { place(0, select); }

    private void place(int to, boolean select) {
        cursor = Math.clamp(to, 0, value.length());
        if (!select) mark = cursor;
        touched = Util.getMillis();
        // Keeps the cursor in the part that is shown.
        first = Math.min(first, value.length());
        if (cursor < first) first = cursor;
        while (first < cursor && font.getStringWidth(value.substring(first, cursor)) > getInnerWidth()) first++;
        while (first > 0 && font.getStringWidth(value.substring(first - 1)) <= getInnerWidth()) first--;
    }
    private String selected() { return value.substring(Math.min(cursor, mark), Math.max(cursor, mark)); }
    private void insert(String text) {
        int from = Math.min(cursor, mark), to = Math.max(cursor, mark), room = longest - value.length() + to - from;
        String in = ChatAllowedCharacters.filterAllowedCharacters(text);
        if (in.length() > room) in = in.substring(0, Math.max(0, room));
        value = value.substring(0, from) + in + value.substring(to);
        place(from + in.length(), false);
        changed.accept(value);
    }
    private void delete(int to) {
        if (mark == cursor) mark = Math.clamp(to, 0, value.length());
        if (mark != cursor) insert("");
    }
    /** The start of the word before or after the cursor. */
    private int word(int way) {
        int at = cursor;
        if (way < 0) {
            while (at > 0 && value.charAt(at - 1) == ' ') at--;
            while (at > 0 && value.charAt(at - 1) != ' ') at--;
        } else {
            while (at < value.length() && value.charAt(at) != ' ') at++;
            while (at < value.length() && value.charAt(at) == ' ') at++;
        }
        return at;
    }

    @Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (!canConsumeInput()) return false;
        boolean shift = GuiScreen.isShiftKeyDown(), control = GuiScreen.isCtrlKeyDown();
        if (GuiScreen.isKeyComboCtrlA(key)) { mark = 0; cursor = value.length(); return true; }
        if (GuiScreen.isKeyComboCtrlC(key)) { GuiScreen.setClipboardString(selected()); return true; }
        if (GuiScreen.isKeyComboCtrlX(key)) { GuiScreen.setClipboardString(selected()); insert(""); return true; }
        if (GuiScreen.isKeyComboCtrlV(key)) { insert(GuiScreen.getClipboardString()); return true; }
        switch (key) {
            case Keyboard.KEY_BACK -> delete(control ? word(-1) : cursor - 1);
            case Keyboard.KEY_DELETE -> delete(control ? word(1) : cursor + 1);
            case Keyboard.KEY_LEFT -> place(control ? word(-1) : cursor - 1, shift);
            case Keyboard.KEY_RIGHT -> place(control ? word(1) : cursor + 1, shift);
            case Keyboard.KEY_HOME -> place(0, shift);
            case Keyboard.KEY_END -> place(value.length(), shift);
            default -> { return false; }
        }
        return true;
    }
    @Override public boolean charTyped(char typed, int modifiers) {
        if (!canConsumeInput() || !StringUtil.isAllowedChatCharacter(typed)) return false;
        insert(String.valueOf(typed));
        return true;
    }
    private int at(double mouseX) { return first + font.trimStringToWidth(value.substring(first), Math.min((int) mouseX - getX() - IN, getInnerWidth())).length(); }
    @Override public void onClick(double mouseX, double mouseY) { place(at(mouseX), GuiScreen.isShiftKeyDown()); }
    @Override protected void onDrag(double mouseX, double mouseY, double dx, double dy) { place(at(mouseX), true); }
    @Override public void playDownSound(SoundHandler sounds) {}

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX() + IN, y = getY() + (height - 8) / 2;
        String shown = font.trimStringToWidth(value.substring(Math.min(first, value.length())), getInnerWidth());
        if (!shown.isEmpty()) g.drawString(font, shown, x, y, active ? colour : locked, true);
        if (hint != null && value.isEmpty() && !isFocused()) g.drawString(font, new FormattedCharSequence(font.trimStringToWidth(hint.drawn(), getInnerWidth())), x, y, 0xFFFFFFFF, true);
        int from = Math.clamp(Math.min(cursor, mark) - first, 0, shown.length()), to = Math.clamp(Math.max(cursor, mark) - first, 0, shown.length());
        if (from < to) g.invert(x + font.getStringWidth(shown.substring(0, from)), y - 1, x + font.getStringWidth(shown.substring(0, to)), y + 9);
        if (!canConsumeInput() || (Util.getMillis() - touched) / BLINK % 2 != 0) return;
        int place = x + font.getStringWidth(shown.substring(0, Math.clamp(cursor - first, 0, shown.length())));
        if (cursor < value.length() || value.length() >= longest) g.fill(place - 1, y - 1, place, y + 9, 0xFFD0D0D0);
        else g.drawString(font, "_", place, y, colour, true);
    }
}

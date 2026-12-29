package dev.siliconics.mc;

import java.util.function.Consumer;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;

/** A field for several lines without a frame, a scroll bar or a count of letters round it. */
public final class PlainTextBox extends AbstractWidget {
    private static final int IN = 4, LINE = MultilineTextField.LINE, BLINK = 300, COLOUR = 0xFFE0E0E0;
    private final FontRenderer font;
    private final MultilineTextField field;
    private final Component hint;
    private int down;
    private long touched;

    public PlainTextBox(FontRenderer font, int x, int y, int width, int height, Component hint, Component name) {
        super(x, y, width, height, name);
        this.font = font;
        this.hint = hint;
        field = new MultilineTextField(font, width - 2 * IN);
        field.setCursorListener(this::follow);
    }
    public void setCharacterLimit(int to) { field.setCharacterLimit(to); }
    public void setValue(String to) { field.setValue(to); }
    public void setValueListener(Consumer<String> to) { field.setValueListener(to); }

    private int most() { return Math.max(0, field.getLineCount() * LINE - height + 2 * IN); }
    private void follow() {
        touched = Util.getMillis();
        int y = field.row() * LINE;
        down = Math.clamp(Math.clamp(down, Math.max(0, y + LINE - height + 2 * IN), Math.max(0, y)), 0, most());
    }
    @Override public boolean keyPressed(int key, int scanCode, int modifiers) { return isActive() && isFocused() && field.keyPressed(key); }
    @Override public boolean charTyped(char typed, int modifiers) {
        if (!isActive() || !isFocused() || !StringUtil.isAllowedChatCharacter(typed)) return false;
        field.insertText(String.valueOf(typed));
        return true;
    }
    private void seek(double x, double y) { field.seekCursorToPoint(x - getX() - IN, y - getY() - IN + down); }
    @Override public void onClick(double x, double y) { field.setSelecting(GuiScreen.isShiftKeyDown()); seek(x, y); }
    @Override protected void onDrag(double x, double y, double dx, double dy) { field.setSelecting(true); seek(x, y); field.setSelecting(GuiScreen.isShiftKeyDown()); }
    @Override public void playDownSound(SoundHandler sounds) {}
    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) { down = Math.clamp(down - (int) (scrollY * LINE), 0, most()); return true; }

    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX() + IN, top = getY() + IN - down;
        g.enableScissor(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1);
        String text = field.value();
        if (text.isEmpty() && !isFocused()) {
            int y = top;
            for (FormattedCharSequence line : Fonts.split(font, hint, width - 2 * IN)) { g.drawString(font, line, x, y, 0xFFFFFFFF, true); y += LINE; }
        }
        MultilineTextField.StringView chosen = field.getSelected();
        for (int i = 0; i < field.getLineCount(); i++) {
            int y = top + i * LINE;
            if (y + LINE < getY() || y > getBottom()) continue;
            MultilineTextField.StringView line = field.line(i);
            String words = text.substring(line.beginIndex(), line.endIndex());
            g.drawString(font, words, x, y, COLOUR, true);
            int from = Math.clamp(chosen.beginIndex() - line.beginIndex(), 0, words.length()), to = Math.clamp(chosen.endIndex() - line.beginIndex(), 0, words.length());
            if (from < to) g.invert(x + font.getStringWidth(words.substring(0, from)), y - 1, x + font.getStringWidth(words.substring(0, to)), y + LINE - 1);
        }
        if (isFocused() && (Util.getMillis() - touched) / BLINK % 2 == 0) {
            int row = field.row(), at = x + font.getStringWidth(text.substring(field.line(row).beginIndex(), field.cursor())), y = top + row * LINE;
            if (field.cursor() < text.length()) g.fill(at, y - 1, at + 1, y + LINE - 1, 0xFFD0D0D0);
            else g.drawString(font, "_", at, y, COLOUR, true);
        }
        g.disableScissor();
    }
}

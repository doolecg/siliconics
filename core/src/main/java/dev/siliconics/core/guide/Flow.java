package dev.siliconics.core.guide;

import dev.siliconics.core.Seq;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/** Fits running text, links and pictures into a width. */
public final class Flow {
    /** How wide a piece of text is when drawn. */
    @FunctionalInterface
    public interface Measure { int width(String text, boolean bold); }

    /** Part of one span on one line, {@code x} from the left edge. A picture has no text. */
    public record Piece(Span span, String text, int x, int width) {}

    /** A word or picture, and whether the line may break before it. */
    private record Token(Span span, String text, boolean space) {}

    private final Measure measure;
    private final int width, icon;
    private final List<List<Piece>> lines = new ArrayList<>();
    private List<Piece> line = new ArrayList<>();
    private int x;

    private Flow(int width, int icon, Measure measure) {
        this.width = width;
        this.icon = icon;
        this.measure = measure;
    }

    /** @param icon width of a picture that stands in the text */
    public static List<List<Piece>> lay(List<Span> spans, int width, int icon, Measure measure) {
        Flow flow = new Flow(width, icon, measure);
        List<Token> word = new ArrayList<>();
        for (Token token : tokens(spans)) {
            if (token.space() && !word.isEmpty()) {
                flow.place(word);
                word.clear();
            }
            word.add(token);
        }
        if (!word.isEmpty()) flow.place(word);
        if (!flow.line.isEmpty()) flow.lines.add(flow.line);
        return flow.lines;
    }

    private static List<Token> tokens(List<Span> spans) {
        List<Token> out = new ArrayList<>();
        boolean space = false;
        for (Span span : spans) {
            if (span.kind() == Span.Kind.ICON) {
                out.add(new Token(span, "", space));
                space = false;
                continue;
            }
            String text = span.text();
            for (int at = 0; at < text.length(); ) {
                if (text.charAt(at) == ' ') {
                    space = true;
                    at++;
                    continue;
                }
                int end = text.indexOf(' ', at);
                if (end < 0) end = text.length();
                out.add(new Token(span, text.substring(at, end), space));
                space = false;
                at = end;
            }
        }
        return out;
    }

    private int width(Token t) { return t.span().kind() == Span.Kind.ICON ? icon : measure.width(t.text(), t.span().bold()); }

    /** Puts down tokens that must not be split, on a new line if they do not fit on this one. */
    private void place(List<Token> word) {
        int need = word.stream().mapToInt(this::width).sum();
        int gap = line.isEmpty() ? 0 : measure.width(" ", word.get(0).span().bold());
        if (!line.isEmpty() && x + gap + need > width) {
            end();
            gap = 0;
        }
        for (Token token : word) {
            Token rest = token;
            // Only a word too long for any line is cut.
            while (rest.span().kind() != Span.Kind.ICON && x + gap + width(rest) > width && rest.text().length() > 1) {
                int fits = rest.text().length() - 1;
                while (fits > 1 && x + gap + measure.width(rest.text().substring(0, fits), rest.span().bold()) > width) fits--;
                add(new Token(rest.span(), rest.text().substring(0, fits), false), gap);
                end();
                gap = 0;
                rest = new Token(rest.span(), rest.text().substring(fits), false);
            }
            add(rest, gap);
            gap = 0;
        }
    }

    private void add(Token token, int gap) {
        Piece last = line.isEmpty() ? null : Seq.last(line);
        int w = width(token);
        if (last != null && last.span() == token.span() && token.span().kind() != Span.Kind.ICON) {
            line.set(line.size() - 1, new Piece(last.span(), last.text() + (gap > 0 ? " " : "") + token.text(), last.x(), last.width() + gap + w));
        } else {
            line.add(new Piece(token.span(), token.text(), x + gap, w));
        }
        x += gap + w;
    }

    private void end() {
        lines.add(line);
        line = new ArrayList<>();
        x = 0;
    }

    /** Column widths of a table: each as wide as its text if there is room, and otherwise the wide ones share what is left. */
    public static int[] columns(int[] natural, int width, int gap) {
        int left = width - gap * (natural.length - 1);
        if (Arrays.stream(natural).sum() <= left) return natural.clone();
        int[] out = new int[natural.length], narrowest = IntStream.range(0, natural.length).boxed()
                .sorted(Comparator.comparingInt(i -> natural[i])).mapToInt(Integer::intValue).toArray();
        for (int n = 0; n < narrowest.length; n++) {
            int column = narrowest[n];
            out[column] = Math.min(natural[column], left / (narrowest.length - n));
            left -= out[column];
        }
        return out;
    }
}

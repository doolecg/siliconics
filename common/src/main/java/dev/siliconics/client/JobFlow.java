package dev.siliconics.client;

import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.Text;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.cron.Task;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A job laid out as nodes. The steps run down the page. A condition goes on below it if it holds and to its right if not, and
 * both ways meet again. Each way ends in a plus, where the next step goes.
 */
final class JobFlow {
    static final int W = 124, H = 23;
    private static final int GAP = 12, ACROSS = 14, PLUS = 11, MARGIN = 8;

    /** A step and the path to it, or the trigger with an empty path. */
    record Box(List<Integer> path, Task.@Nullable Step step, int x, int y) {}
    /** Where a step can be added, as the path it gets. */
    record Plus(List<Integer> path, int x, int y) {}
    private record Wire(int x0, int y0, int x1, int y1) {}
    private record Label(Component text, int x, int y) {}

    private final Task task;
    final List<Box> boxes = new ArrayList<>();
    final List<Plus> pluses = new ArrayList<>();
    private final List<Wire> wires = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    final int width, height;

    JobFlow(Task task) {
        this.task = task;
        boxes.add(new Box(List.of(), null, MARGIN, MARGIN));
        Size s = list(task.steps(), List.of(), MARGIN, MARGIN + H);
        width = s.right + MARGIN;
        height = s.bottom + MARGIN;
    }

    private record Size(int right, int bottom) {}

    /** Lays out steps from {@code y}, where the wire from above arrives. */
    private Size list(List<Task.Step> steps, List<Integer> path, int x, int y) {
        int right = x + W, mid = x + W / 2;
        for (int i = 0; i < steps.size(); i++) {
            List<Integer> at = with(path, i);
            wires.add(new Wire(mid, y, mid, y + GAP));
            y += GAP;
            boxes.add(new Box(at, steps.get(i), x, y));
            if (steps.get(i) instanceof Task.Branch b) {
                int from = y + H, side = y + H / 2;
                labels.add(new Label(Text.of("tasks.yes"), mid + 3, from + 2));
                Size yes = list(b.yes(), with(at, 0), x, from);
                int other = Math.max(yes.right, right) + ACROSS, otherMid = other + W / 2;
                wires.add(new Wire(x + W, side, otherMid, side));
                wires.add(new Wire(otherMid, side, otherMid, from));
                labels.add(new Label(Text.of("tasks.no"), x + W + 4, side - 9));
                Size no = list(b.no(), with(at, 1), other, from);
                int meet = Math.max(yes.bottom, no.bottom) + 5;
                wires.add(new Wire(mid, yes.bottom, mid, meet));
                wires.add(new Wire(otherMid, no.bottom, otherMid, meet));
                wires.add(new Wire(mid, meet, otherMid, meet));
                right = Math.max(right, no.right);
                y = meet;
            } else y += H;
        }
        wires.add(new Wire(mid, y, mid, y + GAP - 3));
        y += GAP - 3;
        pluses.add(new Plus(with(path, steps.size()), mid - PLUS / 2, y));
        return new Size(right, y + PLUS);
    }
    private static List<Integer> with(List<Integer> path, int last) {
        List<Integer> out = new ArrayList<>(path);
        out.add(last);
        return List.copyOf(out);
    }

    @Nullable Box boxAt(double x, double y) {
        for (Box b : boxes) if (x >= b.x && x < b.x + W && y >= b.y && y < b.y + H) return b;
        return null;
    }
    @Nullable Plus plusAt(double x, double y) {
        for (Plus p : pluses) if (x >= p.x - 2 && x < p.x + PLUS + 2 && y >= p.y - 2 && y < p.y + PLUS + 2) return p;
        return null;
    }

    /** @param chosen the path of the node or the plus that is chosen */
    void draw(GuiGraphicsExtractor g, Font font, @Nullable List<Integer> chosen, boolean adding, double mouseX, double mouseY) {
        for (Wire w : wires) g.fill(Math.min(w.x0, w.x1), Math.min(w.y0, w.y1), Math.max(w.x0, w.x1) + 1, Math.max(w.y0, w.y1) + 1, Theme.DIM);
        for (Label l : labels) Theme.text(g, font, l.text, l.x, l.y, Theme.DIM);
        Plus onPlus = plusAt(mouseX, mouseY);
        Box onBox = onPlus == null ? boxAt(mouseX, mouseY) : null;
        for (Plus p : pluses) {
            int colour = adding && p.path.equals(chosen) ? Theme.GOLD : p == onPlus ? 0xFFFFFFFF : Theme.DIM;
            g.fill(p.x, p.y, p.x + PLUS, p.y + PLUS, colour);
            g.fill(p.x + 1, p.y + 1, p.x + PLUS - 1, p.y + PLUS - 1, Theme.PANEL);
            g.fill(p.x + 3, p.y + PLUS / 2, p.x + PLUS - 3, p.y + PLUS / 2 + 1, colour);
            g.fill(p.x + PLUS / 2, p.y + 3, p.x + PLUS / 2 + 1, p.y + PLUS - 3, colour);
        }
        for (Box b : boxes) {
            boolean on = !adding && b.path.equals(chosen);
            Theme.draw(g, on ? "button_active" : b == onBox ? "button_hover" : "button_normal", b.x, b.y, W, H);
            g.item(b.step == null ? JobWords.icon(task.when()) : JobWords.icon(b.step), b.x + 3, b.y + 3);
            ItemStack thing = b.step == null ? ItemStack.EMPTY : JobWords.thing(b.step);
            if (!thing.isEmpty()) FluidPicture.item(g, thing, b.x + W - 19, b.y + 3);
            int room = W - 24 - (thing.isEmpty() ? 4 : 21);
            Component title = b.step == null ? JobWords.title(task.when()) : JobWords.title(b.step), detail = b.step == null ? JobWords.detail(task.when()) : JobWords.detail(b.step);
            boolean one = detail.getString().isEmpty();
            Theme.text(g, font, Theme.fit(font, title, room), b.x + 22, b.y + (one ? 8 : 3), on ? Theme.GOLD : Theme.TEXT);
            if (!one) Theme.text(g, font, Theme.fit(font, detail, room), b.x + 22, b.y + 12, Theme.DIM);
        }
    }
}

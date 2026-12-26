package dev.siliconics.client.terminal;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.craft.Job;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.Jobs;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The list of craft jobs, shared by the terminal and the job monitor. */
final class JobTable {
    /** Three lines: what is made, how far it is, and what it waits for. */
    static final int ROW = 34;
    private static final int STEP = ROW + Layout.SPLIT, CANCEL = 46;

    private JobTable() {}

    static int fit(int height) { return (height + Layout.SPLIT) / STEP; }
    static int height(int rows) { return rows * STEP - Layout.SPLIT; }

    /** @param cancel called with the number of a job */
    static void draw(GuiGraphicsExtractor g, Font font, Pane pane, List<Jobs.Row> jobs, int from, int fit, int x, int y, int w, int mouseX, int mouseY, IntConsumer cancel) {
        if (jobs.isEmpty()) Theme.text(g, font, Text.of("jobs.none"), x + 1, y + 3, Theme.DIM);
        for (int i = from; i < jobs.size() && i - from < fit; i++) {
            Jobs.Row job = jobs.get(i);
            int top = y + (i - from) * STEP, left = x + Layout.PAD + 16 + Layout.GAP, right = x + w - Layout.PAD, room = right - CANCEL - Layout.GAP - left;
            Theme.row(g, x, top, w, ROW, slow(job) ? Theme.WARN : Theme.OK, false);
            Entries.draw(g, font, job.key(), x + Layout.PAD, top + 4);
            Component what = Text.of("jobs.what", Entries.amount(job.key(), job.amount()), Entries.name(job.key()));
            Theme.text(g, font, Theme.fit(font, what, room), left, top + 4, Theme.TEXT);
            Theme.meter(g, job.progress(), slow(job) ? Theme.Level.WARN : Theme.Level.OK, left, top + 14, room);
            Component state = Text.of("jobs.state." + job.reason().name().toLowerCase(Locale.ROOT), job.machine(), Text.size(job.ramMb() * 1_000));
            if (!job.part().isEmpty()) state = state.copy().append(" ").append(Component.translatable(job.part()));
            Theme.text(g, font, Theme.fit(font, state, right - left), left, top + 24, slow(job) || !job.part().isEmpty() ? Theme.WARN : Theme.DIM);
            pane.button(g, font, Text.of("jobs.cancel"), right - CANCEL, top + 5, CANCEL, mouseX, mouseY, true, () -> cancel.accept(job.id()));
        }
    }

    private static boolean slow(Jobs.Row job) {
        return job.reason() != Job.Reason.CRAFTING && job.reason() != Job.Reason.BATCHING;
    }
}

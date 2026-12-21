package dev.siliconics.client.terminal;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.craft.Job;
import dev.siliconics.terminal.Jobs;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The list of craft jobs, shared by the terminal and the job monitor. */
final class JobTable {
    static final int ROW = 32;

    private JobTable() {}

    /** @param cancel called with the number of a job */
    static void draw(GuiGraphicsExtractor g, Font font, Pane pane, List<Jobs.Row> jobs, int from, int x, int y, int w, int height, int mouseX, int mouseY, IntConsumer cancel) {
        if (jobs.isEmpty()) Theme.text(g, font, Text.of("jobs.none"), x, y + 4, Theme.DIM);
        for (int i = from; i < jobs.size() && (i - from + 1) * ROW <= height; i++) {
            Jobs.Row job = jobs.get(i);
            int top = y + (i - from) * ROW;
            Entries.draw(g, font, job.key(), x, top + 2);
            Component what = Text.of("jobs.what", Entries.amount(job.key(), job.amount()), Entries.name(job.key()));
            Theme.text(g, font, Theme.fit(font, what, w - 70), x + 20, top, Theme.TEXT);
            Theme.meter(g, job.progress(), slow(job) ? Theme.Level.WARN : Theme.Level.OK, x + 20, top + 10, w - 70);
            Component state = Text.of("jobs.state." + job.reason().name().toLowerCase(Locale.ROOT), job.machine(), Text.size(job.ramMb() * 1_000));
            if (!job.part().isEmpty()) state = state.copy().append(" ").append(Component.translatable(job.part()));
            Theme.text(g, font, Theme.fit(font, state, w - 20), x + 20, top + 20, slow(job) || !job.part().isEmpty() ? Theme.WARN : Theme.DIM);
            pane.button(g, font, Text.of("jobs.cancel"), x + w - 46, top + 2, 46, mouseX, mouseY, true, () -> cancel.accept(job.id()));
        }
    }

    private static boolean slow(Jobs.Row job) {
        return job.reason() != Job.Reason.CRAFTING && job.reason() != Job.Reason.BATCHING;
    }
}

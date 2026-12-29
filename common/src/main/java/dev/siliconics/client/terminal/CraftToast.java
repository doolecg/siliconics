package dev.siliconics.client.terminal;

import dev.siliconics.Text;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.GuiGraphics;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.Toast;
import dev.siliconics.terminal.TerminalPrefs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.toasts.GuiToast;
import net.minecraft.item.ItemStack;

/** The message in the corner that an order of this player is finished. Orders of the same thing that finish close together share one. */
final class CraftToast implements Toast {
    private static final long SHOWN_MS = 5_000;
    private static final int WORDS_X = 30;

    private final ResKey key;
    // Taken once, because a toast can outlast the world whose registries they come from.
    private final ItemStack icon;
    private final Component name;
    private long amount, since;
    private boolean changed;

    private CraftToast(ResKey key, long amount) {
        this.key = key;
        this.amount = amount;
        icon = Entries.icon(key);
        name = Entries.name(key);
    }

    static void show(ResKey key, long amount) {
        if (!TerminalPrefs.CRAFT_TOAST.get()) return;
        GuiToast toasts = Minecraft.getMinecraft().getToastGui();
        CraftToast there = toasts.getToast(CraftToast.class, key);
        if (there == null) toasts.add(new CraftToast(key, amount));
        else {
            there.amount += amount;
            there.changed = true;
        }
    }

    @Override public Object getToken() { return key; }

    @Override public boolean render(GuiGraphics graphics, GuiToast toasts, long shownMs) {
        if (changed) {
            since = shownMs;
            changed = false;
        }
        draw(new GuiGraphicsExtractor(graphics, 0, 0), toasts.getMinecraft().fontRenderer);
        return shownMs - since < SHOWN_MS;
    }

    private void draw(GuiGraphicsExtractor g, FontRenderer font) {
        Theme.window(g, 0, 0, width(), height(), false);
        Theme.slot(g, 7, 7);
        g.fakeItem(icon, 8, 8);
        Theme.text(g, font, Text.of("craft.finished"), WORDS_X, 7, Theme.OK);
        Theme.text(g, font, Theme.fit(font, Component.literal(Entries.amount(key, amount) + " ").append(name), width() - WORDS_X - 6), WORDS_X, 18, Theme.TEXT);
    }
}

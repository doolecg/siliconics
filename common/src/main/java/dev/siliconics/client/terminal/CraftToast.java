package dev.siliconics.client.terminal;

import dev.siliconics.Text;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.ResKey;
import dev.siliconics.terminal.TerminalPrefs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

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
    private Visibility wanted = Visibility.SHOW;

    private CraftToast(ResKey key, long amount) {
        this.key = key;
        this.amount = amount;
        icon = Entries.icon(key);
        name = Entries.name(key);
    }

    static void show(ResKey key, long amount) {
        if (!TerminalPrefs.CRAFT_TOAST.get()) return;
        ToastManager toasts = Minecraft.getInstance().gui.toastManager();
        CraftToast there = toasts.getToast(CraftToast.class, key);
        if (there == null) toasts.addToast(new CraftToast(key, amount));
        else {
            there.amount += amount;
            there.changed = true;
        }
    }

    @Override public Object getToken() { return key; }
    @Override public Visibility getWantedVisibility() { return wanted; }

    @Override public void update(ToastManager manager, long shownMs) {
        if (changed) {
            since = shownMs;
            changed = false;
        }
        wanted = shownMs - since >= SHOWN_MS * manager.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, Font font, long shownMs) {
        Theme.window(g, 0, 0, width(), height(), false);
        Theme.slot(g, 7, 7);
        if (!FluidPicture.marked(g, icon, 8, 8)) g.fakeItem(icon, 8, 8);
        Theme.text(g, font, Text.of("craft.finished"), WORDS_X, 7, Theme.OK);
        Theme.text(g, font, Theme.fit(font, Component.literal(Entries.amount(key, amount) + " ").append(name), width() - WORDS_X - 6), WORDS_X, 18, Theme.TEXT);
    }
}

package dev.siliconics.client.terminal;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.UnknownItem;
import dev.siliconics.client.ui.FluidPicture;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.terminal.Browse;
import dev.siliconics.core.terminal.Mirror;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** How keys look on the client: their pictures, names and the words a search can find them by. */
final class Entries {
    private Entries() {}

    private static Keys keys() { return Keys.in(Minecraft.getInstance().level.registryAccess()); }

    /** True for an item or fluid that this game cannot make, for instance because its mod was removed. */
    static boolean unknown(ResKey key) {
        if (key.kind() == ResKey.Kind.GAS) return !Keys.chemical(key);
        return key.kind() == ResKey.Kind.ITEM ? keys().stack(key, 1).isEmpty() : Keys.fluid(key) == null || keys().patch(key) == null;
    }

    static Component name(ResKey key) {
        return !unknown(key) ? keys().name(key) : Text.of(switch (key.kind()) { case ITEM -> "terminal.unknown_item"; case FLUID -> "terminal.unknown_fluid"; case GAS -> "terminal.unknown_chemical"; }, key.id());
    }

    /** The stack that {@link FluidPicture} draws for a key; a chemical is a picture of its own. Empty if there is no picture. */
    static ItemStack icon(ResKey key) {
        return key.kind() == ResKey.Kind.ITEM && unknown(key) ? UnknownItem.of(key) : keys().shown(key);
    }

    static void draw(GuiGraphicsExtractor g, Font font, ResKey key, int x, int y) {
        ItemStack icon = icon(key);
        if (!icon.isEmpty()) FluidPicture.item(g, icon, x, y);
        else Theme.text(g, font, Component.literal(name(key).getString(1)), x + 5, y + 4, Theme.TEXT);
    }

    /** A count with its unit: fluids are stored in thousandths of a bucket. */
    static String amount(ResKey key, long count) {
        boolean item = key.kind() == ResKey.Kind.ITEM;
        return (count >= Drive.ENDLESS ? Text.brief(count) : item ? Text.count(count) : Text.number(count / 1_000.0)) + (item ? "" : " B");
    }

    /** A sample's amount on its slot, which has room for few letters: items, or buckets and thousandths of one. */
    static String slotAmount(boolean fluid, long amount) {
        if (!fluid) return Text.brief(amount);
        if (amount < 1_000) return amount + "mB";
        return (amount < 100_000 ? Text.number(amount / 100 / 10.0) : Text.brief(amount / 1_000)) + "B";
    }

    /** One entry of the list, with the text a search looks at. The tooltip is only built if a search asks for it. */
    static final class Entry implements Browse.Item {
        final Mirror.Entry mirrored;
        private String name, tooltip;
        private List<String> tags;
        private ItemStack icon;
        private Component letter;

        Entry(Mirror.Entry mirrored) { this.mirrored = mirrored; }

        ResKey key() { return mirrored.key(); }

        ItemStack icon() {
            if (icon == null) icon = Entries.icon(key());
            return icon;
        }

        void draw(GuiGraphicsExtractor g, Font font, int x, int y) {
            ItemStack stack = icon();
            if (!stack.isEmpty()) FluidPicture.item(g, stack, x, y);
            else {
                if (letter == null) letter = Component.literal(Entries.name(key()).getString(1));
                Theme.text(g, font, letter, x + 5, y + 4, Theme.TEXT);
            }
        }

        @Override public String name() {
            if (name == null) name = Entries.name(key()).getString();
            return name;
        }
        @Override public String mod() {
            String id = key().id();
            return id.substring(0, Math.max(0, id.indexOf(':')));
        }
        @Override public List<String> tags() {
            if (tags == null) {
                ItemStack stack = key().kind() == ResKey.Kind.ITEM && !Entries.unknown(key()) ? icon() : ItemStack.EMPTY;
                tags = stack.isEmpty() ? List.of() : stack.getItemHolder().tags().map(t -> t.location().toString()).toList();
            }
            return tags;
        }
        @Override public String tooltip() {
            if (tooltip == null) tooltip = lines().stream().map(Component::getString).collect(Collectors.joining("\n"));
            return tooltip;
        }
        /** What the thing itself says when a player points at it. */
        List<Component> lines() {
            if (key().kind() == ResKey.Kind.ITEM) return Screen.getTooltipFromItem(Minecraft.getInstance(), icon());
            Component name = Entries.name(key());
            return Entries.unknown(key()) ? List.of(name, UnknownItem.why(key()).copy().withStyle(ChatFormatting.GRAY)) : List.of(name);
        }
        @Override public long count() { return mirrored.count(); }
        @Override public boolean craftable() { return mirrored.craftable(); }
    }
}

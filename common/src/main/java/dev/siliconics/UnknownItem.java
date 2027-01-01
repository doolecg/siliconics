package dev.siliconics;

import dev.siliconics.mc.Lookups;
import net.minecraft.world.level.Level;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.GraphCodecs;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.DataComponentType;
import net.minecraft.network.chat.Component;
import dev.siliconics.mc.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;

/**
 * Stands for a stored item that this game no longer has, so that a player can take it out of storage and throw it away.
 * It remembers what it was. {@link Keys} reads it as that item, so storing it again gives the first item back.
 */
public final class UnknownItem extends Item {
    private static final Reg.Entry<DataComponentType<ResKey>> KEY = Reg.component("unknown_key", GraphCodecs.KEY, ByteBufCodecs.fromCodecWithRegistries(GraphCodecs.KEY));
    public static final Reg.Entry<UnknownItem> ITEM = Reg.hiddenItem("unknown_item", UnknownItem::new);

    public UnknownItem(Properties properties) { super(properties); }

    /** Loads this class, so its entries are in the list when the registries open. */
    public static void register() {}

    public static ItemStack of(ResKey key) {
        ItemStack out = new ItemStack(ITEM.get());
        out.set(KEY.get(), key);
        return out;
    }

    /** What a stack with this data stands for, or null if it stands for nothing. */
    static @Nullable ResKey key(DataComponentPatch patch) {
        // Null if the patch says nothing about the key, and empty if it takes the key away.
        Optional<? extends ResKey> found = patch.get(KEY.get());
        ResKey key = found == null ? null : found.orElse(null);
        return key != null && key.kind() == ResKey.Kind.ITEM ? key : null;
    }

    /** Tells a player why this game cannot show a stored item or fluid. */
    public static Component why(ResKey key) {
        boolean gone = Keys.item(key) == null && Keys.fluid(key) == null;
        return gone ? Text.of("terminal.unknown_mod", key.id().substring(0, Math.max(0, key.id().indexOf(':')))) : Text.of("terminal.unknown_data");
    }

    @Override public Component getName(ItemStack stack) {
        ResKey key = key(stack.getComponentsPatch());
        return key == null ? super.getName(stack) : Text.of("terminal.unknown_item", key.id());
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> lines, TooltipFlag flag) {
        ResKey key = key(stack.getComponentsPatch());
        if (key == null || !((Object) Lookups.of(context) instanceof RegistryAccess registries)) return;
        boolean back = !Keys.in(registries).stack(key, 1).isEmpty();
        lines.add((back ? Text.of("unknown_item.back") : why(key)).copy().withStyle(ChatFormatting.GRAY));
    }
}

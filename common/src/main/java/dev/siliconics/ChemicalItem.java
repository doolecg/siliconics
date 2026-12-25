package dev.siliconics;

import com.mojang.serialization.Codec;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Shows a chemical where a window can only show an item, as a bucket does for a fluid. No player ever gets one. */
public final class ChemicalItem extends Item {
    private static final Reg.Entry<DataComponentType<String>> ID = Reg.component("chemical_id", Codec.STRING, ByteBufCodecs.STRING_UTF8);
    public static final Reg.Entry<ChemicalItem> ITEM = Reg.hiddenItem("chemical", ChemicalItem::new);

    public ChemicalItem(Properties properties) { super(properties); }

    /** Loads this class, so its entries are in the list when the registries open. */
    public static void register() {}

    public static ItemStack of(ResKey key) {
        ItemStack out = new ItemStack(ITEM.get());
        out.set(ID.get(), key.id());
        return out;
    }

    /** The chemical it shows, or null if the game does not know it. */
    public static @Nullable ResKey key(ItemStack stack) {
        String id = stack.get(ID.get());
        ResKey key = id == null ? null : ResKey.gas(id);
        return key != null && Platform.GET.chemicals().exists(key) ? key : null;
    }

    @Override public Component getName(ItemStack stack) {
        ResKey key = key(stack);
        return key == null ? super.getName(stack) : Platform.GET.chemicals().name(key);
    }
}

package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import org.jspecify.annotations.Nullable;

/** The data that the game itself knows in newer versions. The tag of an older stack holds some of it in its own way. */
public final class DataComponents {
    private DataComponents() {}
    private static <T> DataComponentType<T> own(String name, Codec<T> codec) {
        DataComponentType<T> t = new DataComponentType<>(codec);
        t.named(new ResourceLocation(name));
        return t;
    }
    /** Only the mod's own items hold this many or few. */
    public static final DataComponentType<Integer> MAX_STACK_SIZE = own("max_stack_size", Codec.intRange(1, 64));
    public static final DataComponentType<ItemContainerContents> CONTAINER = new DataComponentType<>(ItemContainerContents.CODEC) {
        /** What a shulker box holds is read too. */
        @Override public @Nullable ItemContainerContents read(@Nullable NBTTagCompound tag) {
            ItemContainerContents own = super.read(tag);
            if (own != null || tag == null || !tag.getCompoundTag("BlockEntityTag").hasKey("Items", Constants.NBT.TAG_LIST)) return own;
            NBTTagCompound box = tag.getCompoundTag("BlockEntityTag");
            NonNullList<ItemStack> in = NonNullList.withSize(256, ItemStack.EMPTY);
            ItemStackHelper.loadAllItems(box, in);
            return ItemContainerContents.fromItems(in);
        }
    };
    static { CONTAINER.named(new ResourceLocation("container")); }
    public static final DataComponentType<NBTTagCompound> BLOCK_ENTITY_DATA = new DataComponentType<>(GameCodecs.TAG) {
        @Override public @Nullable NBTTagCompound read(@Nullable NBTTagCompound tag) { return tag != null && tag.hasKey("BlockEntityTag", Constants.NBT.TAG_COMPOUND) ? tag.getCompoundTag("BlockEntityTag") : null; }
    };
    /** The loot table of a chest nobody has opened yet. */
    public static final DataComponentType<String> CONTAINER_LOOT = new DataComponentType<>(Codec.STRING) {
        @Override public @Nullable String read(@Nullable NBTTagCompound tag) { return tag != null && tag.getCompoundTag("BlockEntityTag").hasKey("LootTable") ? tag.getCompoundTag("BlockEntityTag").getString("LootTable") : null; }
    };
    public static final DataComponentType<ItemLore> LORE = new DataComponentType<>(Codec.unit(new ItemLore(List.of()))) {
        @Override public @Nullable ItemLore read(@Nullable NBTTagCompound tag) {
            NBTTagList lines = tag == null ? new NBTTagList() : tag.getCompoundTag("display").getTagList("Lore", Constants.NBT.TAG_STRING);
            if (lines.isEmpty()) return null;
            List<Component> out = new ArrayList<>();
            for (int i = 0; i < lines.tagCount(); i++) out.add(Component.literal(lines.getStringTagAt(i)));
            return new ItemLore(out);
        }
        @Override public @Nullable NBTTagCompound write(@Nullable NBTTagCompound tag, @Nullable ItemLore lore) {
            NBTTagCompound out = tag == null ? new NBTTagCompound() : tag, display = out.getCompoundTag("display");
            if (lore == null) display.removeTag("Lore");
            else {
                NBTTagList lines = new NBTTagList();
                for (Component line : lore.lines()) lines.appendTag(new NBTTagString(line.coded()));
                display.setTag("Lore", lines);
            }
            if (display.isEmpty()) out.removeTag("display");
            else out.setTag("display", display);
            return out.isEmpty() ? null : out;
        }
    };
}

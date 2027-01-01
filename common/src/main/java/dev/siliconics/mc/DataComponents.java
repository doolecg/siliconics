package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The data that the game itself knows on newer versions. A stack of this version keeps it in its tag in its own way. */
public final class DataComponents {
    private DataComponents() {}
    private static final String BLOCK = "BlockEntityTag", DISPLAY = "display";

    private static ResourceLocation id(String name) { return new ResourceLocation(name); }

    /** A stack that stacks less than its item does. A mixin of the loader reads it. */
    public static final DataComponentType<Integer> MAX_STACK_SIZE = new DataComponentType<>(id("max_stack_size"), Codec.intRange(1, 64));

    public static final DataComponentType<Component> CUSTOM_NAME = new DataComponentType<>(id("custom_name"), Codec.STRING.xmap(Component::literal, Component::getString)) {
        @Override public @Nullable Component read(@Nullable CompoundTag tag) {
            if (tag == null || !tag.getCompound(DISPLAY).contains("Name", Tag.TAG_STRING)) return null;
            return Component.Serializer.fromJson(tag.getCompound(DISPLAY).getString("Name"));
        }
        @Override public @Nullable CompoundTag write(@Nullable CompoundTag tag, @Nullable Component name) {
            return display(tag, "Name", name == null ? null : StringTag.valueOf(Component.Serializer.toJson(name)));
        }
    };
    public static final DataComponentType<ItemLore> LORE = new DataComponentType<>(id("lore"), Codec.unit(new ItemLore(List.of()))) {
        @Override public @Nullable ItemLore read(@Nullable CompoundTag tag) {
            ListTag lines = tag == null ? new ListTag() : tag.getCompound(DISPLAY).getList("Lore", Tag.TAG_STRING);
            if (lines.isEmpty()) return null;
            List<Component> out = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) out.add(Component.Serializer.fromJson(lines.getString(i)));
            return new ItemLore(out);
        }
        @Override public @Nullable CompoundTag write(@Nullable CompoundTag tag, @Nullable ItemLore lore) {
            ListTag lines = new ListTag();
            if (lore != null) for (Component line : lore.lines()) lines.add(StringTag.valueOf(Component.Serializer.toJson(line)));
            return display(tag, "Lore", lore == null ? null : lines);
        }
    };
    private static @Nullable CompoundTag display(@Nullable CompoundTag tag, String name, @Nullable Tag value) {
        CompoundTag out = tag == null ? new CompoundTag() : tag, display = out.getCompound(DISPLAY);
        if (value == null) display.remove(name);
        else display.put(name, value);
        if (display.isEmpty()) out.remove(DISPLAY);
        else out.put(DISPLAY, display);
        return out.isEmpty() ? null : out;
    }

    public static final DataComponentType<ItemContainerContents> CONTAINER = new DataComponentType<>(id("container"), ItemContainerContents.CODEC) {
        /** What a shulker box holds is read too. */
        @Override public @Nullable ItemContainerContents read(@Nullable CompoundTag tag) {
            ItemContainerContents own = super.read(tag);
            if (own != null || tag == null || !tag.getCompound(BLOCK).contains("Items", Tag.TAG_LIST)) return own;
            NonNullList<ItemStack> in = NonNullList.withSize(256, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag.getCompound(BLOCK), in);
            return ItemContainerContents.fromItems(in);
        }
    };
    public static final DataComponentType<ItemContainerContents> BUNDLE_CONTENTS = list("bundle_contents", "Items");
    public static final DataComponentType<ItemContainerContents> CHARGED_PROJECTILES = list("charged_projectiles", "ChargedProjectiles");
    private static DataComponentType<ItemContainerContents> list(String name, String key) {
        return new DataComponentType<>(id(name), ItemContainerContents.CODEC) {
            @Override public @Nullable ItemContainerContents read(@Nullable CompoundTag tag) {
                if (tag == null || tag.getList(key, Tag.TAG_COMPOUND).isEmpty()) return null;
                return ItemContainerContents.fromItems(tag.getList(key, Tag.TAG_COMPOUND).stream().map(t -> ItemStack.of((CompoundTag) t)).toList());
            }
        };
    }

    public static final DataComponentType<CustomData> BLOCK_ENTITY_DATA = new DataComponentType<>(id("block_entity_data"), CustomData.CODEC) {
        @Override public @Nullable CustomData read(@Nullable CompoundTag tag) { return tag != null && tag.contains(BLOCK, Tag.TAG_COMPOUND) ? CustomData.of(tag.getCompound(BLOCK)) : null; }
        @Override public @Nullable CompoundTag write(@Nullable CompoundTag tag, @Nullable CustomData data) {
            CompoundTag out = tag == null ? new CompoundTag() : tag;
            if (data == null) out.remove(BLOCK);
            else out.put(BLOCK, data.copyTag());
            return out.isEmpty() ? null : out;
        }
    };
    /** The loot table of a chest nobody has opened yet. */
    public static final DataComponentType<String> CONTAINER_LOOT = new DataComponentType<>(id("container_loot"), Codec.STRING) {
        @Override public @Nullable String read(@Nullable CompoundTag tag) { return tag != null && tag.getCompound(BLOCK).contains("LootTable") ? tag.getCompound(BLOCK).getString("LootTable") : null; }
    };
}

package dev.siliconics.mc;

import net.minecraft.util.SoundEvent;

/** Sounds of the game under the names of newer versions. Where one came later, the nearest older one is used. */
public final class SoundEvents {
    private SoundEvents() {}
    public static final SoundEvent BUCKET_EMPTY = net.minecraft.init.SoundEvents.ITEM_BUCKET_EMPTY, BUCKET_EMPTY_LAVA = net.minecraft.init.SoundEvents.ITEM_BUCKET_EMPTY_LAVA, BUCKET_FILL = net.minecraft.init.SoundEvents.ITEM_BUCKET_FILL,
            BUCKET_FILL_LAVA = net.minecraft.init.SoundEvents.ITEM_BUCKET_FILL_LAVA, ITEM_FRAME_PLACE = net.minecraft.init.SoundEvents.ENTITY_ITEMFRAME_PLACE, DYE_USE = net.minecraft.init.SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM;
}

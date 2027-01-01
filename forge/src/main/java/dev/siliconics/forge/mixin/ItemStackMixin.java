package dev.siliconics.forge.mixin;

import dev.siliconics.mc.StackData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.CapabilityProvider;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

/** Gives every stack the data methods of newer versions. */
@Mixin(ItemStack.class)
@SuppressWarnings("UnstableApiUsage")
abstract class ItemStackMixin extends CapabilityProvider<ItemStack> implements StackData {
    private ItemStackMixin() { super(ItemStack.class); }

    @Override public @Nullable CompoundTag siliconics$attached() { return serializeCaps(); }
    @Override public void siliconics$attach(CompoundTag attached) { deserializeCaps(attached); }
}

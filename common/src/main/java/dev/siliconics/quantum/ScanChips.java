package dev.siliconics.quantum;

import net.minecraft.world.level.Level;
import java.util.List;
import dev.siliconics.Text;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;

/** Scan chips: blank ones, and written ones that name the item a replicator may make. */
public final class ScanChips {
    private ScanChips() {}

    public static final class Chip extends Item {
        Chip(Properties properties) { super(properties); }

        @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Item scanned = scanned(stack);
            Component line = scanned == null ? Text.of("scan_chip.blank") : Text.of("scan_chip.holds", new ItemStack(scanned).getHoverName());
            lines.accept(line.copy().withStyle(ChatFormatting.GRAY));
        }
    }

    public static ItemStack written(Item item) {
        ItemStack chip = new ItemStack(Quantum.SCAN_CHIP.get());
        chip.set(Quantum.SCAN.get(), BuiltInRegistries.ITEM.getKey(item));
        return chip;
    }

    /** The item on a written chip, or null for a blank chip, anything else, or an item of a mod that is gone. */
    public static @Nullable Item scanned(ItemStack stack) {
        ResourceLocation id = stack.is(Quantum.SCAN_CHIP.get()) ? stack.get(Quantum.SCAN.get()) : null;
        return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    static boolean blank(ItemStack stack) { return stack.is(Quantum.SCAN_CHIP.get()) && stack.get(Quantum.SCAN.get()) == null; }
}

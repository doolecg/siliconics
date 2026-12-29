package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import org.jspecify.annotations.Nullable;

/** Scan chips: blank ones, and written ones that name the item a replicator may make. */
public final class ScanChips {
    private ScanChips() {}

    public static final class Chip extends BaseItem {
        Chip(ItemProperties properties) { super(properties); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Kind scanned = scanned(stack);
            Component line = scanned == null ? Text.of("scan_chip.blank") : Text.of("scan_chip.holds", Stacks.getHoverName(scanned.stack(1)));
            lines.accept(line.copy().withStyle(TextFormatting.GRAY));
        }
    }

    public static ItemStack written(Kind item) {
        ItemStack chip = Stacks.of(Quantum.SCAN_CHIP.get());
        Stacks.set(chip, Quantum.SCAN.get(), item.id());
        return chip;
    }

    /** The item on a written chip, or null for a blank chip, anything else, or an item of a mod that is gone. */
    public static @Nullable Kind scanned(ItemStack stack) {
        ResourceLocation id = Stacks.is(stack, Quantum.SCAN_CHIP.get()) ? Stacks.get(stack, Quantum.SCAN.get()) : null;
        Kind kind = id == null ? Kind.NONE : Kind.of(id);
        return kind.isEmpty() ? null : kind;
    }

    static boolean blank(ItemStack stack) { return Stacks.is(stack, Quantum.SCAN_CHIP.get()) && Stacks.get(stack, Quantum.SCAN.get()) == null; }
}

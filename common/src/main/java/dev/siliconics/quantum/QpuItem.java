package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.core.quantum.Qpu;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

/** A quantum processor. Its tooltip shows the qubits it has left. */
public final class QpuItem extends BaseItem {
    QpuItem(ItemProperties properties) { super(properties.stacksTo(1)); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        Qpu qpu = Qpus.of(context.registries(), stack);
        if (qpu == null) return;
        lines.accept(Text.of("qpu.qubits", Text.count(qpu.qubits()), Text.count(qpu.rated())).copy().withStyle(qpu.damaged() ? TextFormatting.YELLOW : TextFormatting.GRAY));
        if (qpu.damaged()) lines.accept(Text.of("qpu.damaged").copy().withStyle(TextFormatting.GRAY));
    }
}

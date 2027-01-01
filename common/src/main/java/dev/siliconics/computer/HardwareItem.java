package dev.siliconics.computer;

import dev.siliconics.mc.Lookups;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import java.util.List;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.sim.PartSpec;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** An item that goes in a computer. Its tooltip gives its figures, which come from its {@link Part} file. */
public class HardwareItem extends Item {
    public HardwareItem(Properties properties) { super(properties.stacksTo(16)); }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        PartSpec p = Part.of(Lookups.of(context), stack);
        if (p != null) describe(p, l -> lines.accept(l.copy().withStyle(ChatFormatting.GRAY)));
    }

    /** One line for each figure, in plain words. */
    public static void describe(PartSpec p, Consumer<Component> lines) {
        switch (p.type()) {
            case CPU -> lines.accept(Text.of("part.cpu", p.cores(), Text.number(p.ghz())));
            case RAM -> lines.accept(Text.of("part.ram", Text.number(p.gb()), Text.count((long) (p.gb() * 1_000))));
            case GPU -> lines.accept(Text.of("part.gpu", p.units()));
            case NIC -> lines.accept(Text.of("part.nic", p.ports(), Text.number(p.gbps())));
            case PSU -> lines.accept(Text.of("part.psu", Text.number(p.watts())));
            case COOLER -> lines.accept(Text.of("part.cooler", Text.number(p.cooling())));
            case DRIVE -> {
                if (p.source() != null) lines.accept(Text.of("part.source", Keys.in(RegistryAccess.EMPTY).name(p.source())));
                else lines.accept(Text.of("part.drive", Text.size(p.gb() * 1_000_000), Text.count((long) p.stat("ops"))));
                if (p.stat("hours") > 0) lines.accept(Text.of("part.wear_hours", Text.number(p.stat("hours"))));
                if (p.stat("writes") > 0) lines.accept(Text.of("part.wear_writes", Text.count((long) p.stat("writes"))));
                if (p.stat("cold") > 0) lines.accept(Text.of("part.needs_cold"));
            }
            case QPU -> lines.accept(Text.of("part.qpu", p.qubits()));
            case RADIO -> lines.accept(Text.of("part.radio", Text.count((long) p.stat("range")), Text.number(p.stat("link"))));
            case BOARD -> {
                for (String slot : new String[] {"ram", "gpu", "nic", "drive", "m2"}) {
                    double n = p.stat("slots." + slot);
                    if (n > 0) lines.accept(Text.of("part.slots." + slot.toLowerCase(Locale.ROOT), Text.number(n)));
                }
            }
        }
        if (p.type() != dev.siliconics.core.sim.PartType.PSU && p.watts() > 0) lines.accept(Text.of("part.draws", Text.number(p.watts())));
        lines.accept(Text.of("part.tier", p.tier()));
    }
}

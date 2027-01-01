package dev.siliconics.mc;

import java.util.List;
import net.minecraft.network.chat.Component;

/** The lines under the name of a stack. */
public record ItemLore(List<Component> lines) {}

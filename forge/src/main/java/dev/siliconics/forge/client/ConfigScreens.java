package dev.siliconics.forge.client;

import dev.siliconics.Siliconics;
import dev.siliconics.forge.SiliconicsForge;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.IConfigElement;
import org.jspecify.annotations.Nullable;

/** The settings behind the button in the list of mods. */
public final class ConfigScreens implements IModGuiFactory {
    @Override public void initialize(Minecraft mc) {}
    @Override public boolean hasConfigGui() { return true; }
    @Override public GuiScreen createConfigGui(GuiScreen from) {
        List<IConfigElement> sections = new ArrayList<>();
        Configuration file = SiliconicsForge.config.file;
        for (String name : file.getCategoryNames()) {
            ConfigCategory section = file.getCategory(name);
            if (!section.isChild()) sections.add(new ConfigElement(section.setLanguageKey(Siliconics.ID + ".config." + name)));
        }
        return new GuiConfig(from, sections, Siliconics.ID, false, false, "Siliconics");
    }
    @Override public @Nullable Set<RuntimeOptionCategoryElement> runtimeGuiCategories() { return null; }
}

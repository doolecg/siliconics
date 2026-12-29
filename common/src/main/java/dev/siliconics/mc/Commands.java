package dev.siliconics.mc;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import net.minecraft.server.MinecraftServer;

public record Commands(MinecraftServer server) {
    public static final int LEVEL_GAMEMASTERS = 2, LEVEL_OWNERS = 4;
    public static LiteralArgumentBuilder<CommandSourceStack> literal(String name) { return LiteralArgumentBuilder.literal(name); }
    public static <T> RequiredArgumentBuilder<CommandSourceStack, T> argument(String name, ArgumentType<T> type) { return RequiredArgumentBuilder.argument(name, type); }
    public void performPrefixedCommand(CommandSourceStack by, String command) { server.getCommandManager().executeCommand(by.vanilla(), command); }
}

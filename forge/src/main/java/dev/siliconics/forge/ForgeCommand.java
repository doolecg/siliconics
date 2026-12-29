package dev.siliconics.forge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.CommandNode;
import dev.siliconics.Hooks;
import dev.siliconics.mc.CommandSourceStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import org.jspecify.annotations.Nullable;

/** One command of the mod, handed on to the tree of commands that newer versions have. */
final class ForgeCommand extends CommandBase {
    private final CommandDispatcher<CommandSourceStack> tree;
    private final CommandNode<CommandSourceStack> node;

    private ForgeCommand(CommandDispatcher<CommandSourceStack> tree, CommandNode<CommandSourceStack> node) { this.tree = tree; this.node = node; }

    static void register(FMLServerStartingEvent event) {
        CommandDispatcher<CommandSourceStack> tree = new CommandDispatcher<>();
        Hooks.run(Hooks.COMMANDS, tree);
        for (CommandNode<CommandSourceStack> node : tree.getRoot().getChildren()) event.registerServerCommand(new ForgeCommand(tree, node));
    }

    private String line(String[] words) { return words.length == 0 ? getName() : getName() + " " + String.join(" ", words); }

    @Override public String getName() { return node.getName(); }
    @Override public String getUsage(ICommandSender sender) { return "/" + getName() + " " + String.join(" | ", tree.getSmartUsage(node, CommandSourceStack.of(sender)).values()); }
    @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) { return node.canUse(CommandSourceStack.of(sender)); }

    @Override public void execute(MinecraftServer server, ICommandSender sender, String[] words) throws CommandException {
        try {
            tree.execute(line(words), CommandSourceStack.of(sender));
        } catch (CommandSyntaxException e) {
            throw new CommandException("%s", e.getMessage());
        }
    }

    @Override public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] words, @Nullable BlockPos at) {
        String line = line(words);
        int last = line.lastIndexOf(' ') + 1;
        List<String> out = new ArrayList<>();
        for (Suggestion s : tree.getCompletionSuggestions(tree.parse(line, CommandSourceStack.of(sender))).join().getList()) {
            String whole = s.apply(line);
            if (whole.length() > last) out.add(whole.substring(last));
        }
        return out;
    }
}

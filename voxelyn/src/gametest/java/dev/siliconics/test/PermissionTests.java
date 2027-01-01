package dev.siliconics.test;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import dev.siliconics.Hooks;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;

/** Who may run the commands, as the staff of a server set it with {@code /perm}. */
final class PermissionTests {
    private static final List<String> ALL = List.of("profile", "comms announce", "comms mute", "comms unmute", "comms links", "comms cut");

    /** What the server holds its commands in. It keeps that to itself. */
    private static CommandDispatcher<CommandSourceStack> dispatcher;

    private PermissionTests() {}

    // Alone, because it changes what every player on the server may do.
    static void register() {
        Hooks.COMMANDS.add(d -> dispatcher = d);
        SharedGameTests.alone("staffChooseWhoRunsCommands", 20, PermissionTests::staffChooseWhoRunsCommands);
    }

    private static void staffChooseWhoRunsCommands(GameTestHelper h) {
        Bench b = new Bench(h);
        MinecraftServer server = h.getLevel().getServer();
        usable(b, List.of(), "commands of a player");
        b.check(!runs(b, "siliconics comms links"), "a player listed the links");

        // An operator of the test server has no level unless one is named.
        server.getPlayerList().op(b.player.nameAndId(), Optional.of(LevelBasedPermissionSet.GAMEMASTER), Optional.empty());
        usable(b, ALL, "commands of an operator");
        server.getPlayerList().deop(b.player.nameAndId());
        usable(b, List.of(), "commands of a former operator");

        try {
            staff(server, "allow siliconics.command.comms.mute");
            staff(server, "allow siliconics.command.comms.links");
            usable(b, List.of("comms mute", "comms unmute", "comms links"), "commands of a player who was given two rights");
            b.check(!runs(b, "siliconics profile"), "a player who may not see the profile saw it");
            b.check(runs(b, "siliconics comms links"), "a player who may list the links cannot");
            staff(server, "clear siliconics.command.comms.mute");
            staff(server, "clear siliconics.command.comms.links");
            staff(server, "allow siliconics.command.*");
            usable(b, ALL, "commands of a player who may run all");
        } finally {
            staff(server, "clear siliconics.command.comms.mute");
            staff(server, "clear siliconics.command.comms.links");
            staff(server, "clear siliconics.command.*");
        }
        usable(b, List.of(), "commands once the right is gone");
        h.succeed();
    }

    private static void staff(MinecraftServer server, String change) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "perm group default " + change);
    }
    private static void usable(Bench b, List<String> wanted, String what) {
        CommandSourceStack source = b.player.createCommandSourceStack();
        List<String> found = ALL.stream().filter(command -> {
            CommandNode<CommandSourceStack> at = dispatcher.getRoot().getChild("siliconics");
            for (String word : command.split(" ")) if (!(at = at.getChild(word)).canUse(source)) return false;
            return true;
        }).toList();
        b.check(found.equals(wanted), what + ": " + found);
    }
    /** Whether it works when they type it. */
    private static boolean runs(Bench b, String command) {
        boolean[] worked = {false};
        b.h.getLevel().getServer().getCommands().performPrefixedCommand(b.player.createCommandSourceStack().withCallback((success, result) -> worked[0] = success), command);
        return worked[0];
    }
}

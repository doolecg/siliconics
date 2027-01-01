package dev.siliconics.comms;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.siliconics.Hooks;
import dev.siliconics.Text;
import dev.siliconics.far.MessageLinks;
import dev.siliconics.platform.Platform;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.server.players.NameAndId;
import org.jspecify.annotations.Nullable;

/** What operators can do about messages. None of these reads anybody's mail. */
final class CommsCommands {
    /** Links shown at once. A chat window holds no more. */
    private static final int SHOWN = 50;

    private CommsCommands() {}

    static void register() { Hooks.COMMANDS.add(CommsCommands::commands); }

    private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("siliconics").requires(Platform.GET.seesCommands()).then(Commands.literal("comms")
                .then(Commands.literal("announce").requires(Platform.GET.mayRun("comms.announce")).then(Commands.argument("text", StringArgument.greedyString()).executes(CommsCommands::announce)))
                .then(Commands.literal("mute").requires(Platform.GET.mayRun("comms.mute")).then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> mute(c, 0))
                        .then(Commands.argument("minutes", IntegerArgument.integer(1)).executes(c -> mute(c, IntegerArgument.getInteger(c, "minutes"))))))
                .then(Commands.literal("unmute").requires(Platform.GET.mayRun("comms.mute")).then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(CommsCommands::unmute)))
                .then(Commands.literal("links").requires(Platform.GET.mayRun("comms.links")).executes(c -> links(c.getSource(), null))
                        .then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> links(c.getSource(), players(c).iterator().next()))))
                .then(Commands.literal("cut").requires(Platform.GET.mayRun("comms.cut")).then(Commands.argument("link", IntegerArgument.integer(1)).executes(CommsCommands::cut)))));
    }

    private static Collection<NameAndId> players(CommandContext<CommandSourceStack> c) throws CommandSyntaxException { return GameProfileArgument.getGameProfiles(c, "player"); }

    private static int announce(CommandContext<CommandSourceStack> c) {
        Comms.announce(c.getSource().getServer(), StringArgument.getString(c, "text"));
        c.getSource().sendSuccess(() -> Text.of("comms.command.announced"), true);
        return 1;
    }

    /** @param minutes 0 for as long as nobody lifts it */
    private static int mute(CommandContext<CommandSourceStack> c, int minutes) throws CommandSyntaxException {
        CommsData data = CommsData.of(c.getSource().getServer());
        long until = minutes == 0 ? Long.MAX_VALUE : System.currentTimeMillis() + minutes * 60_000L;
        for (NameAndId p : players(c)) {
            data.muted.put(p.id(), until);
            c.getSource().sendSuccess(() -> minutes == 0 ? Text.of("comms.command.muted", p.name()) : Text.of("comms.command.muted_for", p.name(), minutes), true);
        }
        data.setDirty();
        return players(c).size();
    }
    private static int unmute(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CommsData data = CommsData.of(c.getSource().getServer());
        int lifted = 0;
        for (NameAndId p : players(c)) {
            boolean was = data.muted.remove(p.id()) != null;
            if (was) lifted++;
            c.getSource().sendSuccess(() -> Text.of(was ? "comms.command.unmuted" : "comms.command.not_muted", p.name()), was);
        }
        data.setDirty();
        return lifted;
    }

    private static int links(CommandSourceStack source, @Nullable NameAndId of) {
        UUID owner = of == null ? null : of.id();
        List<MessageLinks.Listed> all = MessageLinks.list(source.getServer()).stream().filter(l -> owner == null || l.a().owner().equals(owner) || l.b().owner().equals(owner)).toList();
        source.sendSuccess(() -> Text.of("comms.command.links", all.size()), false);
        for (MessageLinks.Listed l : all.subList(0, Math.min(SHOWN, all.size()))) source.sendSuccess(() -> MessageLinks.line(source.getServer(), l), false);
        return all.size();
    }
    private static int cut(CommandContext<CommandSourceStack> c) {
        int id = IntegerArgument.getInteger(c, "link");
        if (!MessageLinks.cut(c.getSource().getServer(), id)) {
            c.getSource().sendFailure(Text.of("comms.command.no_link", id));
            return 0;
        }
        c.getSource().sendSuccess(() -> Text.of("comms.command.cut", id), true);
        return 1;
    }
}

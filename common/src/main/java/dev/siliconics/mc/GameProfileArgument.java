package dev.siliconics.mc;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.command.CommandException;
import net.minecraft.command.EntitySelector;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

/** The name of a player, who need not be online, or a selector such as {@code @a}. */
public final class GameProfileArgument implements ArgumentType<String> {
    private static final SimpleCommandExceptionType UNKNOWN = new SimpleCommandExceptionType(() -> "No such player");
    public static GameProfileArgument gameProfile() { return new GameProfileArgument(); }
    @Override public String parse(StringReader in) {
        int from = in.getCursor();
        while (in.canRead() && in.peek() != ' ') in.skip();
        return in.getString().substring(from, in.getCursor());
    }
    public static Collection<GameProfile> getGameProfiles(CommandContext<CommandSourceStack> c, String name) throws CommandSyntaxException {
        MinecraftServer s = c.getSource().getServer();
        String wanted = c.getArgument(name, String.class);
        if (wanted.startsWith("@")) {
            List<GameProfile> all;
            try {
                all = EntitySelector.getPlayers(c.getSource().sender(), wanted).stream().map(EntityPlayer::getGameProfile).toList();
            } catch (CommandException e) {
                throw UNKNOWN.create();
            }
            if (all.isEmpty()) throw UNKNOWN.create();
            return all;
        }
        EntityPlayerMP online = s.getPlayerList().getPlayerByUsername(wanted);
        GameProfile found = online != null ? online.getGameProfile() : s.getPlayerProfileCache().getGameProfileForUsername(wanted);
        if (found == null) throw UNKNOWN.create();
        return List.of(found);
    }
    @Override public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> c, SuggestionsBuilder b) {
        if (c.getSource() instanceof CommandSourceStack s) for (String n : s.getServer().getOnlinePlayerNames()) if (n.toLowerCase(Locale.ROOT).startsWith(b.getRemaining().toLowerCase(Locale.ROOT))) b.suggest(n);
        return b.buildFuture();
    }
}

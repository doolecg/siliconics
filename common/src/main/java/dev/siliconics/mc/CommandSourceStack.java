package dev.siliconics.mc;

import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** Who gives a command. */
public record CommandSourceStack(ICommandSender sender, int level, boolean silent) {
    public static int level(EntityPlayerMP p) {
        MinecraftServer s = p.server;
        if (!s.getPlayerList().canSendCommands(p.getGameProfile())) return 0;
        var op = s.getPlayerList().getOppedPlayers().getEntry(p.getGameProfile());
        return op != null ? op.getPermissionLevel() : s.isSinglePlayer() ? 4 : s.getOpPermissionLevel();
    }
    public static CommandSourceStack of(ICommandSender s) { return new CommandSourceStack(s, s instanceof EntityPlayerMP p ? level(p) : s.canUseCommand(4, "siliconics") ? 4 : s.canUseCommand(2, "siliconics") ? 2 : 0, false); }
    public MinecraftServer getServer() { return Objects.requireNonNull(sender.getServer()); }
    public boolean hasPermission(int wanted) { return level >= wanted; }
    public CommandSourceStack withPermission(int now) { return new CommandSourceStack(sender, now, silent); }
    public CommandSourceStack withSuppressedOutput() { return new CommandSourceStack(sender, level, true); }
    public void sendSuccess(Supplier<Component> text, boolean tellOthers) { if (!silent) sender.sendMessage(text.get().vanilla()); }
    public void sendFailure(Component text) { if (!silent) sender.sendMessage(text.copy().withStyle(TextFormatting.RED).vanilla()); }

    /** The same for the game's own commands, with this one's rights and silence. */
    ICommandSender vanilla() {
        return new ICommandSender() {
            @Override public String getName() { return sender.getName(); }
            @Override public boolean canUseCommand(int wanted, String name) { return level >= wanted; }
            @Override public World getEntityWorld() { return sender.getEntityWorld(); }
            @Override public BlockPos getPosition() { return sender.getPosition(); }
            @Override public Vec3d getPositionVector() { return sender.getPositionVector(); }
            @Override public @Nullable Entity getCommandSenderEntity() { return sender.getCommandSenderEntity(); }
            @Override public boolean sendCommandFeedback() { return !silent && sender.sendCommandFeedback(); }
            @Override public void sendMessage(ITextComponent text) { if (!silent) sender.sendMessage(text); }
            @Override public @Nullable MinecraftServer getServer() { return sender.getServer(); }
        };
    }
}

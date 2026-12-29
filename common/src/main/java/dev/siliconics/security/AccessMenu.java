package dev.siliconics.security;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Config;
import dev.siliconics.Text;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.LevelResource;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Platform;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** Who may do what on one network, and what has happened to its security. Every change needs the right to manage. */
public final class AccessMenu extends SyncedMenu {
    public static final int TOGGLE = 0, ADD = 1, REMOVE = 2;
    /** What a row of the screen is about. */
    public static final int EVERYONE = 0, PLAYER = 1, TEAM = 2, OWNER = 3;

    public static final Config.Option<Boolean> OPERATORS = Config.flag("security.operatorsMayManage", true,
            "Server operators may open and change the rights screen of any network.");

    /** @param key the player's id or the team's name @param rights one bit for each {@link Right}, in order */
    public record Row(int type, String key, Component name, int rights) {
        public boolean has(Right right) { return (rights & 1 << right.ordinal()) != 0; }
    }
    /** One event of the log, with how long ago it was. */
    public record LogLine(Component line, long minutesAgo, BlockPos pos) {}

    /** What the screen shows, on the client. */
    public List<Row> rows = List.of();
    public List<LogLine> log = List.of();

    private final long device;

    public AccessMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, 0L); }
    private AccessMenu(int id, InventoryPlayer inventory, long device) {
        super(Security.ACCESS_MENU.get(), id, inventory);
        this.device = device;
    }

    /** Loads this class, so its setting is declared before the config files are built. */
    static void settings() {}

    /** Opens the rights of the network this device is in. Returns false, and says why, if the player may not manage it. */
    public static boolean open(EntityPlayerMP player, NetDevice device) {
        long id = device.id();
        if (!mayManage(player, id)) {
            Players.displayClientMessage(player, Component.translatable("siliconics.refused.manage"), true);
            return false;
        }
        Platform.GET.openMenu(player, new SimpleMenuProvider((window, inventory, who) -> new AccessMenu(window, inventory, id), Text.of("access.title")), buf -> {});
        return true;
    }

    /** The right to manage, or being an operator where the setting lets them. */
    public static boolean mayManage(EntityPlayerMP player, long device) {
        MinecraftServer server = player.world.getMinecraftServer();
        return Networks.of(server).allows(player, device, Right.MANAGE) || OPERATORS.get() && Servers.isOp(server.getPlayerList(), player.getGameProfile());
    }

    @Override public boolean canInteractWith(EntityPlayer who) {
        if (!(who instanceof EntityPlayerMP p)) return true;
        return Networks.of(p.world.getMinecraftServer()).device(device) != null && mayManage(p, device);
    }

    // ------------------------------------------------------------------ view
    @Override protected void write(RegistryFriendlyByteBuf buf) {
        MinecraftServer server = ((EntityPlayerMP) player).world.getMinecraftServer();
        Networks n = Networks.of(server);
        Access access = n.access(device);
        List<Row> out = new ArrayList<>();
        if (!Access.NOBODY.equals(access.owner())) out.add(new Row(OWNER, access.owner().toString(), Component.literal(Defence.name(server, access.owner())), (1 << Right.values().length) - 1));
        out.add(new Row(EVERYONE, "", Text.of("access.everyone"), bits(access.everyone())));
        Set<String> teams = new TreeSet<>(access.teams().keySet());
        for (ScorePlayerTeam t : Servers.getScoreboard(server).getTeams()) teams.add(t.getName());
        for (String t : teams) out.add(new Row(TEAM, t, Text.of("access.team", t), bits(access.teams().getOrDefault(t, Set.of()))));
        access.players().keySet().stream().sorted(Comparator.comparing((UUID id) -> Defence.name(server, id).toLowerCase(Locale.ROOT)).thenComparing(Comparator.naturalOrder()))
                .forEach(id -> out.add(new Row(PLAYER, id.toString(), Component.literal(Defence.name(server, id)), bits(access.players().get(id)))));
        buf.writeVarInt(out.size());
        for (Row r : out) {
            buf.writeByte(r.type);
            buf.writeUtf(r.key);
            ComponentSerialization.STREAM_CODEC.encode(buf, r.name);
            buf.writeByte(r.rights);
        }
        List<SecurityData.Event> events = SecurityData.of(server).log(n, device);
        long now = Servers.overworld(server).getTotalWorldTime();
        buf.writeVarInt(events.size());
        // Newest first, as it is read.
        for (int i = events.size() - 1; i >= 0; i--) {
            SecurityData.Event e = events.get(i);
            ComponentSerialization.STREAM_CODEC.encode(buf, e.line());
            buf.writeVarLong(Math.max(0, now - e.time()) / 1_200);
            buf.writeBlockPos(e.pos());
        }
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        List<Row> in = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) in.add(new Row(buf.readByte(), buf.readUtf(), ComponentSerialization.STREAM_CODEC.decode(buf), buf.readByte()));
        rows = in;
        List<LogLine> lines = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) lines.add(new LogLine(ComponentSerialization.STREAM_CODEC.decode(buf), buf.readVarLong(), buf.readBlockPos()));
        log = lines;
    }

    private static int bits(Set<Right> rights) {
        int bits = 0;
        for (Right r : rights) bits |= 1 << r.ordinal();
        return bits;
    }

    // ------------------------------------------------------------------ changes
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        if (!mayManage(player, device)) return;
        MinecraftServer server = player.world.getMinecraftServer();
        Networks n = Networks.of(server);
        Access access = n.access(device);
        Component actor = Component.literal(player.getName());
        Access next;
        Component line;
        if (action == ADD) {
            GameProfile found = known(server, buf.readUtf(16).strip());
            if (found == null) { Players.displayClientMessage(player, Text.of("access.unknown"), true); return; }
            // The owner holds every right without a grant, and someone listed already keeps what they have.
            if (found.getId().equals(access.owner()) || access.players().containsKey(found.getId())) return;
            next = access.withPlayer(found.getId(), Set.of(Right.VIEW));
            line = Text.of("security.log.added", actor, found.getName());
        } else if (action == TOGGLE || action == REMOVE) {
            int type = buf.readByte();
            String key = buf.readUtf(64);
            Right right = null;
            if (action == TOGGLE) {
                int index = buf.readByte();
                if (index < 0 || index >= Right.values().length) return;
                right = Right.values()[index];
            }
            Set<Right> held;
            Component target;
            UUID id = null;
            if (type == PLAYER) {
                id = uuid(key);
                if (id == null) return;
                held = access.players().get(id);
                if (held == null) return;
                target = Component.literal(Defence.name(server, id));
            } else if (type == TEAM) {
                if (!access.teams().containsKey(key) && Servers.getScoreboard(server).getTeam(key) == null) return;
                held = access.teams().getOrDefault(key, Set.of());
                target = Text.of("access.team", key);
            } else if (type == EVERYONE && action == TOGGLE) {
                held = access.everyone();
                target = Text.of("access.everyone");
            } else return;
            Set<Right> rights = EnumSet.noneOf(Right.class);
            if (right != null) {
                rights.addAll(held);
                if (!rights.remove(right)) rights.add(right);
            }
            next = type == PLAYER ? access.withPlayer(id, rights) : type == TEAM ? access.withTeam(key, rights) : access.withEveryone(rights);
            line = right == null ? Text.of("security.log.removed", actor, target)
                    : Text.of(rights.contains(right) ? "security.log.granted" : "security.log.revoked", actor, target, Text.of("right." + right.name().toLowerCase(Locale.ROOT)));
        } else return;
        if (next.equals(access)) return;
        n.setAccess(device, next);
        NetDevice at = n.device(device);
        if (at != null) SecurityData.of(server).record(n, device, line, at.pos());
        syncSoon();
    }

    /**
     * A player this server has seen. The game's name cache asks Mojang about a name it does not hold, so only those with a
     * save file here are looked up, and by id.
     */
    private static @Nullable GameProfile known(MinecraftServer server, String name) {
        EntityPlayerMP online = server.getPlayerList().getPlayerByUsername(name);
        if (online != null) return online.getGameProfile();
        var cache = server.getPlayerProfileCache();
        if (cache == null) return null;
        Path folder = Servers.getWorldPath(server, LevelResource.PLAYER_DATA_DIR);
        if (!Files.isDirectory(folder)) return null;
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(f -> f.getFileName().toString()).filter(f -> f.length() == 40 && f.endsWith(".dat"))
                    .map(f -> uuid(f.substring(0, 36))).filter(java.util.Objects::nonNull)
                    .flatMap(id -> Servers.profile(cache, id).stream())
                    .filter(p -> name.equalsIgnoreCase(p.getName())).findFirst().orElse(null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static @Nullable UUID uuid(String text) {
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

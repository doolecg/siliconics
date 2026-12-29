package dev.siliconics.practice;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Saves;
import dev.siliconics.Siliconics;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Platform;
import dev.siliconics.practice.Course.Chapter;
import dev.siliconics.practice.Course.Step;
import dev.siliconics.wifi.PortableTerminalItem;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Runs the practice world: which chapter and step it has reached, whether the step is done, and what its player is told. Does nothing in any other world. */
public final class Practice extends Saves.Data {
    public static final String CHANNEL = "practice";
    /** What a player may ask for: a chapter from its start, the items of this step again, the next step, or the way to an example station. */
    public static final int START = 0, ITEMS = 1, SKIP = 2, VISIT = 3;
    public enum Phase { BUILDING, DOING, DONE, FINISHED }

    /** Set by the client just before it makes a practice world, and taken back by the server that opens it. */
    public static volatile boolean making;

    private record Saved(boolean active, int chapter, int step, boolean built, boolean over, List<Integer> finished, int stations) {}
    private static final Codec<Practice> CODEC = RecordCodecBuilder.<Saved>create(i -> i.group(
            Codec.BOOL.fieldOf("active").forGetter(Saved::active), Codec.INT.fieldOf("chapter").forGetter(Saved::chapter), Codec.INT.fieldOf("step").forGetter(Saved::step),
            Codec.BOOL.fieldOf("built").forGetter(Saved::built), Codec.BOOL.fieldOf("over").forGetter(Saved::over),
            Codec.INT.listOf().fieldOf("finished").forGetter(Saved::finished), Codec.INT.optionalFieldOf("stations", 0).forGetter(Saved::stations)).apply(i, Saved::new)).xmap(Practice::new, Practice::toSave);
    private static final Saves.File<Practice> FILE = Saves.file("practice", Practice::new, CODEC).aside();

    private static final int CHECK = 5, CHEER = 30, SETTLE = 40, PATIENCE = 400;
    /** Rooms stand in a row, south of the example stations. */
    private static final int ROW = 64, APART = 40;
    private static final List<String> KIT = List.of("guidebook 1", "minecraft:iron_pickaxe 1", "crimper 1");

    private boolean active, built;
    private int chapter, step;
    private final Set<Integer> finished = new TreeSet<>();
    /** The version of the example stations that stand complete in this world, or 0. */
    private int stations;

    private @Nullable Room room;
    private Phase phase = Phase.BUILDING;
    /** Ticks in this phase. */
    private int age;
    /** Parts of the example stations still to build. */
    private List<String> stages = List.of();
    /** The example station to take the player to once they all stand, or -1. */
    private int stop = -1;
    /** Whether the players are to be shown the list of chapters and stations, once. */
    private boolean show;
    private byte[] sent = {};

    private Practice() {}
    private Practice(Saved s) {
        active = s.active;
        chapter = Math.clamp(s.chapter, 0, Course.CHAPTERS.size() - 1);
        step = Math.clamp(s.step, 0, course().steps().size() - 1);
        built = s.built;
        finished.addAll(s.finished);
        stations = s.stations;
        phase = s.over ? Phase.FINISHED : built ? Phase.DOING : Phase.BUILDING;
    }
    private Saved toSave() { return new Saved(active, chapter, step, built, phase == Phase.FINISHED, List.copyOf(finished), stations); }

    public static Practice of(MinecraftServer server) { return FILE.of(server); }

    public static void register() {
        Hooks.SERVER_STARTED.add(server -> {
            if (!making) return;
            making = false;
            of(server).begin(server);
        });
        Hooks.PLAYER_JOINED.add(player -> {
            Practice p = of(player.world.getMinecraftServer());
            if (p.active) p.joined(player);
        });
        Hooks.SERVER_TICK.add(server -> {
            Practice p = of(server);
            if (p.active) p.tick(server);
        });
        // A click opens the book on a stand, and must not turn it as well.
        Hooks.ENTITY_USED.add((player, entity, hand) -> Builder.reads(entity).isEmpty() ? null : EnumActionResult.SUCCESS);
        Packets.onServer(CHANNEL, (player, buf) -> of(player.world.getMinecraftServer()).asked(player, buf.readVarInt(), buf.readVarInt()));
    }

    private void begin(MinecraftServer server) {
        active = true;
        // The street stands first, and its list leads to the chapters.
        chapter = Course.STREET;
        setDirty();
        Platform.GET.trust(server);
        server.setDifficultyForAllWorlds(EnumDifficulty.PEACEFUL);
        var source = Servers.createCommandSourceStack(server).withSuppressedOutput();
        for (String rule : List.of("gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "gamerule keepInventory true",
                "gamerule sendCommandFeedback false", "time set 4000")) Servers.getCommands(server).performPrefixedCommand(source, rule);
    }

    private void joined(EntityPlayerMP player) {
        sent = new byte[0];
        if (room == null && (!built || tour() && stations != Stations.VERSION)) start(player, chapter);
    }

    /** Nothing is done for a player of an ordinary world, whatever they send. */
    private void asked(EntityPlayerMP player, int what, int which) {
        // Nobody leaves while the stations are built, because they are built by the player.
        if (!active || phase == Phase.BUILDING && tour()) return;
        switch (what) {
            case START -> { if (which >= 0 && which < Course.CHAPTERS.size()) start(player, which); }
            case ITEMS -> { if (phase == Phase.DOING) give(player, now().items()); }
            case VISIT -> {
                if (which < 0 || which >= Stations.STOPS.size()) return;
                if (tour()) visit(player, which);
                else {
                    start(player, Course.STREET);
                    stop = which;
                }
            }
            case SKIP -> { if (phase == Phase.DOING && !tour()) become(Phase.DONE); }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ chapters
    private Chapter course() { return Course.CHAPTERS.get(chapter); }
    private Step now() { return course().steps().get(step); }
    private boolean tour() { return course().id().equals(Course.TOUR); }
    private static void visit(EntityPlayerMP player, int stop) { stand(player, Stations.before(stop), Stations.facing(stop), 5); }
    private static BlockPos origin(int chapter) { return new BlockPos(chapter * APART, Builder.Y, ROW); }

    private void start(EntityPlayerMP player, int which) {
        player.closeScreen();
        boolean again = chapter == which && built;
        chapter = which;
        step = 0;
        stop = -1;
        built = false;
        room = new Room(player, origin(which));
        player.inventory.clear();
        WorldServer level = Servers.overworld(player.world.getMinecraftServer());
        BlockPos stand = tour() ? Stations.START : room.spot(Room.WIDE / 2, Room.DEEP - 2);
        // The example stations stand along a street, and the chapters in a room with its back to the north.
        float yaw = tour() ? -90 : 180;
        stand(player, stand, yaw, tour() ? 0 : 10);
        Players.setRespawnPosition(player, Levels.dimension(level), stand, yaw, true, false);
        // They stay as they are when the player comes back, until the player asks for them anew.
        stages = tour() && (again || stations != Stations.VERSION) ? new ArrayList<>(Stations.STAGES) : List.of();
        if (!stages.isEmpty()) stations = 0;
        become(Phase.BUILDING);
    }

    private static void stand(EntityPlayerMP player, BlockPos at, float yaw, float pitch) {
        Players.teleportTo(player, Servers.overworld(player.world.getMinecraftServer()), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), yaw, pitch);
    }

    private void become(Phase next) {
        phase = next;
        age = 0;
        if (room != null) room.note = 0;
        setDirty();
    }

    private static void give(EntityPlayerMP player, List<String> items) {
        for (String item : items) {
            String[] part = item.split(" ");
            ItemStack stack = Builder.stack(part[0], Integer.parseInt(part[1]));
            if (Stacks.is(stack, Wifi.PORTABLE.get())) PortableTerminalItem.setEnergy(stack, Wifi.capacity());
            Players.giveBack(player.inventory, stack);
        }
    }

    private void tick(MinecraftServer server) {
        List<EntityPlayerMP> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        // The room belongs to whoever started the chapter, and goes to another player once they have left or come back to life.
        if (room == null || !players.contains(room.p)) room = new Room(players.getFirst(), origin(chapter));
        age++;
        switch (phase) {
            case BUILDING -> build();
            case DOING -> { if (age % CHECK == 0 && check(now(), room)) become(Phase.DONE); }
            case DONE -> { if (age >= CHEER) next(); }
            case FINISHED -> {}
        }
        if (age % CHECK == 0) tell(players);
    }

    /** A player can break what a step takes for granted, which is not yet done rather than an error. */
    private static boolean check(Step step, Room room) {
        try {
            return step.done().test(room);
        } catch (NoSuchElementException | ClassCastException | NullPointerException e) {
            return false;
        }
    }

    private void build() {
        if (tour()) {
            buildTour();
        } else if (!built) {
            // The chunks come in after the player has got there.
            if (age < CHECK || !room.loaded()) return;
            room.clear();
            course().build().accept(room);
            built = true;
            age = 0;
            setDirty();
        } else if (age >= SETTLE && age % CHECK == 0) {
            boolean ready = course().ready().test(room);
            if (!ready && age < PATIENCE) return;
            if (!ready) Siliconics.LOG.warn("Chapter {} of the practice world began without all of its stock", course().id());
            begin();
        }
    }

    /** One part of the example stations at a time, so that the game does not stand still. */
    private void buildTour() {
        if (age % 10 != 0) return;
        if (stages.isEmpty()) {
            built = true;
            stations = Stations.VERSION;
            // Somebody who sees them for the first time has not chosen anything yet.
            show = finished.add(chapter) && stop < 0;
            begin();
            if (stop >= 0) visit(room.p, stop);
            stop = -1;
            return;
        }
        String stage = stages.getFirst();
        // These work on networks, which have to have come up. The last of them needs the quantum computer to have started.
        if (age < Map.of("fill", 260, "stock", 360, "load", 480).getOrDefault(stage, 0)) return;
        stages.removeFirst();
        try {
            new Stations(room.p).stage(stage);
        } catch (RuntimeException e) {
            // A part that went wrong leaves a gap in the example, which is better than taking the world down with it.
            Siliconics.LOG.warn("Part {} of the example stations is not complete", stage, e);
        }
        room.p.inventory.clear();
    }

    private void begin() {
        give(room.p, KIT);
        give(room.p, now().items());
        become(Phase.DOING);
    }

    private void next() {
        if (step + 1 < course().steps().size()) {
            step++;
            give(room.p, now().items());
            become(Phase.DOING);
        } else {
            finished.add(chapter);
            become(Phase.FINISHED);
        }
    }

    /** Sends where the course has got to, if that is news. */
    private void tell(List<EntityPlayerMP> players) {
        List<BlockPos> marks = phase == Phase.DOING ? now().marks().apply(room) : List.of();
        Consumer<RegistryFriendlyByteBuf> write = out -> {
            out.writeVarInt(chapter);
            out.writeVarInt(step);
            out.writeEnum(phase);
            out.writeVarInt(finished.stream().mapToInt(i -> 1 << i).sum());
            out.writeVarInt(marks.size());
            marks.forEach(out::writeBlockPos);
            out.writeBoolean(show);
        };
        byte[] now = Packets.pack(Levels.registryAccess(room.level), write);
        if (Arrays.equals(now, sent)) return;
        sent = now;
        for (EntityPlayerMP p : players) Packets.send(p, CHANNEL, write);
        show = false;
    }
}

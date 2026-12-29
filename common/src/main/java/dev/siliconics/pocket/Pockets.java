package dev.siliconics.pocket;

import com.mojang.serialization.Codec;
import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.cable.PartKind;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DamageSource;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.EntityType;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TagKey;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Platform;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Worlds on disks: the pad they are built on, the loader that stores them, and the dimension they run in. */
public final class Pockets {
    private Pockets() {}

    private static Config.Option<Long> fe(String path, long standard, long min, String comment) { return Config.number(path, standard, min, 1_000_000_000_000L, comment); }

    public static final Config.Option<Integer>
            MAX_HEIGHT = Config.number("pocket.maxHeight", 16, 1, 64, "Most blocks a stored world is tall."),
            BLOCKS_PER_QUBIT = Config.number("pocket.blocksPerQubit", 16, 1, 1_000_000, "Blocks of space one qubit can run."),
            DIMENSION = Config.number("pocket.dimension", 4720, -30_000, 30_000, "The number of the dimension stored worlds run in. Change it only before a world is stored, and only if another mod has the same number."),
            STOP_SECONDS = Config.number("pocket.stopSeconds", 20, 0, 3_600, "Seconds a player inside a world has left once it stops.");
    public static final Config.Option<Double> RAM_PER_BLOCK = Config.number("pocket.ramMbPerBlock", 4.0, 0, 1_000_000, "MB of memory each block of space takes from the network while its world runs.");
    public static final Config.Option<Boolean> KEEP_LOADED = Config.flag("pocket.keepLoaded", true, "A quantum computer that runs a world keeps its own chunk and the eight around it loaded.");
    public static final Config.Option<Long>
            BASE_FE = fe("pocket.baseFe", 100_000, 0, "FE it takes to store a world or to load it again, whatever its size."),
            MOVE_FE = fe("pocket.fePerBlock", 200, 0, "FE more for each block in it."),
            RUN_FE = fe("pocket.runFePerBlock", 2, 0, "FE each block of space takes every tick while its world runs."),
            LOADER_FE = fe("pocket.loaderFe", 10_000_000, 1, "FE a world loader holds."),
            LOADER_RATE = fe("pocket.loaderFePerTick", 40_000, 1, "FE a world loader takes from a cable each tick."),
            ORE_FE = fe("pad.oreFe", 20_000, 0, "FE a world loader spends on each block of ore."),
            FLUID_FE = fe("pad.fluidFe", 10_000, 0, "FE a world loader spends on each bucket of fluid."),
            GROWTH_FE = fe("pad.growthFe", 1_000, 0, "FE a world loader spends on each extra growth turn of a plant."),
            MOB_FE = fe("pad.mobFePerHealth", 2_000, 0, "FE a world loader spends on a mob for each point of its health."),
            JUMP_FE = fe("jump.fe", 100_000, 0, "FE for each jump from a pad.");
    public static final Config.Option<Integer>
            PAD_SECONDS = Config.number("pad.seconds", 10, 1, 86_400, "Least seconds between two fillings of a pad."),
            PAD_MOST_QUBITS = Config.number("pad.mostQubits", 128, 0, 1_000_000, "Most qubits one disk for a pad can be set to."),
            PAD_QUBITS_PER_WEIGHT = Config.number("pad.qubitsPerWeight", 16, 1, 1_000_000, "Qubits that add the own weight of a favoured ore once more."),
            PAD_QUBITS_PER_GROWTH = Config.number("pad.qubitsPerGrowth", 8, 1, 1_000_000, "Qubits that add the usual growing speed once more."),
            PAD_QUBITS_PER_MOB = Config.number("pad.qubitsPerMob", 16, 1, 1_000_000, "Qubits for each mob a mob pad makes in one round."),
            MOST_MOBS = Config.number("pad.mostMobs", 32, 0, 1_000, "Living mobs of one world loader, which makes no more until there are fewer. 0 turns mob pads off."),
            JUMP_QUBITS = Config.number("jump.qubits", 16, 0, 1_000_000, "Qubits a jump pad holds while it is ready."),
            JUMP_WAIT = Config.number("jump.waitTicks", 40, 0, 1_200, "Ticks a player has to stand on a jump pad.");
    public static final Config.Option<Boolean> JUMP_ON = Config.flag("jump.on", true, "Whether jump pads work."),
            JUMP_NEEDS_GLASS = Config.flag("jump.glass", true, "Whether a jump pad needs Jump Glass all round it.");

    public static final ResourceKey<World> LEVEL = ResourceKey.create(Registries.DIMENSION, Siliconics.id("pocket"));
    public static final TagKey<Block> FIXED = TagKey.create(Registries.BLOCK, Siliconics.id("not_storable"));
    public static final TagKey<Fluid> PAD_FLUIDS = TagKey.create(Registries.FLUID, Siliconics.id("pad_fluids"));
    /** What a growth disk speeds up. Everything else on the pad is left alone, so that it never works for machines of other mods. */
    public static final TagKey<Block> GROWS = TagKey.create(Registries.BLOCK, Siliconics.id("grows_on_pad"));
    public static final TagKey<EntityType<?>> NOT_ON_PAD = TagKey.create(Registries.ENTITY_TYPE, Siliconics.id("not_on_pad"));

    public static final Reg.Entry<DataComponentType<Pocket>> WORLD = Reg.component("world", Pocket.CODEC, Pocket.STREAM);
    public static final Reg.Entry<DataComponentType<ResourceLocation>> FLUID = Reg.component("pad_fluid", GameCodecs.ID, GameCodecs.ID_STREAM);
    /** The ore an ore disk favours. */
    public static final Reg.Entry<DataComponentType<ResourceLocation>> ORE = Reg.component("pad_ore", GameCodecs.ID, GameCodecs.ID_STREAM);
    /** The world loader a jump disk leads to. */
    public static final Reg.Entry<DataComponentType<GlobalPos>> JUMP = Reg.component("pad_jump", GlobalPos.CODEC, GlobalPos.STREAM_CODEC);
    /** The kind of mob a mob disk makes. */
    public static final Reg.Entry<DataComponentType<ResourceLocation>> MOB = Reg.component("pad_mob", GameCodecs.ID, GameCodecs.ID_STREAM);
    /** Qubits a disk makes its pad hold. */
    public static final Reg.Entry<DataComponentType<Integer>> PAD_QUBITS = Reg.component("pad_qubits", Codec.INT, ByteBufCodecs.VAR_INT);

    /** Which world of a computer comes first. It is kept on the disk, so it stays with the world. */
    public static final Reg.Entry<DataComponentType<Integer>> PRIORITY = Reg.component("world_priority", Codec.INT, ByteBufCodecs.VAR_INT);

    public static final Reg.Entry<Block> PLATE = Reg.block("quantum_plate", BaseBlock::new, MachineBlock::steel);
    public static final Reg.Entry<JumpGlass> JUMP_GLASS = Reg.block("jump_glass", JumpGlass::new,
            () -> BlockProperties.of().strength(1, 6).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> state.getValue(JumpGlass.LIT) ? JumpGlass.LIGHT : 0)
                    .isRedstoneConductor((state, level, pos) -> false).isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false));
    public static final MachineBlock.Machine<WorldLoader> LOADER = MachineBlock.machine("world_loader", WorldLoader::new, null);
    public static final PartKind SOCKET = PartKind.add("world_socket", WorldSocket::new);
    /** The wall round a stored world. Nobody can break it, and it lights what is inside. */
    public static final Reg.Entry<Block> EDGE = Reg.bareBlock("world_edge", BaseBlock::new,
            () -> BlockProperties.of().strength(-1, 3_600_000).noLootTable().lightLevel(state -> 15).isValidSpawn((state, level, pos, type) -> false));
    public static final Reg.Entry<Disks.World> DISK = Reg.item("world_disk", Disks.World::new);
    public static final Reg.Entry<Disks.Ore> ORE_DISK = Reg.item("ore_disk", Disks.Ore::new);
    public static final Reg.Entry<Disks.Liquid> FLUID_DISK = Reg.item("fluid_disk", Disks.Liquid::new);
    public static final Reg.Entry<Disks.Growth> GROWTH_DISK = Reg.item("growth_disk", Disks.Growth::new);
    public static final Reg.Entry<Disks.Jump> JUMP_DISK = Reg.item("jump_disk", Disks.Jump::new);
    public static final Reg.Entry<Disks.Mob> MOB_DISK = Reg.item("mob_disk", Disks.Mob::new);
    public static final Reg.Entry<MenuType<LoaderMenu>> LOADER_MENU = Reg.menu("world_loader", LoaderMenu::new);
    public static final Reg.Entry<MenuType<PortMenu>> PORT_MENU = Reg.menu("world_port", PortMenu::new);

    /** A quantum computer that runs worlds. */
    public interface Keeper {
        NetDevice link();
        /** The device everything in its worlds joins, or null while the computer is in pieces. */
        @Nullable NetDevice hub();
        WorldBay worlds();
        /** Whether it is whole and has started, so that it can work on worlds. */
        boolean started();
        /** Whether this player may do so on its network. */
        boolean allows(EntityPlayerMP player, Right right);
        /** Whether its block has gone from the world. */
        boolean gone();
        /** Gives this holder qubits for a short while, or renews what it has. Ask again within two seconds. False if there are too few, or it has not started. */
        boolean lend(Object holder, Component use, int qubits);
        boolean lendsTo(Object holder);
        /** Whether portable terminals of its network reach it from anywhere. */
        boolean remote();
    }
    /** The network device of a computer, by which a loader on the same cables finds it. */
    public interface Seat { Keeper keeper(); }

    public static void register() {
        Hooks.SERVER_TICK.add(Pockets::tick);
        Hooks.ENTITY_USED.add(Disks::usedOn);
        Hooks.SERVER_STOPPING.add(server -> { RUNNING.clear(); HELD.clear(); SOCKETS.clear(); LEFT.clear(); IDLE.clear(); });
    }

    // ------------------------------------------------------------------ storing and loading
    private static boolean moving;

    /** The world a disk holds, or null if it holds none or its world was taken out through another copy of the disk. */
    public static @Nullable Pocket on(MinecraftServer server, ItemStack disk) {
        Pocket p = Stacks.get(disk, WORLD.get());
        return p == null || !ready(server) ? null : PocketData.of(server).world(p.id());
    }
    /** Whether something may go from the dimension it is in to another. Nothing gets out of a stored world by itself. */
    public static boolean mayTravel(Entity who, ResourceKey<World> to) {
        if (moving || !Levels.dimension(who.world).equals(LEVEL) || to.equals(LEVEL)) return true;
        return who instanceof EntityPlayerMP p && (p.isCreative() || p.isSpectator());
    }

    /** False if another data pack has taken the dimension out. */
    static boolean ready(MinecraftServer server) { return Servers.hasLevel(LEVEL); }
    public static WorldServer level(MinecraftServer server) { return java.util.Objects.requireNonNull(Servers.getLevel(server, LEVEL), "the pocket dimension"); }

    /** Takes what stands in a box to a new world. Check it with {@link Mover#problem} first. */
    static @Nullable Pocket store(WorldServer from, BlockPos low, Vec3i size) {
        MinecraftServer server = from.getMinecraftServer();
        PocketData data = PocketData.of(server);
        Pocket p = data.add(size.getX(), size.getY(), size.getZ(), Mover.count(from, low, size));
        WorldServer to = level(server);
        boolean moved = false;
        try {
            BlockPos top = p.corner().add(p.width() + 1, p.height() + 1, p.depth() + 1);
            if (!Levels.isInWorldBounds(to, p.corner()) || !Levels.isInWorldBounds(to, top)) return null;
            load(server, p);
            for (BlockPos at : BlockPos.getAllInBox(p.corner(), top)) {
                if (!p.holds(at) && !States.isAir(to.getBlockState(at))) return null;
            }
            moved = carry(from, low, p, to, p.low());
            if (!moved) return null;
            shell(to, p, true);
            return p;
        } finally {
            if (!moved) {
                if (data.loaded.containsKey(p.id())) unload(to, data, p);
                data.discard(p.id());
            }
        }
    }
    static boolean release(Pocket p, WorldServer to, BlockPos low) {
        WorldServer from = load(to.getMinecraftServer(), p);
        if (!carry(from, p.low(), p, to, low)) return false;
        shell(from, p, false);
        PocketData.of(to.getMinecraftServer()).remove(p.id(), GlobalPos.of(Levels.dimension(to), low));
        return true;
    }
    private static boolean carry(WorldServer from, BlockPos low, Pocket p, WorldServer to, BlockPos dest) {
        moving = true;
        try { return Mover.move(from, low, p.size(), to, dest); } finally { moving = false; }
    }
    private static void shell(WorldServer level, Pocket p, boolean there) {
        BlockPos a = p.corner(), b = a.add(p.width() + 1, p.height() + 1, p.depth() + 1);
        var state = (there ? EDGE.get() : Blocks.AIR).getDefaultState();
        for (BlockPos at : BlockPos.getAllInBox(a, b)) if (!p.holds(at)) level.setBlockState(at, state, 2 | 16);
    }

    // ------------------------------------------------------------------ running
    /** Ticks without a word from its computer after which a world counts as stopped. */
    private static final int SILENCE = 5;
    /** Ticks its chunks stay loaded after that, so that a restart or a short fault does not unload them. */
    private static final int LINGER = 200;
    private static final int LOOK = 20;

    private static final class Run {
        final Keeper computer;
        int last;
        Run(Keeper computer) { this.computer = computer; }
    }
    private static final Map<Integer, Run> RUNNING = new HashMap<>();
    /** Worlds whose disk lies in a loader. They have no computer, but nobody in them is harmed. */
    private static final Map<Integer, Integer> HELD = new HashMap<>();
    private static final Map<Integer, Set<WorldSocket>> SOCKETS = new HashMap<>();
    /** Ticks each player has spent in a world that does not run. */
    private static final Map<UUID, Integer> LEFT = new HashMap<>();
    private static final Map<Integer, Integer> IDLE = new HashMap<>();

    public static boolean running(int id) { return RUNNING.containsKey(id); }
    static @Nullable Keeper keeper(int id) { Run r = RUNNING.get(id); return r == null ? null : r.computer; }

    /** Call every tick while the world runs. */
    static void run(MinecraftServer server, Pocket p, Keeper computer) {
        Run r = RUNNING.get(p.id());
        boolean fresh = r == null;
        if (fresh) RUNNING.put(p.id(), r = new Run(computer));
        r.last = server.getTickCounter();
        if (!PocketData.of(server).loaded.containsKey(p.id())) load(server, p);
        if (fresh || r.last % LOOK == 0) for (WorldSocket s : List.copyOf(sockets(p.id()))) s.join(computer);
    }
    static void stop(MinecraftServer server, int id, Keeper computer) {
        Run r = RUNNING.get(id);
        if (r == null || r.computer != computer) return;
        RUNNING.remove(id);
        List.copyOf(sockets(id)).forEach(WorldSocket::part);
    }
    static void hold(MinecraftServer server, int id) { HELD.put(id, server.getTickCounter()); }

    private static final long ENTITY_WAIT_NANOS = 5_000_000_000L;

    /** Keeps the chunks of a plot loaded from now until a while after its world has stopped. */
    private static WorldServer load(MinecraftServer server, Pocket p) {
        WorldServer level = level(server);
        PocketData data = PocketData.of(server);
        IDLE.remove(p.id());
        if (data.loaded.put(p.id(), p) == null) {
            data.setDirty();
            p.chunks().forEach(c -> Platform.GET.loadChunk(level, p.corner(), c, true));
        }
        p.chunks().forEach(c -> level.getChunk(c.x, c.z));
        return level;
    }
    private static void unload(WorldServer level, PocketData data, Pocket p) {
        IDLE.remove(p.id());
        data.loaded.remove(p.id());
        data.setDirty();
        p.chunks().forEach(c -> Platform.GET.loadChunk(level, p.corner(), c, false));
    }

    /** The inputs and outputs of a world whose chunks are loaded, by name. */
    public static List<Component> ports(Pocket p) {
        return sockets(p.id()).stream().filter(s -> s.mode() != PortMode.CABLES).map(WorldSocket::label).sorted(Comparator.comparing(Component::getString)).distinct().toList();
    }
    static Set<WorldSocket> sockets(int id) {
        Set<WorldSocket> all = SOCKETS.get(id);
        if (all == null) return Set.of();
        all.removeIf(WorldSocket::gone);
        return all;
    }
    static void arrived(WorldSocket s) {
        if (Levels.dimension(s.cable.getWorld()).equals(LEVEL)) SOCKETS.computeIfAbsent(Pocket.idAt(s.cable.getPos()), k -> new LinkedHashSet<>()).add(s);
    }

    private static void tick(MinecraftServer server) {
        WorldServer level = Servers.openLevel(server, LEVEL);
        if (level == null) return;
        int now = server.getTickCounter();
        for (var e : List.copyOf(RUNNING.entrySet())) if (now - e.getValue().last > SILENCE) stop(server, e.getKey(), e.getValue().computer);
        HELD.values().removeIf(last -> now - last > SILENCE);
        PocketData data = PocketData.of(server);
        for (Pocket p : List.copyOf(data.loaded.values())) {
            if (running(p.id())) IDLE.remove(p.id());
            else if (IDLE.merge(p.id(), 1, Integer::sum) > LINGER) unload(level, data, p);
        }
        if (level.playerEntities.isEmpty()) LEFT.clear();
        else for (EntityPlayerMP p : Players.in(level)) watch(server, level, data, p);
    }

    /** Keeps a player inside their world while it runs, and counts down once it has stopped. */
    private static void watch(MinecraftServer server, WorldServer level, PocketData data, EntityPlayerMP player) {
        int id = Pocket.idAt(Entities.blockPosition(player));
        Pocket p = data.world(id);
        boolean free = player.isCreative() || player.isSpectator();
        if (p == null) {
            GlobalPos to = data.gone(id);
            WorldServer there = to == null ? null : Servers.getLevel(server, to.dimension());
            if (there != null) bring(player, there, clear(there, to.pos()));
            else if (!free) bring(player, Servers.overworld(server), Servers.overworld(server).getSpawnPoint());
            return;
        }
        if (!free && player.isEntityAlive() && !p.holds(Entities.blockPosition(player)) && !p.holds(Entities.blockPosition(player).up())) {
            bring(player, level, clear(level, p.low().add(p.width() / 2, 0, p.depth() / 2)));
            return;
        }
        if (free || !player.isEntityAlive() || running(id) || HELD.containsKey(id)) { LEFT.remove(player.getUniqueID()); return; }
        int spent = LEFT.merge(player.getUniqueID(), 1, Integer::sum), most = STOP_SECONDS.get() * 20;
        if (spent > most) {
            // A player whose game is still loading cannot be hurt yet, so this goes on until it works.
            if (player.attackEntityFrom(new DamageSource("siliconics.world_stopped"), Float.MAX_VALUE)) LEFT.remove(player.getUniqueID());
        } else if (spent % 20 == 1) Players.displayClientMessage(player, Text.of("pocket.stopping", (most - spent) / 20 + 1), true);
    }
    /** The lowest place at or above this one where a player can stand. */
    private static BlockPos clear(WorldServer level, BlockPos at) {
        for (int y = 0; y <= 64; y++) {
            BlockPos p = at.up(y);
            if (States.getCollisionShape(level.getBlockState(p), level, p).isEmpty() && States.getCollisionShape(level.getBlockState(p.up()), level, p.up()).isEmpty()) return p;
        }
        return at;
    }
    private static void bring(EntityPlayerMP player, WorldServer level, BlockPos at) {
        moving = true;
        try { Players.teleportTo(player, level, at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), player.rotationYaw, player.rotationPitch); } finally { moving = false; }
    }

    /** Players in a world now. */
    public static int inside(MinecraftServer server, Pocket p) {
        WorldServer level = Servers.openLevel(server, LEVEL);
        return level == null ? 0 : (int) level.playerEntities.stream().filter(who -> Pocket.idAt(Entities.blockPosition(who)) == p.id()).count();
    }
}

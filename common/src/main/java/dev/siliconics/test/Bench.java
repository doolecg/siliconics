package dev.siliconics.test;

import com.mojang.authlib.GameProfile;
import dev.siliconics.Keys;
import dev.siliconics.Packets;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.TowerCase;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/** Building blocks for tests: a player, computers that run, and cables between them. Positions are those of the test platform. */
final class Bench {
    final GameTestHelper h;
    final ServerPlayer player;
    /** Everything the server sends to the player ends up here. */
    final EmbeddedChannel channel;
    /** What the player was last told above the hotbar. */
    private Component told = Component.empty();

    /**
     * Runs steps of a long test at later ticks. The list that the game keeps for that may lose a step or run one twice when a
     * step that is running plans another, and it is read from end to end in every tick.
     */
    static final class Clock {
        private final GameTestHelper h;
        private final java.util.TreeMap<Long, List<Runnable>> steps = new java.util.TreeMap<>();

        /** @param each runs in every tick, before the steps */
        Clock(GameTestHelper h, Runnable each) {
            this.h = h;
            h.startSequence().thenExecuteFor(Integer.MAX_VALUE, () -> {
                each.run();
                while (!steps.isEmpty() && steps.firstKey() <= h.getTick()) steps.pollFirstEntry().getValue().forEach(Runnable::run);
            });
        }
        void after(int ticks, Runnable step) { steps.computeIfAbsent(h.getTick() + Math.max(1, ticks), k -> new ArrayList<>()).add(step); }
    }

    /** Everything a player carries. */
    static List<ItemStack> held(ServerPlayer player) {
        var bag = player.getInventory();
        return java.util.stream.IntStream.range(0, bag.getContainerSize()).mapToObj(bag::getItem).toList();
    }

    Bench(GameTestHelper h) {
        this.h = h;
        // The mock player of the game is always in creative mode, and some tests need survival.
        var server = h.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "bench"), false);
        player = new ServerPlayer(server, h.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override public void displayClientMessage(Component message, boolean overlay) { if (overlay) told = message; super.displayClientMessage(message, overlay); }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        SharedGameTests.mockConnection.accept(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.CREATIVE);
        player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(16, 2, 30))));
        // The bases stand at the middle of the world, where the game lets the player in and would keep the chunks loaded for them.
        // In the other tests it stays that way, or the game would look for places to spawn mobs round hundreds of players.
        if (System.getProperty("siliconicsBases") != null) h.getLevel().getChunkSource().move(player);
    }

    /** The loops a block says it sounds like now. */
    static List<Sounds.Cue> hums(Audible block) {
        List<Sounds.Cue> out = new ArrayList<>();
        block.hum((loop, load) -> out.add(loop));
        return out;
    }
    /** Writes down the game time of every sound of this kind at this place, until the test ends it. */
    Consumer<Sounds.Played> listen(Sounds.Cue cue, BlockPos absolute, List<Long> heard) {
        Consumer<Sounds.Played> ear = p -> { if (p.cue() == cue && p.pos().equals(absolute)) heard.add(h.getLevel().getGameTime()); };
        Sounds.HEARD.add(ear);
        return ear;
    }

    /** Fails unless the player was last told this, given by the end of its translation key. */
    void told(String key) { h.assertTrue(told.getContents() instanceof TranslatableContents c && c.getKey().equals("siliconics." + key), "the player was told " + told.getString() + " and not " + key); }
    /** Presses a button of the open screen of a player, as their game would. */
    static void press(ServerPlayer who, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(who.registryAccess(), buf -> { buf.writeVarInt(who.containerMenu.containerId); buf.writeVarInt(action); extra.accept(buf); })), who);
    }

    /** A stack by item name, such as {@code siliconics:ssd} or plain {@code ssd}. */
    static ItemStack stack(String item, int count) {
        var id = net.minecraft.resources.ResourceLocation.parse(item.contains(":") ? item : "siliconics:" + item);
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElseThrow(), count);
    }
    ResKey key(ItemStack stack) { return Keys.in(h.getLevel().registryAccess()).of(stack); }
    ResKey key(String item) { return key(stack(item, 1)); }

    Networks networks() { return Networks.of(h.getLevel().getServer()); }
    <T extends BlockEntity> T entity(BlockPos pos, Class<T> type) { return type.cast(h.getBlockEntity(pos)); }

    /** Places a block of this mod as the test player would, so that it has an owner. */
    BlockEntity machine(String block, BlockPos pos, Direction facing) {
        var b = ((net.minecraft.world.item.BlockItem) stack(block, 1).getItem()).getBlock();
        var state = b.defaultBlockState();
        if (state.hasProperty(dev.siliconics.block.MachineBlock.FACING)) state = state.setValue(dev.siliconics.block.MachineBlock.FACING, facing);
        h.setBlock(pos, state);
        BlockPos at = h.absolutePos(pos);
        b.setPlacedBy(h.getLevel(), at, state, player, ItemStack.EMPTY);
        BlockEntity be = h.getLevel().getBlockEntity(at);
        networks().attach(be);
        return be;
    }

    /** A basic computer with these drives, full of energy. */
    Computer computer(BlockPos pos, String... drives) {
        TowerCase tower = (TowerCase) machine("tower_case", pos, Direction.NORTH);
        Computer c = tower.computer();
        c.setItem(Computer.BOARD, stack("motherboard_server", 1));
        c.setItem(Computer.CPU, stack("cpu_octo", 1));
        c.setItem(Computer.COOLER, stack("cooler_liquid", 1));
        c.setItem(Computer.PSU, stack("psu_gold", 1));
        c.setItem(Computer.RAM, stack("ram_16", 1));
        for (int i = 0; i < drives.length; i++) c.setItem(Computer.SATA + i, stack(drives[i], 1));
        c.setItem(Computer.OS, stack("hdd", 1));
        energy(pos);
        return c;
    }
    /** Fills the energy buffer of a block. A full tower case runs for the length of any test. */
    void energy(BlockPos pos) { energy(pos, Long.MAX_VALUE / 4); }
    void energy(BlockPos pos, long fe) {
        if (h.getLevel().getBlockEntity(h.absolutePos(pos)) instanceof dev.siliconics.platform.Faces.Energy e) e.energyAt(null).insert(fe, true);
    }
    /** Empties the energy buffer of a machine. */
    void drain(NetDevice d) { if (d.source() != null) d.source().extract(Long.MAX_VALUE / 4, true); }

    /** Lays a cable from a side of one block to a side of another. Returns the reason it was refused, or null. */
    @Nullable String cable(CableType type, int colour, BlockPos from, Direction fromSide, BlockPos to, Direction toSide) {
        return Laying.lay(player, type, colour, new LayState(h.getLevel().dimension(), List.of(point(from, fromSide), point(to, toSide))));
    }
    @Nullable String cable(BlockPos from, Direction fromSide, BlockPos to, Direction toSide) { return cable(CableType.CAT5E, -1, from, fromSide, to, toSide); }
    LayState.Point point(BlockPos block, Direction side) { return new LayState.Point(h.absolutePos(block.relative(side)), Optional.of(side.getOpposite()), 0.5); }

    @Nullable CableEntity bundle(BlockPos pos) { return h.getLevel().getBlockEntity(h.absolutePos(pos)) instanceof CableEntity c ? c : null; }

    Network network(NetDevice d) {
        Network n = d.network();
        h.assertTrue(n != null, "the device is not in a network");
        return n;
    }
    void same(long actual, long wanted, String what) { h.assertValueEqual(actual, wanted, what); }
    void check(boolean ok, String otherwise) { h.assertTrue(ok, otherwise); }
    void fine(@Nullable String problem) { h.assertTrue(problem == null, "refused: " + problem); }
}

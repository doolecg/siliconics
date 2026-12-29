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
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Flat;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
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
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.GameType;
import org.jspecify.annotations.Nullable;

/** Building blocks for tests: a player, computers that run, and cables between them. Positions are those of the test platform. */
final class Bench {
    final GameTestHelper h;
    final EntityPlayerMP player;
    /** What the player was last told above the hotbar. */
    private Component told = Component.empty();

    Bench(GameTestHelper h) {
        this.h = h;
        // The mock player of the game is always in creative mode, and some tests need survival.
        player = new EntityPlayerMP(h.getLevel().getMinecraftServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "bench"), new PlayerInteractionManager(h.getLevel())) {
            @Override public void sendStatusMessage(ITextComponent message, boolean bar) { if (bar) told = Component.of(message); super.sendStatusMessage(message, bar); }
        };
        Joining.join(player);
        // Some mods give a book to everybody who joins.
        player.inventory.clear();
        player.setGameType(GameType.CREATIVE);
        Acts.move(player, Positions.atCenterOf(h.absolutePos(new BlockPos(16, 2, 30))));
    }

    /** The loops a block says it sounds like now. */
    static List<Sounds.Cue> hums(Audible block) {
        List<Sounds.Cue> out = new ArrayList<>();
        block.hum((loop, load) -> out.add(loop));
        return out;
    }
    /** Writes down the game time of every sound of this kind at this place, until the test ends it. */
    Consumer<Sounds.Played> listen(Sounds.Cue cue, BlockPos absolute, List<Long> heard) {
        Consumer<Sounds.Played> ear = p -> { if (p.cue() == cue && p.pos().equals(absolute)) heard.add(h.getLevel().getTotalWorldTime()); };
        Sounds.HEARD.add(ear);
        return ear;
    }

    /** Fails unless the player was last told this, given by the end of its translation key. */
    void told(String key) { h.assertTrue(("siliconics." + key).equals(Joining.key(told)), "the player was told " + told.getString() + " and not " + key); }
    /** Presses a button of the open screen of a player, as their game would. */
    static void press(EntityPlayerMP who, int action, Consumer<RegistryFriendlyByteBuf> extra) {
        Packets.receive(new Packets.ToServer("menu", Packets.pack(Entities.registryAccess(who), buf -> { buf.writeVarInt(who.openContainer.windowId); buf.writeVarInt(action); extra.accept(buf); })), who);
    }

    /** A stack by item name, such as {@code siliconics:ssd} or plain {@code ssd}. */
    static ItemStack stack(String item, int count) {
        ItemStack made = Flat.stack(item.contains(":") ? item : "siliconics:" + item, count);
        if (made.isEmpty()) throw new IllegalArgumentException("no item " + item);
        return made;
    }
    ResKey key(ItemStack stack) { return Keys.in(Levels.registryAccess(h.getLevel())).of(stack); }
    ResKey key(String item) { return key(stack(item, 1)); }

    Networks networks() { return Networks.of(h.getLevel().getMinecraftServer()); }
    <T extends TileEntity> T entity(BlockPos pos, Class<T> type) { return type.cast(h.getBlockEntity(pos)); }

    /** Places a block of this mod as the test player would, so that it has an owner. */
    TileEntity machine(String block, BlockPos pos, EnumFacing facing) {
        var b = ((ItemBlock) stack(block, 1).getItem()).getBlock();
        var state = b.getDefaultState();
        if (States.hasProperty(state, dev.siliconics.block.MachineBlock.FACING)) state = state.withProperty(dev.siliconics.block.MachineBlock.FACING, facing);
        h.setBlock(pos, state);
        BlockPos at = h.absolutePos(pos);
        b.onBlockPlacedBy(h.getLevel(), at, state, player, ItemStack.EMPTY);
        TileEntity be = h.getLevel().getTileEntity(at);
        networks().attach(be);
        return be;
    }

    /** A basic computer with these drives, full of energy. */
    Computer computer(BlockPos pos, String... drives) {
        TowerCase tower = (TowerCase) machine("tower_case", pos, EnumFacing.NORTH);
        Computer c = tower.computer();
        c.setInventorySlotContents(Computer.BOARD, stack("motherboard_server", 1));
        c.setInventorySlotContents(Computer.CPU, stack("cpu_octo", 1));
        c.setInventorySlotContents(Computer.COOLER, stack("cooler_liquid", 1));
        c.setInventorySlotContents(Computer.PSU, stack("psu_gold", 1));
        c.setInventorySlotContents(Computer.RAM, stack("ram_16", 1));
        for (int i = 0; i < drives.length; i++) c.setInventorySlotContents(Computer.SATA + i, stack(drives[i], 1));
        c.setInventorySlotContents(Computer.OS, stack("hdd", 1));
        energy(pos);
        return c;
    }
    /** Fills the energy buffer of a block. A full tower case runs for the length of any test. */
    void energy(BlockPos pos) { energy(pos, Long.MAX_VALUE / 4); }
    void energy(BlockPos pos, long fe) {
        if (h.getLevel().getTileEntity(h.absolutePos(pos)) instanceof dev.siliconics.platform.Faces.Energy e) e.energyAt(null).insert(fe, true);
    }
    /** Empties the energy buffer of a machine. */
    void drain(NetDevice d) { if (d.source() != null) d.source().extract(Long.MAX_VALUE / 4, true); }

    /** Lays a cable from a side of one block to a side of another. Returns the reason it was refused, or null. */
    @Nullable String cable(CableType type, int colour, BlockPos from, EnumFacing fromSide, BlockPos to, EnumFacing toSide) {
        return Laying.lay(player, type, colour, new LayState(Levels.dimension(h.getLevel()), List.of(point(from, fromSide), point(to, toSide))));
    }
    @Nullable String cable(BlockPos from, EnumFacing fromSide, BlockPos to, EnumFacing toSide) { return cable(CableType.CAT5E, -1, from, fromSide, to, toSide); }
    LayState.Point point(BlockPos block, EnumFacing side) { return new LayState.Point(h.absolutePos(block.offset(side)), Optional.of(side.getOpposite()), 0.5); }

    @Nullable CableEntity bundle(BlockPos pos) { return h.getLevel().getTileEntity(h.absolutePos(pos)) instanceof CableEntity c ? c : null; }

    Network network(NetDevice d) {
        Network n = d.network();
        h.assertTrue(n != null, "the device is not in a network");
        return n;
    }
    void same(long actual, long wanted, String what) { h.assertValueEqual(actual, wanted, what); }
    void check(boolean ok, String otherwise) { h.assertTrue(ok, otherwise); }
    void fine(@Nullable String problem) { h.assertTrue(problem == null, "refused: " + problem); }
}

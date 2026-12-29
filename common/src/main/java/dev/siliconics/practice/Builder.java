package dev.siliconics.practice;

import dev.siliconics.Keys;
import dev.siliconics.automation.CardItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.PartKind;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.energy.EnergyStore;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Commands;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Flat;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Servers;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.Platform;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.pocket.WorldSocket;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.sensor.QuantumSensor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * Puts up working machines, cables and signs for the practice world, the way a player would place them, so that they belong to that player.
 * All places and sides it is given count from {@link #from}, which is the world itself until that is called.
 */
public class Builder {
    /** The floor of the practice world is one below this. */
    static final int Y = 4;
    public final EntityPlayerMP p;
    final WorldServer level;
    public final Networks networks;

    /** Where the places count from, and whether what is built is turned round to face north. */
    private BlockPos origin = BlockPos.ORIGIN;
    private boolean turned;

    Builder(EntityPlayerMP p) { this.p = p; level = p.getServerWorld(); networks = Networks.of(level.getMinecraftServer()); }

    final void from(BlockPos origin, boolean turned) {
        this.origin = origin;
        this.turned = turned;
    }
    /** The place in the world. */
    public final BlockPos on(BlockPos at) { return turned ? new BlockPos(origin.getX() - at.getX(), origin.getY() + at.getY(), origin.getZ() - at.getZ()) : origin.add(at); }
    final EnumFacing on(EnumFacing side) { return turned && side.getAxis().isHorizontal() ? side.getOpposite() : side; }
    private LayState.Point on(LayState.Point p) { return new LayState.Point(on(p.cell()), p.side().map(this::on), p.y(), p.join()); }
    final @Nullable TileEntity entity(BlockPos at) { return level.getTileEntity(on(at)); }

    public static BlockPos at(int x) { return new BlockPos(x, Y, 0); }
    public void run(String command) {
        Servers.getCommands(level.getMinecraftServer()).performPrefixedCommand(Entities.createCommandSourceStack(p).withSuppressedOutput().withPermission(Commands.LEVEL_OWNERS), command);
    }
    public static void fine(String problem) { if (problem != null) throw new IllegalStateException(problem); }

    public static ItemStack stack(String item, int count) {
        ItemStack stack = Flat.stack(item.contains(":") ? item : "siliconics:" + item, count);
        if (stack.isEmpty()) throw new IllegalArgumentException("no item " + item);
        return stack;
    }
    public static String full(String item) { return item.contains(":") ? item : "minecraft:" + item; }
    public ResKey key(String item) { return Keys.in(Levels.registryAccess(level)).of(stack(full(item), 1)); }

    public static IBlockState block(String name) { return Flat.state(name.contains(":") ? name : "siliconics:" + name); }
    public void fill(IBlockState state, BlockPos from, BlockPos to) { for (BlockPos at : BlockPos.getAllInBox(on(from), on(to))) level.setBlockState(at, state); }
    /** Puts down a block of the game that faces the way the machines do. */
    void stand(IBlockState state, BlockPos at) {
        for (var property : state.getPropertyKeys()) if (property.getName().equals("facing")) state = facing(state, property, on(EnumFacing.SOUTH).getName());
        level.setBlockState(on(at), state);
    }
    /** Takes away all that stands in a box of the world, from the top down, with what falls out of it. */
    void empty(BlockPos low, BlockPos high) {
        for (int y = high.getY(); y >= low.getY(); y--) {
            for (BlockPos at : BlockPos.getAllInBox(Positions.atY(low, y), Positions.atY(high, y))) if (!level.isAirBlock(at)) level.setBlockState(at, Flat.state("air"));
        }
        Levels.getEntitiesOfClass(level, EntityItem.class, Positions.box(low, high).grow(2)).forEach(EntityItem::setDead);
    }

    /**
     * A clean room of 7 × 7 × 7 blocks from its lowest corner, with a quantum computer in it. Sockets for data and power are in
     * the west wall. The controller in the roof still needs its power. If it is not {@code whole}, the capacitor and the casing
     * in front of that are missing.
     */
    void quantumRoom(BlockPos low, boolean whole) {
        IBlockState wall = block("clean_wall"), glass = block("clean_glass"), air = Flat.state("air");
        fill(wall, low, low.add(6, 6, 6));
        fill(air, low.add(1, 1, 1), low.add(5, 5, 5));
        fill(block("clean_filter"), low.add(1, 6, 1), low.add(5, 6, 5));
        for (int x = 1; x <= 4; x += 3) fill(glass, low.add(x, 1, 6), low.add(x + 1, 4, 6));
        fill(air, low.add(3, 1, 6), low.add(3, 2, 6));
        use(stack("clean_door", 1), low.add(3, 0, 6), EnumFacing.UP);
        machine("clean_controller", low.add(3, 6, 3));
        fill(block("quantum_casing"), low.add(2, 1, 2), low.add(4, 5, 4));
        fill(block("quantum_glass"), low.add(3, 2, 4), low.add(3, 3, 4));
        fill(air, low.add(3, 3, 3), low.add(3, 3, 3));
        fill(air, low.add(3, 4, 3), low.add(3, 4, 4));
        machine("cryostat", core(low));
        put(core(low), Cryostat.QPU, "qpu", 1);
        machine("quantum_port", low.add(2, 1, 2));
        machine("wall_socket", low.add(0, 1, 1), EnumFacing.WEST);
        machine("wall_socket", low.add(0, 1, 2), EnumFacing.WEST);
        if (!whole) return;
        machine("capacitor", low.add(3, 4, 3));
        machine("quantum_casing", low.add(3, 4, 4));
    }
    /** Where the cryostat of a {@link #quantumRoom} stands. */
    static BlockPos core(BlockPos low) { return low.add(3, 2, 3); }
    /** Fills what a machine or an energy store holds. */
    void charge(BlockPos at) {
        Buffer energy = switch (entity(at)) {
            case EnergyStore s -> s.energy();
            case WorldLoader l -> l.energy();
            case QuantumSensor s -> s.energy();
            case null, default -> throw new IllegalStateException("nothing to charge at " + at);
        };
        energy.insert(energy.capacity(), true);
    }
    /** Puts a world port in the free space at {@code at}, on the block next to it on that side. */
    WorldSocket port(BlockPos at, EnumFacing side) {
        fine(Laying.place(p, on(at), on(side), Pockets.SOCKET, stack("world_socket", 1), 0));
        return (WorldSocket) ((CableEntity) entity(at)).part(on(side));
    }
    /** The first world port in a block space, or null. */
    public static @Nullable WorldSocket port(WorldServer level, BlockPos at) {
        if (!(level.getTileEntity(at) instanceof CableEntity c)) return null;
        for (CablePart part : c.parts()) if (part instanceof WorldSocket port) return port;
        return null;
    }
    WorldSocket port(BlockPos at, EnumFacing side, PortMode mode, String name, String... samples) {
        WorldSocket port = port(at, side);
        port.mode(mode);
        port.rename(name);
        port.samples(Arrays.stream(samples).map(this::key).toList());
        return port;
    }

    public void machine(String name, BlockPos at) { machine(name, at, EnumFacing.SOUTH); }
    public void machine(String name, BlockPos at, EnumFacing facing) {
        ItemStack stack = stack(name, 1);
        Block block = ((ItemBlock) stack.getItem()).getBlock();
        var state = block.getDefaultState();
        for (var property : state.getPropertyKeys()) if (property.getName().equals("facing")) state = facing(state, property, on(facing).getName());
        BlockPos place = on(at);
        level.setBlockState(place, state);
        block.onBlockPlacedBy(level, place, state, p, stack);
        networks.attach(level.getTileEntity(place));
    }
    public void fuel(BlockPos at) {
        machine("generator", at);
        put(at, 0, "minecraft:coal_block", 64);
    }
    public void use(ItemStack held, BlockPos on, EnumFacing side) {
        p.setHeldItem(EnumHand.MAIN_HAND, held);
        // Doors and the like turn to whoever puts them down.
        float yaw = p.rotationYaw;
        Entities.setYRot(p, turned ? 0 : 180);
        Players.useItemOn(p.interactionManager, p, level, held, EnumHand.MAIN_HAND, new BlockHitResult(Positions.relative(Positions.atCenterOf(on(on)), on(side), .5), on(side), on(on), false));
        Entities.setYRot(p, yaw);
        p.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
    }
    public NetDevice device(BlockPos at) { return ((MachineEntity) entity(at)).deviceAt(EnumFacing.UP, 0); }
    public IInventory container(BlockPos at) { return entity(at) instanceof IInventory c ? c : (IInventory) device(at); }
    public void put(BlockPos at, int slot, String item, int count) { container(at).setInventorySlotContents(slot, stack(item, count)); }
    public void parts(BlockPos at, String board, String cpu, String cooler, String psu, String ram, String drive) {
        String[] in = {board, cpu, cooler, psu, ram};
        for (int i = 0; i < in.length; i++) put(at, i, in[i], 1);
        if (drive != null) put(at, Computer.SATA, drive, 1);
    }
    public void chest(BlockPos at, Object... items) {
        stand(Flat.state("chest"), at);
        for (int i = 0; i < items.length; i += 2) put(at, i / 2, full((String) items[i]), (int) items[i + 1]);
    }

    public static LayState.Point side(BlockPos block, EnumFacing side) { return new LayState.Point(block.offset(side), Optional.of(side.getOpposite()), 0.5); }
    /** A block the cable passes on its way. */
    static LayState.Point past(BlockPos cell) { return new LayState.Point(cell, Optional.empty(), 0.5); }
    /** The entry for this kind of cable in one side of a rack. */
    public static LayState.Point entry(BlockPos rack, EnumFacing side, CableType type) { return side(type.carriesData() ? rack.up() : rack, side); }
    public void lead(BlockPos rack, int from, int to) { fine(((RackEntity) entity(rack)).lead(p, from, to, CableType.CAT6A)); }
    public void power(LayState.Point... points) { data(CableType.POWER, -1, points); }
    public void data(CableType type, int colour, LayState.Point... points) {
        String problem = Laying.lay(p, type, colour, new LayState(Levels.dimension(level), Arrays.stream(points).map(this::on).toList()), true);
        if (problem != null) throw new IllegalStateException(type + " from " + points[0] + " to " + points[points.length - 1] + ": " + problem);
    }
    /** The plate on top of a block. */
    public PortPlate plate(BlockPos block) { return plate(block.up(), EnumFacing.DOWN); }
    PortPlate plate(BlockPos cell, EnumFacing side) { return (PortPlate) ((CableEntity) entity(cell)).part(on(side)); }
    /** A plate put by hand, for what a cable makes none at: plain ground, plants and water. */
    void placePlate(BlockPos cell, EnumFacing side) { fine(Laying.place(p, on(cell), on(side), PartKind.byId("port_plate"), stack("port_plate", 1), 0)); }
    public static ItemStack card(String name, CardSettings settings, String... modules) {
        ItemStack out = stack(name, 1);
        CardItem.set(out, settings);
        if (modules.length > 0) CardItem.setModules(out, Arrays.stream(modules).map(m -> stack(m, 1)).toList());
        return out;
    }
    /** A recipe for the fabricator, or for a machine card if it has a maker. */
    public ItemStack stick(String result, int count, String maker, Object... in) {
        List<Ingredient> inputs = new ArrayList<>();
        for (int i = 0; i < in.length; i += 2) inputs.add(new Ingredient(List.of(key((String) in[i])), (int) in[i + 1]));
        return RecipeStick.write(new Recipe(key(result).id(), new ResAmount(key(result), count), inputs, List.of(), maker, maker.isEmpty()));
    }

    // ------------------------------------------------------------------ words
    private static final int BOARD = 0xD0171619, NAME = 0xF7A43C, TEXT = 0xDADAE0, WHITE = 0xFFFFFF;

    /** The lines of a label, or the pages of a book, from the language file. */
    private static Stream<String> texts(String key, int count) { return IntStream.rangeClosed(1, count).mapToObj(i -> "siliconics.tour." + key + "." + i); }
    /** Words that stand still and face the way the machines do. Their lower edge is at {@code y}. */
    private void words(double x, double y, double z, double scale, int board, List<Words.Line> lines) {
        level.spawnEntity(new Words(level, origin.getX() + (turned ? 1 - x : x), y, origin.getZ() + (turned ? 1 - z : z), turned ? 180 : 0, scale, board, lines));
    }
    void noWords() { for (Words w : Levels.getEntitiesOfClass(level, Words.class, Positions.box(new BlockPos(-30_000, 0, -30_000), new BlockPos(30_000, 255, 30_000)))) w.setDead(); }
    /** The name of a thing and what it is for, on the wall behind it. */
    public void sign(int x, String key, int lines) { label(x, Y + 3.1, -1.97, key, lines); }
    /** The same one row up, for a thing right beside one that has a label. */
    void high(int x, String key, int lines) { label(x, Y + 3.85, -1.97, key, lines); }
    /** The same on the ground before a thing that hides the wall. */
    void foot(int x, String key, int lines) { label(x, Y + 0.05, 2.1, key, lines); }
    /** The same over a thing that has no wall behind it. */
    public void post(int x, String key, int lines) { label(x, Y + 1.15, 0.5, key, lines); }
    private void label(int x, double y, double z, String key, int lines) {
        List<String> all = texts(key, lines).toList();
        words(x + 0.5, y, z, 0.55, BOARD, IntStream.range(0, all.size()).mapToObj(i -> new Words.Line(all.get(i), i == 0 ? NAME : TEXT)).toList());
    }
    /** Large words, in white. */
    void title(double x, double y, double z, double scale, String key) { words(x, y, z, scale, 0, List.of(new Words.Line("siliconics.tour." + key, WHITE))); }
    /** Large words that face the gate of the street, whose beam stands across it. */
    void board(double x, double y, double z, double scale, String key) { level.spawnEntity(new Words(level, x, y, z, 90, scale, 0, List.of(new Words.Line("siliconics.tour." + key, WHITE)))); }

    private static final String TITLE = "Siliconics";
    /** A book to read, in a frame on a stand. It opens at a click, like one on a lectern of newer versions. */
    public void book(int x, String key, int pages) {
        BlockPos at = new BlockPos(x, Y, 1);
        level.setBlockState(on(at), Flat.state("bookshelf"));
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("title", TITLE);
        tag.setString("author", TITLE);
        NBTTagList all = new NBTTagList();
        texts(key, pages).forEach(page -> all.appendTag(new NBTTagString("{\"translate\":\"" + page + "\"}")));
        tag.setTag("pages", all);
        book.setTagCompound(tag);
        EntityItemFrame frame = new EntityItemFrame(level, on(at.south()), on(EnumFacing.SOUTH));
        frame.setDisplayedItem(book);
        level.spawnEntity(frame);
    }
    /** The book of a stand, or nothing if this is anything else. */
    public static ItemStack reads(Entity entity) {
        if (!(entity instanceof EntityItemFrame frame)) return ItemStack.EMPTY;
        ItemStack held = frame.getDisplayedItem();
        return held.getItem() == Items.WRITTEN_BOOK && held.hasTagCompound() && held.getTagCompound().getString("author").equals(TITLE) ? held : ItemStack.EMPTY;
    }
    /** Keeps the ground between two corners loaded, however far the players are, or lets go of it. */
    static void hold(WorldServer level, BlockPos from, BlockPos to, boolean on) {
        for (int x = from.getX() >> 4; x <= to.getX() >> 4; x++) for (int z = from.getZ() >> 4; z <= to.getZ() >> 4; z++) {
            Platform.GET.loadChunk(level, HOLDER, new ChunkPos(x, z), on);
            if (on) level.getChunk(x, z);
        }
    }
    /** No block can stand here, so nothing else holds chunks in its name. */
    private static final BlockPos HOLDER = new BlockPos(0, -1, 0);

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState facing(IBlockState state, IProperty property, String name) {
        com.google.common.base.Optional<Comparable> value = property.parseValue(name);
        return value.isPresent() ? (IBlockState) state.withProperty(property, value.get()) : state;
    }
}

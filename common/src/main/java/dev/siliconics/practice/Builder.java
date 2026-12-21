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
import dev.siliconics.computer.Computer;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.energy.EnergyStore;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Buffer;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.pocket.WorldSocket;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.rack.RackEntity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Puts up working machines, cables and signs for the practice world, the way a player would place them, so that they belong to that player. */
public class Builder {
    /** The floor of the practice world is one below this. */
    static final int Y = -60;
    public final ServerPlayer p;
    final ServerLevel level;
    public final Networks networks;

    Builder(ServerPlayer p) { this.p = p; level = p.serverLevel(); networks = Networks.of(level.getServer()); }

    public static BlockPos at(int x) { return new BlockPos(x, Y, 0); }
    public void run(String command) {
        level.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(Commands.LEVEL_OWNERS), command);
    }
    public static void fine(String problem) { if (problem != null) throw new IllegalStateException(problem); }

    public static ItemStack stack(String item, int count) {
        ResourceLocation id = ResourceLocation.parse(item.contains(":") ? item : "siliconics:" + item);
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalArgumentException("no item " + id)), count);
    }
    public static String full(String item) { return item.contains(":") ? item : "minecraft:" + item; }
    public ResKey key(String item) { return Keys.in(level.registryAccess()).of(stack(full(item), 1)); }

    public static BlockState block(String name) { return ((BlockItem) stack(name, 1).getItem()).getBlock().defaultBlockState(); }
    public void fill(BlockState state, BlockPos from, BlockPos to) { for (BlockPos at : BlockPos.betweenClosed(from, to)) level.setBlockAndUpdate(at, state); }
    /** Takes away all that stands in a box, from the top down, with what falls out of it. */
    void empty(BlockPos low, BlockPos high) {
        for (int y = high.getY(); y >= low.getY(); y--) {
            for (BlockPos at : BlockPos.betweenClosed(low.atY(y), high.atY(y))) if (!level.isEmptyBlock(at)) level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        }
        level.getEntitiesOfClass(ItemEntity.class, AABB.encapsulatingFullBlocks(low, high).inflate(2)).forEach(ItemEntity::discard);
    }

    /**
     * A clean room of 7 × 7 × 7 blocks from its lowest corner, with a quantum computer in it. Sockets for data and power are in
     * the west wall. The controller in the roof still needs its power. If it is not {@code whole}, the capacitor and the casing
     * in front of that are missing.
     */
    void quantumRoom(BlockPos low, boolean whole) {
        BlockState wall = block("clean_wall"), glass = block("clean_glass"), air = Blocks.AIR.defaultBlockState();
        fill(wall, low, low.offset(6, 6, 6));
        fill(air, low.offset(1, 1, 1), low.offset(5, 5, 5));
        fill(block("clean_filter"), low.offset(1, 6, 1), low.offset(5, 6, 5));
        for (int x = 1; x <= 4; x += 3) fill(glass, low.offset(x, 1, 6), low.offset(x + 1, 4, 6));
        fill(air, low.offset(3, 1, 6), low.offset(3, 2, 6));
        use(stack("clean_door", 1), low.offset(3, 0, 6), Direction.UP);
        machine("clean_controller", low.offset(3, 6, 3));
        fill(block("quantum_casing"), low.offset(2, 1, 2), low.offset(4, 5, 4));
        fill(block("quantum_glass"), low.offset(3, 2, 4), low.offset(3, 3, 4));
        fill(air, low.offset(3, 3, 3), low.offset(3, 3, 3));
        fill(air, low.offset(3, 4, 3), low.offset(3, 4, 4));
        machine("cryostat", core(low));
        put(core(low), Cryostat.QPU, "qpu", 1);
        machine("quantum_port", low.offset(2, 1, 2));
        machine("wall_socket", low.offset(0, 1, 1), Direction.WEST);
        machine("wall_socket", low.offset(0, 1, 2), Direction.WEST);
        if (!whole) return;
        machine("capacitor", low.offset(3, 4, 3));
        machine("quantum_casing", low.offset(3, 4, 4));
    }
    /** Where the cryostat of a {@link #quantumRoom} stands. */
    static BlockPos core(BlockPos low) { return low.offset(3, 2, 3); }
    /** Fills what a machine or an energy store holds. */
    void charge(BlockPos at) {
        Buffer energy = switch (level.getBlockEntity(at)) {
            case EnergyStore s -> s.energy();
            case WorldLoader l -> l.energy();
            case null, default -> throw new IllegalStateException("nothing to charge at " + at);
        };
        energy.insert(energy.capacity(), true);
    }
    /** Puts a world port in the free space at {@code at}, on the block next to it on that side. */
    WorldSocket port(BlockPos at, Direction side) {
        fine(Laying.place(p, at, side, Pockets.SOCKET, stack("world_socket", 1), 0));
        return (WorldSocket) ((CableEntity) level.getBlockEntity(at)).part(side);
    }
    /** The first world port in a block space, or null. */
    public static @Nullable WorldSocket port(ServerLevel level, BlockPos at) {
        if (!(level.getBlockEntity(at) instanceof CableEntity c)) return null;
        for (CablePart part : c.parts()) if (part instanceof WorldSocket port) return port;
        return null;
    }
    WorldSocket port(BlockPos at, Direction side, PortMode mode, String name, String... samples) {
        WorldSocket port = port(at, side);
        port.mode(mode);
        port.rename(name);
        port.samples(Arrays.stream(samples).map(this::key).toList());
        return port;
    }

    public void machine(String name, BlockPos at) { machine(name, at, Direction.SOUTH); }
    public void machine(String name, BlockPos at, Direction facing) {
        ItemStack stack = stack(name, 1);
        Block block = ((BlockItem) stack.getItem()).getBlock();
        var state = block.defaultBlockState();
        for (var property : state.getProperties()) if (property.getName().equals("facing")) state = facing(state, property, facing.getName());
        level.setBlockAndUpdate(at, state);
        block.setPlacedBy(level, at, state, p, stack);
        networks.attach(level.getBlockEntity(at));
    }
    public void fuel(BlockPos at) {
        machine("generator", at);
        put(at, 0, "minecraft:coal_block", 64);
    }
    public void use(ItemStack held, BlockPos on, Direction side) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        p.gameMode.useItemOn(p, level, held, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).relative(side, .5), side, on, false));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }
    public NetDevice device(BlockPos at) { return ((MachineEntity) level.getBlockEntity(at)).deviceAt(Direction.UP, 0); }
    public Container container(BlockPos at) { return level.getBlockEntity(at) instanceof Container c ? c : (Container) device(at); }
    public void put(BlockPos at, int slot, String item, int count) { container(at).setItem(slot, stack(item, count)); }
    public void parts(BlockPos at, String board, String cpu, String cooler, String psu, String ram, String drive) {
        String[] in = {board, cpu, cooler, psu, ram};
        for (int i = 0; i < in.length; i++) put(at, i, in[i], 1);
        if (drive != null) put(at, Computer.SATA, drive, 1);
    }
    public void chest(BlockPos at, Object... items) {
        run("setblock %d %d %d chest[facing=south]".formatted(at.getX(), at.getY(), at.getZ()));
        for (int i = 0; i < items.length; i += 2) put(at, i / 2, full((String) items[i]), (int) items[i + 1]);
    }

    public static LayState.Point side(BlockPos block, Direction side) { return new LayState.Point(block.relative(side), Optional.of(side.getOpposite()), 0.5); }
    /** A block the cable passes on its way. */
    static LayState.Point past(BlockPos cell) { return new LayState.Point(cell, Optional.empty(), 0.5); }
    /** The entry for this kind of cable in one side of a rack. */
    public static LayState.Point entry(BlockPos rack, Direction side, CableType type) { return side(type.carriesData() ? rack.above() : rack, side); }
    public void lead(BlockPos rack, int from, int to) { fine(((RackEntity) level.getBlockEntity(rack)).lead(p, from, to, CableType.CAT6A)); }
    public void power(LayState.Point... points) { data(CableType.POWER, -1, points); }
    public void data(CableType type, int colour, LayState.Point... points) {
        String problem = Laying.lay(p, type, colour, new LayState(level.dimension(), List.of(points)), true);
        if (problem != null) throw new IllegalStateException(type + " from " + points[0] + " to " + points[points.length - 1] + ": " + problem);
    }
    /** The plate on top of a block. */
    public PortPlate plate(BlockPos block) { return (PortPlate) ((CableEntity) level.getBlockEntity(block.above())).part(Direction.DOWN); }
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
        return RecipeStick.write(new Recipe(full(result), new ResAmount(key(result), count), inputs, List.of(), maker, maker.isEmpty()));
    }

    /** The lines of a sign, or the pages of a book, from the language file. */
    private static String texts(String key, int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> "{translate:\"siliconics.tour.%s.%d\"}".formatted(key, i)).collect(Collectors.joining(","));
    }
    private static String front(String key, int lines) {
        return "is_waxed:1b,front_text:{messages:[" + texts(key, lines) + ",\"\"".repeat(4 - lines) + "]}";
    }
    public void sign(int x, String key, int lines) { sign(x, 2, key, lines); }
    public void sign(int x, int up, String key, int lines) { run("setblock %d %d -2 oak_wall_sign[facing=south]{%s}".formatted(x, Y + up, front(key, lines))); }
    /** A sign on a post, where there is no wall. */
    public void post(int x, String key, int lines) { run("setblock %d %d 2 oak_sign[rotation=0]{%s}".formatted(x, Y, front(key, lines))); }
    public void book(int x, String key, int pages) {
        run("setblock %d %d 1 lectern[facing=south,has_book=true]{Book:{id:\"minecraft:written_book\",count:1,components:{\"minecraft:written_book_content\":{title:\"Siliconics\",author:\"Siliconics\",pages:[%s]}}}}"
                .formatted(x, Y, texts(key, pages)));
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState facing(BlockState state, Property property, String name) {
        Optional<Comparable> value = property.getValue(name);
        return value.isPresent() ? (BlockState) state.setValue(property, value.get()) : state;
    }
}

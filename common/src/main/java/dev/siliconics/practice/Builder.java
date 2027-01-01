package dev.siliconics.practice;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Buffer;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.PortMode;
import dev.siliconics.pocket.WorldLoader;
import dev.siliconics.pocket.WorldSocket;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.sensor.QuantumSensor;
import dev.siliconics.whole.Structure;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Puts up working machines, cables and signs for the practice world, the way a player would place them, so that they belong to that player.
 * All places and sides it is given count from {@link #from}, which is the world itself until that is called.
 */
public class Builder {
    /** The floor of the practice world is one below this. */
    static final int Y = -60;
    public final ServerPlayer p;
    final ServerLevel level;
    public final Networks networks;

    /** Where the places count from, and whether what is built is turned round to face north. */
    private BlockPos origin = BlockPos.ZERO;
    private boolean turned;

    Builder(ServerPlayer p) { this.p = p; level = p.serverLevel(); networks = Networks.of(level.getServer()); }

    final void from(BlockPos origin, boolean turned) {
        this.origin = origin;
        this.turned = turned;
    }
    /** The place in the world. */
    public final BlockPos on(BlockPos at) { return turned ? new BlockPos(origin.getX() - at.getX(), origin.getY() + at.getY(), origin.getZ() - at.getZ()) : origin.offset(at); }
    final Direction on(Direction side) { return turned && side.getAxis().isHorizontal() ? side.getOpposite() : side; }
    private LayState.Point on(LayState.Point p) { return new LayState.Point(on(p.cell()), p.side().map(this::on), p.y(), p.join()); }
    final @Nullable BlockEntity entity(BlockPos at) { return level.getBlockEntity(on(at)); }

    public static BlockPos at(int x) { return new BlockPos(x, Y, 0); }
    public void run(String command) {
        level.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput().withPermission(Commands.LEVEL_OWNERS), command);
    }
    public static void fine(String problem) { if (problem != null) throw new IllegalStateException(problem); }

    public static ItemStack stack(String item, int count) {
        ResourceLocation id = new ResourceLocation(item.contains(":") ? item : "siliconics:" + item);
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalArgumentException("no item " + id)), count);
    }
    public static String full(String item) { return item.contains(":") ? item : "minecraft:" + item; }
    public ResKey key(String item) { return Keys.in(level.registryAccess()).of(stack(full(item), 1)); }

    public static BlockState block(String name) { return ((BlockItem) stack(name, 1).getItem()).getBlock().defaultBlockState(); }
    public void fill(BlockState state, BlockPos from, BlockPos to) { for (BlockPos at : BlockPos.betweenClosed(on(from), on(to))) level.setBlockAndUpdate(at, state); }
    void fill(Block block, BlockPos from, BlockPos to) { fill(block.defaultBlockState(), from, to); }
    /** Puts down a block of the game that faces the way the machines do. */
    void stand(Block block, BlockPos at) {
        BlockState state = block.defaultBlockState();
        for (var property : state.getProperties()) if (property.getName().equals("facing")) state = facing(state, property, on(Direction.SOUTH).getName());
        level.setBlockAndUpdate(on(at), state);
    }
    /** Takes away all that stands in a box of the world, from the top down, with what falls out of it. */
    void empty(BlockPos low, BlockPos high) {
        for (int y = high.getY(); y >= low.getY(); y--) {
            for (BlockPos at : BlockPos.betweenClosed(low.atY(y), high.atY(y))) if (!level.isEmptyBlock(at)) level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        }
        level.getEntitiesOfClass(ItemEntity.class, AABB.of(BoundingBox.fromCorners(low, high)).inflate(2)).forEach(ItemEntity::discard);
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
    /** A tunnel or a reactor around its core, with its port at one of the places that may have it. */
    void structure(Structure what, String core, BlockPos at, BlockPos port) {
        for (var place : what.plan.places()) {
            BlockState state = what.block(place.kind()).defaultBlockState();
            if (!state.isAir()) level.setBlockAndUpdate(Structure.at(on(at), on(Direction.SOUTH), place.at()), state);
        }
        machine("quantum_port", port);
        machine(core, at);
    }
    /** Fills what a machine or an energy store holds. */
    void charge(BlockPos at) {
        var found = entity(at);
        Buffer energy;
        if (found instanceof EnergyStore s) energy = s.energy();
        else if (found instanceof WorldLoader l) energy = l.energy();
        else if (found instanceof QuantumSensor s) energy = s.energy();
        else throw new IllegalStateException("nothing to charge at " + at);
        energy.insert(energy.capacity(), true);
    }
    /** Puts a world port in the free space at {@code at}, on the block next to it on that side. */
    WorldSocket port(BlockPos at, Direction side) {
        fine(Laying.place(p, on(at), on(side), Pockets.SOCKET, stack("world_socket", 1), 0));
        return (WorldSocket) ((CableEntity) entity(at)).part(on(side));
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
        for (var property : state.getProperties()) if (property.getName().equals("facing")) state = facing(state, property, on(facing).getName());
        BlockPos place = on(at);
        level.setBlockAndUpdate(place, state);
        block.setPlacedBy(level, place, state, p, stack);
        networks.attach(level.getBlockEntity(place));
    }
    public void fuel(BlockPos at) {
        machine("generator", at);
        put(at, 0, "minecraft:coal_block", 64);
    }
    public void use(ItemStack held, BlockPos on, Direction side) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        // Doors and the like turn to whoever puts them down.
        float yaw = p.getYRot();
        p.setYRot(turned ? 0 : 180);
        p.gameMode.useItemOn(p, level, held, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on(on)).relative(on(side), .5), on(side), on(on), false));
        p.setYRot(yaw);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }
    public NetDevice device(BlockPos at) { return ((MachineEntity) entity(at)).deviceAt(Direction.UP, 0); }
    public Container container(BlockPos at) { return entity(at) instanceof Container c ? c : (Container) device(at); }
    public void put(BlockPos at, int slot, String item, int count) { container(at).setItem(slot, stack(item, count)); }
    public void parts(BlockPos at, String board, String cpu, String cooler, String psu, String ram, String drive) {
        String[] in = {board, cpu, cooler, psu, ram};
        for (int i = 0; i < in.length; i++) put(at, i, in[i], 1);
        if (drive != null) put(at, Computer.SATA, drive, 1);
    }
    public void chest(BlockPos at, Object... items) {
        stand(Blocks.CHEST, at);
        for (int i = 0; i < items.length; i += 2) put(at, i / 2, full((String) items[i]), (int) items[i + 1]);
    }

    public static LayState.Point side(BlockPos block, Direction side) { return new LayState.Point(block.relative(side), Optional.of(side.getOpposite()), 0.5); }
    /** A block the cable passes on its way. */
    static LayState.Point past(BlockPos cell) { return new LayState.Point(cell, Optional.empty(), 0.5); }
    /** The entry for this kind of cable in one side of a rack. */
    public static LayState.Point entry(BlockPos rack, Direction side, CableType type) { return side(type.carriesData() ? rack.above() : rack, side); }
    public void lead(BlockPos rack, int from, int to) { fine(((RackEntity) entity(rack)).lead(p, from, to, CableType.CAT6A)); }
    public void power(LayState.Point... points) { data(CableType.POWER, -1, points); }
    public void data(CableType type, int colour, LayState.Point... points) {
        String problem = Laying.lay(p, type, colour, new LayState(level.dimension(), Arrays.stream(points).map(this::on).toList()), true);
        if (problem != null) throw new IllegalStateException(type + " from " + points[0] + " to " + points[points.length - 1] + ": " + problem);
    }
    /** The plate on top of a block. */
    public PortPlate plate(BlockPos block) { return plate(block.above(), Direction.DOWN); }
    PortPlate plate(BlockPos cell, Direction side) { return (PortPlate) ((CableEntity) entity(cell)).part(on(side)); }
    /** A plate put by hand, for what a cable makes none at: plain ground, plants and water. */
    void placePlate(BlockPos cell, Direction side) { fine(Laying.place(p, on(cell), on(side), PartKind.byId("port_plate"), stack("port_plate", 1), 0)); }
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

    // ------------------------------------------------------------------ words
    /** Marks the words that hang in the air, so that they can be taken away again. */
    private static final String WORDS = "siliconics_tour";
    private static final int BOARD = 0xD0171619;

    /** The lines of a label, or the pages of a book, from the language file. 1.21.1 reads words in block and entity data as JSON inside a string. */
    private static Stream<String> texts(String key, int count) { return IntStream.rangeClosed(1, count).mapToObj(i -> "\"translate\":\"siliconics.tour.%s.%d\"".formatted(key, i)); }
    // 1.21.1 writes an error to its log for words that do not say how they are aligned.
    /** Words that stand still and face the way the machines do. Their lower edge is at {@code y}. */
    private void words(double x, double y, double z, double scale, int board, List<String> lines) {
        double wx = origin.getX() + (turned ? 1 - x : x), wz = origin.getZ() + (turned ? 1 - z : z);
        run(String.format(Locale.ROOT, "summon text_display %.3f %.3f %.3f {Tags:[\"%s\"],Rotation:[%df,0f],background:%d,line_width:1000,transformation:{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[%.3ff,%.3ff,1f]},"
                + "brightness:{sky:15,block:15},alignment:\"center\",text:'[\"\",%s]'}", wx, y, wz, WORDS, turned ? 180 : 0, board, scale, scale, String.join(",\"\\\\n\",", lines)));
    }
    void noWords() { run("kill @e[type=text_display,tag=%s]".formatted(WORDS)); }
    /** The name of a thing and what it is for, on the wall behind it. */
    public void sign(int x, String key, int lines) { label(x, Y + 3.1, -1.97, key, lines); }
    /** The same one row up, for a thing right beside one that has a label. */
    void high(int x, String key, int lines) { label(x, Y + 3.85, -1.97, key, lines); }
    /** The same on the ground before a thing that hides the wall. */
    void foot(int x, String key, int lines) { label(x, Y + 0.05, 2.1, key, lines); }
    /** The same over a thing that has no wall behind it. */
    public void post(int x, String key, int lines) { label(x, Y + 1.15, 0.5, key, lines); }
    /** The same over something that stands apart from the bays. */
    void away(BlockPos at, String key, int lines) { label(at.getX(), Y + 1.15, at.getZ() + 0.5, key, lines); }
    private void label(int x, double y, double z, String key, int lines) {
        List<String> all = texts(key, lines).toList();
        words(x + 0.5, y, z, 0.55, BOARD, IntStream.range(0, all.size()).mapToObj(i -> "{%s,\"color\":\"%s\"}".formatted(all.get(i), i == 0 ? "#F7A43C" : "#DADAE0")).toList());
    }
    /** Large words, in white. */
    void title(double x, double y, double z, double scale, String key) { words(x, y, z, scale, 0, List.of("{\"translate\":\"siliconics.tour.%s\",\"color\":\"white\"}".formatted(key))); }
    /** Large words that face the gate of the street, whose beam stands across it. */
    void board(double x, double y, double z, double scale, String key) {
        run(String.format(Locale.ROOT, "summon text_display %.3f %.3f %.3f {Tags:[\"%s\"],Rotation:[90f,0f],background:0,line_width:1000,transformation:{translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[%.3ff,%.3ff,1f]},"
                + "brightness:{sky:15,block:15},alignment:\"center\",text:'{\"translate\":\"siliconics.tour.%s\",\"color\":\"white\"}'}", x, y, z, WORDS, scale, scale, key));
    }
    public void book(int x, String key, int pages) {
        BlockPos at = on(new BlockPos(x, Y, 1));
        run("setblock %d %d %d lectern[facing=%s,has_book=true]{Book:{id:\"minecraft:written_book\",count:1,components:{\"minecraft:written_book_content\":{title:\"Siliconics\",author:\"Siliconics\",pages:[%s]}}}}"
                .formatted(at.getX(), at.getY(), at.getZ(), on(Direction.SOUTH).getName(), texts(key, pages).map(t -> "'{" + t + "}'").collect(Collectors.joining(","))));
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState facing(BlockState state, Property property, String name) {
        Optional<Comparable> value = property.getValue(name);
        return value.isPresent() ? (BlockState) state.setValue(property, value.get()) : state;
    }
}

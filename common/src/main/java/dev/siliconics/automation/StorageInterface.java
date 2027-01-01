package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.Maths;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.ResourcePort;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The storage of one network as a block that the plates of another network, and pipes, put things into and take them out of.
 * It holds nothing itself. A network sees only what the other one keeps itself and not what that sees in a third, or two that
 * point at each other would count their own things again.
 */
public final class StorageInterface extends MachineEntity implements Faces.Accesses {
    /** One side takes the cable of the network behind it, and the others take plates. */
    public static final class InterfaceBlock extends MachineBlock {
        /** The side with the cable. */
        public static final EnumProperty<Direction> CABLE = BlockStateProperties.FACING;

        InterfaceBlock(Properties properties, java.util.function.Supplier<? extends BlockEntityType<?>> type) { super(properties, type, false, null); }
        @Override protected EnumProperty<Direction> facing() { return CABLE; }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(CABLE, c.getNearestLookingDirection().getOpposite()); }
        @Override public VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) { return Shapes.block(); }
    }

    /** A pipe that goes through every slot of a chest of ten thousand kinds would hold up the tick. */
    private static final int OFFERED = 512;

    private final NetDevice device = new NetDevice(this, 0) {
        @Override public String kind() { return "block.siliconics.storage_interface"; }
    };
    private final Faces.Access items = new Open(false, false), fluids = new Open(true, false);

    public StorageInterface(BlockPos pos, BlockState state) { super(Automation.STORAGE_INTERFACE_ENTITY.get(), pos, state); }

    private Direction cable() { return getBlockState().getValue(InterfaceBlock.CABLE); }
    @Override public NetDevice device() { return device; }
    @Override public @Nullable NetDevice deviceAt(Direction side, double y) { return side == cable() ? device : null; }
    @Override public boolean wantsPlate(Direction side) { return side != cable(); }
    @Override public Faces.@Nullable Access accessAt(@Nullable Direction side, boolean fluid) { return side == null || side == cable() ? null : fluid ? fluids : items; }

    // ------------------------------------------------------------------ the network behind it
    /**
     * The network that its cable leads to, or null if what is asked is not allowed there. Whoever placed this block needs the
     * right, and so does whoever placed the plate that asks. A plate of that same network would move things to where they are.
     */
    @Nullable Network open(@Nullable PortPlate by, Right... rights) {
        Network n = isRemoved() || level == null || level.isClientSide() ? null : device.network();
        if (n == null || by != null && by.device().network() == n) return null;
        for (Right r : rights) if (!n.networks.ownerAllows(device, r) || by != null && !n.networks.allows(by.cable.owner(), device.id(), r)) return null;
        return n;
    }
    /** The same network whatever the rights, to tell two ways into it from ways into two. */
    @Nullable Network network() { return isRemoved() ? null : device.network(); }

    static boolean suits(ResKey key, boolean fluid) { return key.kind() == ResKey.Kind.ITEM != fluid && !RecipeFiles.is(key); }
    /** All at once, as with a chest: the card or the pipe that asks has a speed of its own. */
    long put(Network n, ResKey key, long amount, boolean commit) {
        return amount <= 0 ? 0 : n.atOnce(() -> n.insert(device, NetGraph.ANY, 0, key, amount, commit, true));
    }
    long take(Network n, ResKey key, long amount, boolean commit) {
        return amount <= 0 ? 0 : n.atOnce(() -> n.extract(device, NetGraph.ANY, 0, key, amount, commit, true));
    }
    static void each(Network n, boolean fluid, BiConsumer<ResKey, Long> seen) {
        n.index().each((key, all) -> {
            long own = suits(key, fluid) ? n.ownCount(key) : 0;
            if (own > 0) seen.accept(key, own);
        });
    }
    /** What neither side has room for any more. */
    void drop(ResKey key, long amount) {
        ItemStack one = key.kind() == ResKey.Kind.ITEM ? Keys.in(level.registryAccess()).stack(key, 1) : ItemStack.EMPTY;
        if (one.isEmpty()) Siliconics.LOG.error("Lost {} of {}: there was no room for it behind the storage interface at {}", amount, key, getBlockPos());
        else for (long left = amount; left > 0; left -= one.getMaxStackSize()) Block.popResource(level, getBlockPos().relative(cable().getOpposite()), one.copyWithCount((int) Math.min(left, one.getMaxStackSize())));
    }

    // ------------------------------------------------------------------ for pipes and the networks of other mods
    /** @param all every kind there is, for a block that wants to know them all */
    private final class Open implements Faces.Access {
        private final boolean fluid, all;
        private final ResourcePort port;

        Open(boolean fluid, boolean all) {
            this.fluid = fluid;
            this.all = all;
            port = new InterfacePort(StorageInterface.this, fluid);
        }

        private Map<ResKey, Long> held(Network n, boolean in) { return CardRun.held(n).of(in); }

        @Override public List<ResKey> offered() {
            Network n = open(null, Right.TAKE);
            return n == null ? List.of() : n.kinds().stream().filter(key -> suits(key, fluid) && n.ownCount(key) > 0).limit(all ? Long.MAX_VALUE : OFFERED).toList();
        }
        @Override public long stored(ResKey key) {
            Network n = open(null, Right.TAKE);
            return n == null || !suits(key, fluid) ? 0 : Math.max(0, n.ownCount(key) - held(n, false).getOrDefault(key, 0L));
        }
        @Override public long can(ResKey key, long amount, boolean in) {
            Network n = open(null, in ? Right.INSERT : Right.TAKE);
            if (n == null || amount <= 0 || !suits(key, fluid)) return 0;
            long promised = held(n, in).getOrDefault(key, 0L);
            return Maths.clamp((in ? put(n, key, promised + amount, false) : take(n, key, promised + amount, false)) - promised, 0, amount);
        }
        @Override public void hold(ResKey key, long amount, boolean in) {
            if ((Object) network() instanceof Network n) CardRun.hold(n, key, amount, in);
        }
        @Override public void move(ResKey key, long amount, boolean in) {
            hold(key, -amount, in);
            Network n = network();
            long done = n == null ? 0 : in ? put(n, key, amount, true) : take(n, key, amount, true);
            // The pipe has already let go of it.
            if (in && done < amount) drop(key, amount - done);
        }
        @Override public Faces.Access own() { return all ? this : new Open(fluid, true); }
        @Override public Faces.Access whole() { return own(); }
        @Override public void each(BiConsumer<ResKey, Long> seen) {
            Network n = open(null, Right.TAKE);
            if (n == null) return;
            Map<ResKey, Long> promised = held(n, false);
            StorageInterface.each(n, fluid, (key, own) -> {
                long left = own - promised.getOrDefault(key, 0L);
                if (left > 0) seen.accept(key, left);
            });
        }
        @Override public @Nullable Object state() {
            Network n = open(null, Right.TAKE);
            return n == null ? List.of() : held(n, false).isEmpty() ? List.of(n, n.index().revision()) : null;
        }
        @Override public boolean asking() { return (Object) network() instanceof Network n && ForeignPort.asks(n); }
        @Override public ResourcePort port() { return port; }
    }
}

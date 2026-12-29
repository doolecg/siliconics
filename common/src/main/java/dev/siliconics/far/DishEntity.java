package dev.siliconics.far;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.net.Role;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DoubleBlockHalf;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The lower block of a dish antenna. */
public final class DishEntity extends MachineEntity implements MenuProvider, Audible {
    private final Dish dish = new Dish(this);

    /** For the game, which makes one this way when it reads a chunk. */
    public DishEntity() { this(BlockPos.ORIGIN, null); }
    public DishEntity(BlockPos pos, @Nullable IBlockState state) { super(Far.dishEntity.get(), pos, state); }

    /** Whether it has power and a card but no other dish answers. */
    private boolean seeking;

    @Override public void hum(Audible.Voices out) {
        if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.ANTENNA_LOOP, Sounds.AS_MADE);
        else if (seeking) out.add(Sounds.RADIO_LOOP, Sounds.AS_MADE);
    }
    @Override protected void saveLook(ValueOutput out) { out.putBoolean("seeking", seeking); }
    @Override protected void loadLook(ValueInput in) { seeking = in.getBooleanOr("seeking", false); }

    /** The cabinet on the foot is where wires from the sides go in, and it ends below the top row of a bundle. */
    @Override public boolean takesPlug(EnumFacing side, double[] point) { return side.getAxis() == EnumFacing.Axis.Y || point[1] <= DishBlock.CABINET_TOP - 1.5; }

    public Dish dish() { return dish; }
    @Override protected NetDevice device() { return dish; }
    @Override protected void breaking(WorldServer level) { Dishes.broken(dish); }

    @Override public Component title() { return dish.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new DishMenu(id, inventory, dish); }

    /** One end of a radio link. */
    public static final class Dish extends NetDevice {
        public static final String KIND = "siliconics.device.dish";

        /** What the screen says about the link. */
        public enum Status { NOT_WIRED, NO_CARD, NO_POWER, NO_SPARE_CARD, UNPAIRED, PARTNER_AWAY, PARTNER_NOT_READY, OUT_OF_RANGE, LINKED;
            boolean seeks() { return this == UNPAIRED || this == PARTNER_AWAY || this == PARTNER_NOT_READY || this == OUT_OF_RANGE; }
        }

        private final DishEntity entity;
        Status status = Status.NOT_WIRED;
        long mbps;
        boolean limited;

        private Dish(DishEntity entity) { super(entity, 0); this.entity = entity; }

        public Status status() { return status; }
        /** Speed of the radio link in Mb per second, or 0. */
        public long mbps() { return mbps; }
        /** True if the relay computer will unload because its owner has too many loaded already. */
        public boolean limited() { return limited; }

        @Override public String kind() { return KIND; }
        // A switch passes traffic on, which a relay has to do.
        @Override public Role role() { return Role.SWITCH; }
        @Override public void attached() { Relays.add(this); }
        @Override public boolean open(EntityPlayerMP player) { return entity.open(player); }

        /** Where the antenna points now, in sixteenths of a turn from north. */
        int turn() {
            IBlockState s = entity.getBlockState();
            return s.getBlock() instanceof DishBlock ? s.getValue(DishBlock.TURN) : 0;
        }

        /** Points the antenna and shows whether the link works. The upper half looks where the lower one says. */
        void show(int turn) {
            IBlockState s = entity.getBlockState(), above = level().getBlockState(pos().up());
            if (s.getBlock() instanceof DishBlock) {
                boolean linked = status == Status.LINKED, whole = above.getBlock() == s.getBlock() && above.getValue(DishBlock.HALF) == DoubleBlockHalf.UPPER;
                if (whole && s.getValue(DishBlock.TURN) != turn && !entity.muted()) Sounds.play(level(), pos().up(), Sounds.DISH);
                entity.become(s.withProperty(MachineBlock.LIT, linked).withProperty(DishBlock.TURN, turn), 2);
                if (whole && above.getValue(MachineBlock.LIT) != linked) level().setBlockState(pos().up(), above.withProperty(MachineBlock.LIT, linked), 2);
            }
            if (entity.seeking == status.seeks()) return;
            entity.seeking = status.seeks();
            entity.sync();
        }
    }
}

package dev.siliconics.far;

import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.net.Role;
import dev.siliconics.network.NetDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The lower block of a dish antenna. */
public final class DishEntity extends MachineEntity implements MenuProvider, Audible {
    private final Dish dish = new Dish(this);

    public DishEntity(BlockPos pos, BlockState state) { super(Far.dishEntity.get(), pos, state); }

    /** Whether it has power and a card but no other dish answers. */
    private boolean seeking;

    @Override public void hum(Audible.Voices out) {
        if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.ANTENNA_LOOP, Sounds.AS_MADE);
        else if (seeking) out.add(Sounds.RADIO_LOOP, Sounds.AS_MADE);
    }
    @Override protected void saveLook(ValueOutput out) { out.putBoolean("seeking", seeking); }
    @Override protected void loadLook(ValueInput in) { seeking = in.getBooleanOr("seeking", false); }

    /** The cabinet on the foot is where wires from the sides go in, and it ends below the top row of a bundle. */
    @Override public boolean takesPlug(Direction side, double[] point) { return side.getAxis() == Direction.Axis.Y || point[1] <= DishBlock.CABINET_TOP - 1.5; }

    public Dish dish() { return dish; }
    @Override protected NetDevice device() { return dish; }
    @Override protected void breaking(ServerLevel level) { Dishes.broken(dish); }

    @Override public Component getDisplayName() { return dish.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new DishMenu(id, inventory, dish); }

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
        @Override public boolean open(ServerPlayer player) { return entity.open(player); }

        /** Where the antenna points now, in sixteenths of a turn from north. */
        int turn() {
            BlockState s = level().getBlockState(pos());
            return s.getBlock() instanceof DishBlock ? s.getValue(DishBlock.TURN) : 0;
        }

        /** Points the antenna and shows whether the link works. */
        void show(int turn) {
            BlockPos at = pos();
            if (!level().isLoaded(at)) return;
            for (BlockPos half : new BlockPos[] {at, at.above()}) {
                BlockState s = level().getBlockState(half);
                if (!(s.getBlock() instanceof DishBlock) || s.getValue(DishBlock.HALF) != (half == at ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)) continue;
                BlockState next = s.setValue(MachineBlock.LIT, status == Status.LINKED).setValue(DishBlock.TURN, turn);
                if (half != at && s.getValue(DishBlock.TURN) != turn && !entity.muted()) Sounds.play(level(), half, Sounds.DISH);
                if (next != s) level().setBlock(half, next, 2);
            }
            if (entity.seeking == status.seeks()) return;
            entity.seeking = status.seeks();
            entity.sync();
        }
    }
}

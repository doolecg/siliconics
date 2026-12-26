package dev.siliconics.making;

import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Burns furnace fuel. A piece burns for as long as in a furnace, but waits while the buffer is full, so nothing is wasted. */
public final class Generator extends PoweredMachine implements Audible {
    public static final int FUEL = 0;

    private final EnergyPort outlet = energy.outlet();
    private final Platform.Neighbour[] around = new Platform.Neighbour[6];
    /** FE still to come from the burning piece, and all it gives. */
    private long left, whole;

    private final NetDevice device = new NetDevice(this, 0) {
        @Override public String kind() { return "block.siliconics.generator"; }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public EnergyPort source() { return outlet; }
    };

    public Generator(BlockPos pos, BlockState state) { super(Making.GENERATOR.entity().get(), pos, state, 1, Making.GENERATOR_BUFFER.get()); }

    @Override protected NetDevice device() { return device; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return outlet; }

    @Override public void hum(Audible.Voices out) {
        if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.GENERATOR_LOOP, 1);
    }

    static boolean isFuel(ItemStack stack) { return stack.has(DataComponents.COOKING_FUEL); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return isFuel(stack); }
    /** Only what is left over, such as an empty bucket. */
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return !isFuel(stack); }

    @Override public void serverTick(ServerLevel level) {
        if (left <= 0 && energy.stored() < energy.capacity()) light(level);
        long made = energy.insert(Math.min(left, Making.GENERATOR_OUTPUT.get()), true);
        left -= made;
        MachineBlock.lit(this, made > 0);
        if (energy.stored() > 0) push(level);
    }

    private void light(ServerLevel level) {
        ItemStack fuel = getItem(FUEL);
        var component = fuel.get(DataComponents.COOKING_FUEL);
        if (component == null) return;
        LootContext context = new LootContext.Builder(new LootParams.Builder(level)
                .withParameter(LootContextParams.BLOCK_STATE, getBlockState())
                .withParameter(LootContextParams.BLOCK_ENTITY, this)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(getBlockPos()))
                .withParameter(LootContextParams.CONTAINER, this)
                .create(LootContextParamSets.CONTAINER_PROCESS)).create(Optional.empty());
        int ticks = component.burnTime().get(context, 0);
        if (ticks <= 0) return;
        left = whole = (long) ticks * Making.GENERATOR_OUTPUT.get();
        ItemStackTemplate remainder = fuel.getItem().getCraftingRemainder();
        fuel.shrink(1);
        if (remainder != null) {
            if (fuel.isEmpty()) setItem(FUEL, remainder.create());
            else Containers.dropItemStack(level, getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ(), remainder.create());
        }
        setChanged();
    }

    private void push(ServerLevel level) {
        for (Direction d : Direction.values()) {
            int i = d.ordinal();
            if (around[i] == null) around[i] = Platform.GET.neighbour(level, getBlockPos().relative(d), d.getOpposite());
            EnergyPort to = around[i].energy();
            if (to != null) EnergyPort.move(energy, to, energy.stored());
        }
    }

    /** 0 to 1: how much of the burning piece is left. */
    public double flame() { return whole <= 0 ? 0 : (double) left / whole; }

    @Override protected void save(ValueOutput out) {
        super.save(out);
        out.putLong("left", left);
        out.putLong("whole", whole);
    }
    @Override protected void load(ValueInput in) {
        super.load(in);
        left = in.getLongOr("left", 0);
        whole = in.getLongOr("whole", 0);
    }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new GeneratorMenu(id, inventory, this); }
}

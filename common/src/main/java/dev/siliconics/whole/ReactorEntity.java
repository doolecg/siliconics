package dev.siliconics.whole;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.Slots;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.energy.Flow;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Warning;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.quantum.QuantumPort;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.util.Prediction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Turns a cell into energy. It only makes what is drawn from it, so a cell lasts longer the less is used, and it can do no harm. */
public final class ReactorEntity extends CoreEntity implements Slots, WorldlyContainer {
    public static final int CELL = 0, SPENT = 1;
    private static final int[] BOTH = {CELL, SPENT};
    /** Ticks of full output that it keeps ready. */
    private static final int READY = 20;

    public enum Status {
        RUNNING, IDLE, LOW, NO_CELL, FULL;
        public Component text() { return Text.of("reactor.status." + name().toLowerCase(Locale.ROOT)); }
    }

    private final NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    private final Buffer energy = new Buffer(Wholes.REACTOR_FE.get() * READY, this::setChanged);
    private final Flow flow = new Flow();
    private final Platform.Neighbour[] around = new Platform.Neighbour[6];
    private @Nullable BlockPos beside;
    /** The load step of its hum, which clients are told. */
    private int hum;

    /** Others may only draw from it. */
    private final EnergyPort outlet = new EnergyPort() {
        @Override public long stored() { return whole() ? energy.stored() : 0; }
        @Override public long capacity() { return energy.capacity(); }
        @Override public long insert(long amount, boolean commit) { return 0; }
        @Override public long extract(long amount, boolean commit) {
            if (!whole()) return 0;
            long n = energy.extract(amount, commit);
            if (commit) flow.out(n);
            return n;
        }
        @Override public Runnable undo() { return energy.undo(); }
    };
    private final NetDevice device = new Core() {
        @Override public @Nullable EnergyPort source() { return whole() ? outlet : null; }
        @Override public List<Warning> warnings() {
            Status s = status();
            return !whole() || s == Status.RUNNING || s == Status.IDLE ? List.of() : List.of(new Warning(s != Status.LOW, s.text()));
        }
    };

    ReactorEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public NetDevice device() { return device; }
    public EnergyPort outlet() { return outlet; }
    public Buffer energy() { return energy; }
    /** FE a tick that were drawn over the last second. */
    long out() { return flow.rates(level.getGameTime())[1]; }

    public Status status() {
        ItemStack cell = getItem(CELL);
        if (cell.isEmpty()) return Status.NO_CELL;
        if (CellItem.left(cell) == 0) return Status.FULL;
        return CellItem.share(cell) <= CellItem.LOW ? Status.LOW : out() > 0 ? Status.RUNNING : Status.IDLE;
    }
    @Override protected Component state() {
        ItemStack cell = getItem(CELL);
        return cell.isEmpty() ? Status.NO_CELL.text() : Text.of("reactor.overlay", Text.count(out()), Text.percent(CellItem.share(cell)));
    }

    @Override protected void work(ServerLevel level) {
        ItemStack cell = getItem(CELL);
        long left = CellItem.left(cell);
        if (whole() && left > 0) {
            long made = energy.insert(Math.min(left, Wholes.REACTOR_FE.get()), true);
            if (made > 0) CellItem.use(cell, made);
            left -= made;
        }
        if (!cell.isEmpty() && left == 0) burnt();
        glow(level, left == 0 ? getItem(CELL).isEmpty() ? Glow.OFF : Glow.FAULT : CellItem.share(cell) <= CellItem.LOW ? Glow.LOW : Glow.ON);
        if (energy.stored() > 0) push(level);
        if (level.getGameTime() % 20 != 0) return;
        int step = Hums.step(hum, (double) out() / Wholes.REACTOR_FE.get());
        if (step == hum) return;
        hum = step;
        sync();
    }

    /** What is left of a cell goes to the second slot. While that is full it stays where it is. */
    private void burnt() {
        ItemStack spent = getItem(SPENT);
        if (spent.isEmpty()) setItem(SPENT, new ItemStack(Wholes.SPENT_CELL.get()));
        else if (spent.is(Wholes.SPENT_CELL.get()) && spent.getCount() < spent.getMaxStackSize()) spent.grow(1);
        else return;
        setItem(CELL, ItemStack.EMPTY);
        Sounds.play(level, getBlockPos(), Sounds.ALERT);
    }

    /** Fills what touches the port, for cables that wait to be given energy. */
    private void push(ServerLevel level) {
        QuantumPort port = plug();
        if (port == null) return;
        if (!port.getBlockPos().equals(beside)) {
            beside = port.getBlockPos();
            for (Direction d : Direction.values()) around[d.ordinal()] = Platform.GET.neighbour(level, beside.relative(d), d.getOpposite());
        }
        for (Platform.Neighbour n : around) {
            EnergyPort to = n.energy();
            if (to != null) EnergyPort.move(outlet, to, energy.stored());
        }
    }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.REACTOR_LOOP, Hums.load(hum)); }
    @Override protected Voice voice() { return new Voice(Sounds.REACTOR_START, Sounds.REACTOR_STOP); }
    @Override protected void saveLook(ValueOutput out) { out.putInt("hum", hum); }
    @Override protected void loadLook(ValueInput in) { hum = in.getIntOr("hum", 0); }

    // ------------------------------------------------------------------ its two slots
    /** A click with a cell puts it in and gives back the one that was there. */
    @Override protected boolean take(ServerPlayer player, ItemStack held) {
        if (!whole() || !(held.getItem() instanceof CellItem) || CellItem.left(held) == 0 || !allows(player, Right.MANAGE)) return false;
        ItemStack old = getItem(CELL);
        setItem(CELL, held.split(1));
        if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old, Prediction.SERVER_ONLY);
        Sounds.tell(player, Sounds.SEAT);
        return true;
    }

    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot == CELL && CellItem.left(stack) > 0; }
    @Override public int[] getSlotsForFace(Direction side) { return BOTH; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) { return canPlaceItem(slot, stack); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return slot == SPENT; }

    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, this); }
    @Override protected void save(ValueOutput out) {
        super.save(out);
        energy.save(out);
        ContainerHelper.saveAllItems(out, items);
    }
    @Override protected void load(ValueInput in) {
        super.load(in);
        energy.load(in);
        items.clear();
        ContainerHelper.loadAllItems(in, items);
    }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new ReactorMenu(id, inventory, this); }
}

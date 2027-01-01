package dev.siliconics.automation;

import dev.siliconics.mc.SlotList;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** Copies the recipes of up to nine sticks to the drives of its network. The sticks stay in it, with what is on them. */
public final class MemoryReader extends MachineEntity implements MenuProvider, Audible {
    public static final int STICKS = 9;
    /** Ticks the reading bar stays lit after an installation, and between two looks at whether a recipe is still on the drives. */
    private static final int READING = 30, LOOK_EVERY = 40;

    /** What the light beside a stick says. */
    public enum Slot { EMPTY, NEW, INSTALLED, NO_ROOM }

    private final SimpleContainer sticks = new SimpleContainer(STICKS) {
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return RecipeStick.read(stack) != null; }
        @Override public void setChanged() { super.setChanged(); device.wake(1); MemoryReader.this.setChanged(); }
    };
    private final Slot[] shown = new Slot[STICKS];
    /** The slots whose recipe found no room when it was last installed. */
    private int refused;
    private long read = Long.MIN_VALUE / 2;
    private final Device device = new Device();

    public MemoryReader(BlockPos pos, BlockState state) {
        super(Automation.MEMORY_READER.entity().get(), pos, state);
        java.util.Arrays.fill(shown, Slot.EMPTY);
    }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.READER_LOOP, Sounds.AS_MADE); }

    public SimpleContainer sticks() { return sticks; }
    /** What the light of a slot shows, on either side of the game. */
    public Slot shown(int slot) { return shown[slot]; }

    private Slot look(@Nullable Network n, int slot) {
        Recipe r = RecipeStick.read(sticks.getItem(slot));
        if (r == null) return Slot.EMPTY;
        if (n != null && RecipeFiles.has(n, r)) return Slot.INSTALLED;
        return (refused & 1 << slot) != 0 ? Slot.NO_ROOM : Slot.NEW;
    }
    /** Brings the lights up to date and sends them to clients if one changed. */
    void look() {
        boolean changed = false;
        for (int i = 0; i < STICKS; i++) {
            Slot now = look(device.network(), i);
            changed |= now != shown[i];
            shown[i] = now;
        }
        if (changed) sync();
    }

    /** Installs every recipe that the drives do not have yet and returns how many of them went on. */
    public int install() {
        Network n = device.network();
        if (n == null) return 0;
        int done = 0;
        refused = 0;
        for (int i = 0; i < STICKS; i++) {
            ItemStack stick = sticks.getItem(i);
            Recipe r = RecipeStick.read(stick);
            if (r == null || RecipeFiles.has(n, r)) continue;
            if (RecipeFiles.install(n, level.registryAccess(), stick)) done++;
            else refused |= 1 << i;
        }
        if (done > 0) {
            read = n.now();
            MachineBlock.lit(this, true);
            device.wake(READING);
        }
        look();
        return done;
    }

    @Override public NetDevice device() { return device; }

    @Override protected void saveLook(ValueOutput out) {
        int all = 0;
        for (int i = 0; i < STICKS; i++) all |= shown[i].ordinal() << 2 * i;
        out.putInt("lights", all);
    }
    @Override protected void loadLook(ValueInput in) {
        int all = in.getIntOr("lights", 0);
        for (int i = 0; i < STICKS; i++) shown[i] = Slot.values()[all >> 2 * i & 3];
    }
    @Override protected void save(ValueOutput out) { ContainerHelper.saveAllItems(out.tag(), SlotList.items(sticks), true); }
    @Override protected void load(ValueInput in) {
        SlotList.items(sticks).clear();
        ContainerHelper.loadAllItems(in.tag(), SlotList.items(sticks));
    }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, sticks); }

    @Override public Component getDisplayName() { return device.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new MemoryReaderMenu(id, inventory, this); }

    private final class Device extends NetDevice {
        Device() { super(MemoryReader.this, 0); }

        @Override public String kind() { return "block." + Siliconics.ID + ".memory_reader"; }
        @Override public void joined(Network network) { wake(1); }
        @Override public int work(Network network, long now) {
            boolean reading = now >= read && now - read < READING;
            if (!reading) MachineBlock.lit(MemoryReader.this, false);
            look();
            return reading ? READING : sticks.isEmpty() ? SLEEP : LOOK_EVERY;
        }
        @Override public boolean open(ServerPlayer player) { return MemoryReader.this.open(player); }
    }
}

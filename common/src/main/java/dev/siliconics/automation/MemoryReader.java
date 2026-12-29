package dev.siliconics.automation;

import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Copies the recipes of up to nine sticks to the drives of its network. The sticks stay in it, with what is on them. */
public final class MemoryReader extends MachineEntity implements MenuProvider, Audible {
    public static final int STICKS = 9;
    /** Ticks the reading bar stays lit after an installation, and between two looks at whether a recipe is still on the drives. */
    private static final int READING = 30, LOOK_EVERY = 40;

    /** What the light beside a stick says. */
    public enum Slot { EMPTY, NEW, INSTALLED, NO_ROOM }

    private final SimpleContainer sticks = new SimpleContainer(STICKS) {
        @Override public int getInventoryStackLimit() { return 1; }
        @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return RecipeStick.read(stack) != null; }
        @Override public void markDirty() { super.markDirty(); device.wake(1); MemoryReader.this.markDirty(); }
    };
    private final Slot[] shown = new Slot[STICKS];
    /** The slots whose recipe found no room when it was last installed. */
    private int refused;
    private long read = Long.MIN_VALUE / 2;
    private final Device device = new Device();

    /** For the game, which makes one this way when it reads a chunk. */
    public MemoryReader() { this(BlockPos.ORIGIN, null); }
    public MemoryReader(BlockPos pos, @Nullable IBlockState state) {
        super(Automation.MEMORY_READER.entity().get(), pos, state);
        java.util.Arrays.fill(shown, Slot.EMPTY);
    }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.READER_LOOP, Sounds.AS_MADE); }

    public SimpleContainer sticks() { return sticks; }
    /** What the light of a slot shows, on either side of the game. */
    public Slot shown(int slot) { return shown[slot]; }

    private Slot look(@Nullable Network n, int slot) {
        Recipe r = RecipeStick.read(sticks.getStackInSlot(slot));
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
            ItemStack stick = sticks.getStackInSlot(i);
            Recipe r = RecipeStick.read(stick);
            if (r == null || RecipeFiles.has(n, r)) continue;
            if (RecipeFiles.install(n, Levels.registryAccess(world), stick)) done++;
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
    @Override protected void save(ValueOutput out) { ContainerHelper.saveAllItems(out.tag(), sticks.getItems(), true, out.registries()); }
    @Override protected void load(ValueInput in) {
        sticks.getItems().clear();
        ContainerHelper.loadAllItems(in.tag(), sticks.getItems(), in.registries());
    }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, sticks); }

    @Override public Component title() { return device.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new MemoryReaderMenu(id, inventory, this); }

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
        @Override public boolean open(EntityPlayerMP player) { return MemoryReader.this.open(player); }
    }
}

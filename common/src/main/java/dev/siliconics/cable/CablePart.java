package dev.siliconics.cable;

import dev.siliconics.block.ModelBox;
import dev.siliconics.core.Side;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** Something on one side of a cable block. It exists on both sides of the game, but its device only matters on the server. */
public abstract class CablePart {
    public final CableEntity cable;
    public final Side side;
    public final PartKind kind;

    protected CablePart(CableEntity cable, Side side, PartKind kind) { this.cable = cable; this.side = side; this.kind = kind; }

    /** Must use {@code side.ordinal()} as its slot. */
    public abstract NetDevice device();
    /** The look, drawn as if the part were on the north side. */
    public abstract List<ModelBox> boxes();
    /** The space that cables have to keep clear of, drawn as {@link #boxes} is. The first box sets how deep a plug goes. */
    protected List<ModelBox> room() { return boxes(); }

    /** A click with or without an item. Runs on the server. Return false to let the item act. */
    public boolean use(ServerPlayer player, ItemStack held, BlockHitResult hit) { return false; }
    /** A left click, before any breaking. Runs on the server. Return true if the part used it. */
    public boolean hit(ServerPlayer player) { return false; }
    /** Whether {@link #use} would do something, for the client to swing the hand. */
    public boolean wants(Player player, ItemStack held) { return false; }
    /** What drops when the part is taken off. {@code careful} is true for the crimper, which keeps settings on the item. */
    public List<ItemStack> drops(boolean careful) { return List.of(new ItemStack(kind.item().get())); }
    /** Takes out what the part holds for the player. It drops whenever the part goes, in creative mode too. {@link #drops} includes it. */
    public List<ItemStack> contents() { return List.of(); }
    /** Puts the settings kept on an item back. */
    public void restore(ItemStack from) {}
    /** True if this player may take the part off without the right to rewire. */
    public boolean removableBy(ServerPlayer player) { return false; }
    /** True if the part was made by a cable and may go again when the last cable is taken out. */
    public boolean temporary() { return false; }

    /** The block was turned round, and this part was made anew on its new side. */
    protected void turned(UnaryOperator<Direction> turn) {}
    public void neighbourChanged() {}
    /** Redstone given to the block this part touches, 0 to 15. */
    public int signal() { return 0; }
    /** Where the block it lies on may put things, or null. */
    public Faces.@Nullable Intake intake() { return null; }
    /** Storage that other mods may reach through this part, for items or fluids. */
    public Faces.@Nullable Access access(boolean fluid) { return null; }
    /** Energy that the block this part touches may push in or pull out. */
    public @Nullable EnergyPort energy() { return null; }

    /** Values a client needs to draw the part. They are also saved. */
    public void saveLook(ValueOutput out) {}
    public void loadLook(ValueInput in) {}
    public void save(ValueOutput out) {}
    public void load(ValueInput in) {}

    public final Direction direction() { return Direction.values()[side.ordinal()]; }
    /** The block this part touches. */
    public final BlockPos target() { return cable.getBlockPos().relative(direction()); }
    /** Saves, and sends the look to players. */
    public final void sync() { cable.lookChanged(); }
}

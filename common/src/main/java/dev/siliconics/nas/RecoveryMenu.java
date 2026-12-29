package dev.siliconics.nas;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The recovery bench: what goes in, what it costs, and how far the work is. */
public final class RecoveryMenu extends SyncedMenu {
    private static final int[][] AT = {{21, 31}, {57, 53}, {77, 53}, {97, 53}, {147, 31}};
    public static final int WIDTH = 186, STATUS_Y = 71 + Layout.GAP, PLAYER_Y = Layout.playerY(STATUS_Y + Layout.STATUS);

    private final IInventory bench;
    private final @Nullable RecoveryBenchEntity entity;
    public RecoveryBenchEntity.Idle idle = RecoveryBenchEntity.Idle.EMPTY;
    public double progress;
    /** What the item in the input needs, one line each. */
    public List<Component> needs = List.of();

    public RecoveryMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(RecoveryBenchEntity.SLOTS), null);
        extra.readBlockPos();
    }
    RecoveryMenu(int id, InventoryPlayer inventory, RecoveryBenchEntity bench) { this(id, inventory, bench, bench); }

    private RecoveryMenu(int id, InventoryPlayer inventory, IInventory bench, @Nullable RecoveryBenchEntity entity) {
        super(NasFeature.BENCH_MENU.get(), id, inventory);
        this.bench = bench;
        this.entity = entity;
        for (int i = 0; i < RecoveryBenchEntity.SLOTS; i++) {
            boolean output = i == RecoveryBenchEntity.OUTPUT;
            addSlotToContainer(new Slot(bench, i, AT[i][0] + 1, AT[i][1] + 1) {
                @Override public boolean isItemValid(ItemStack stack) { return !output && mayChange(); }
                @Override public boolean canTakeStack(EntityPlayer who) { return mayChange(); }
            });
        }
        upgradeSlots(entity, WIDTH, true);
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean mayChange() { return entity == null || player instanceof EntityPlayerMP p && entity.allows(p, Right.MANAGE); }
    @Override public boolean canInteractWith(EntityPlayer player) { return bench.isUsableByPlayer(player); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        RecoveryRecipe recipe = entity.recipe((WorldServer) entity.getWorld());
        List<Component> lines = new ArrayList<>();
        if (recipe != null) {
            for (RecoveryRecipe.Material m : recipe.materials()) {
                java.util.Arrays.stream(m.item().getMatchingStacks()).findFirst().ifPresent(stack -> lines.add(Component.literal(m.count() + " x ").append(Stacks.getHoverName(stack))));
            }
        }
        buf.writeEnum(entity.idle());
        buf.writeDouble(Math.round(entity.progress() * 100) / 100.0);
        buf.writeVarInt(lines.size());
        for (Component line : lines) ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, line);
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        idle = buf.readEnum(RecoveryBenchEntity.Idle.class);
        progress = buf.readDouble();
        List<Component> lines = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) lines.add(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf));
        needs = lines;
    }
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}

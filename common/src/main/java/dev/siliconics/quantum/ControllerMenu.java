package dev.siliconics.quantum;

import dev.siliconics.core.clean.Reason;
import dev.siliconics.core.clean.RoomCheck;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** One gauge and one line about what is wrong. */
public final class ControllerMenu extends SyncedMenu {
    public static final int OUTLINE = 0;

    private final @Nullable CleanController controller;

    public int cleanliness, required, unsuited;
    public boolean powered, checked;
    /** The first thing wrong with the room, or null. */
    public @Nullable Reason fault;
    public BlockPos at = BlockPos.ZERO;

    public ControllerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (CleanController) null);
        extra.readBlockPos();
    }
    ControllerMenu(int id, Inventory inventory, @Nullable CleanController controller) {
        super(Quantum.CONTROLLER_MENU.get(), id, inventory);
        this.controller = controller;
    }

    @Override public boolean stillValid(Player player) {
        return controller == null || !controller.isRemoved() && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(controller.getBlockPos())) <= 64;
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(controller.cleanliness());
        buf.writeVarInt((int) Math.ceil(Quantum.REQUIRED.get()));
        buf.writeBoolean(controller.powered());
        buf.writeBoolean(controller.check() != null);
        buf.writeVarInt(controller.getLevel() instanceof ServerLevel level ? controller.unsuited(level) : 0);
        if (controller.check() instanceof RoomCheck.Fault f) {
            buf.writeVarInt(f.reason().ordinal() + 1);
            buf.writeBlockPos(new BlockPos(f.at().x(), f.at().y(), f.at().z()));
        } else {
            buf.writeVarInt(0);
        }
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        cleanliness = buf.readVarInt();
        required = buf.readVarInt();
        powered = buf.readBoolean();
        checked = buf.readBoolean();
        unsuited = buf.readVarInt();
        int reason = buf.readVarInt();
        fault = reason == 0 ? null : Reason.values()[reason - 1];
        if (fault != null) at = buf.readBlockPos();
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action == OUTLINE && controller != null && controller.allows(player, Right.VIEW)) controller.outline(player);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}

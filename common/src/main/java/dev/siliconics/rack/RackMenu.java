package dev.siliconics.rack;

import dev.siliconics.Packets;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.menu.SyncedMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The front of a rack: what is in each place. A click on a unit opens its own screen. */
public final class RackMenu extends SyncedMenu {
    public static final int OPEN = 0;

    public record View(UnitType type, int at, String name, int light, int bars) {}

    public List<View> units = List.of();
    private final @Nullable RackEntity rack;

    public RackMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (RackEntity) null);
        extra.readBlockPos();
    }
    public RackMenu(int id, InventoryPlayer inventory, @Nullable RackEntity rack) {
        super(Rack.MENU.get(), id, inventory);
        this.rack = rack;
    }

    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) { return ItemStack.EMPTY; }

    @Override public boolean canInteractWith(EntityPlayer player) {
        return rack == null || Containers.stillValidBlockEntity(rack, player) && (!(player instanceof EntityPlayerMP p) || rack.allows(p, Right.VIEW));
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        List<RackLook> looks = rack.looks();
        buf.writeVarInt(looks.size());
        for (RackLook look : looks) {
            var f = rack.covering(look.at());
            buf.writeEnum(look.type());
            buf.writeVarInt(look.at());
            buf.writeUtf(f == null || f.device().customName().isEmpty() ? "" : f.device().customName());
            buf.writeVarInt(look.light());
            buf.writeVarInt(look.bars() + 1);
        }
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        List<View> out = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) out.add(new View(buf.readEnum(UnitType.class), buf.readVarInt(), buf.readUtf(), buf.readVarInt(), buf.readVarInt() - 1));
        units = out;
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        if (action == OPEN && rack != null) rack.openUnit(player, buf.readVarInt());
    }

    /** Server side: does what the screen asked, as if the client had. */
    public void perform(EntityPlayerMP player, int action, java.util.function.Consumer<RegistryFriendlyByteBuf> arguments) {
        action(player, action, Packets.unpack(Entities.registryAccess(player), Packets.pack(Entities.registryAccess(player), arguments)));
    }
}

package dev.siliconics.tank;

import dev.siliconics.core.ResKey;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.GraphCodecs;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** What a set of joined tanks holds. */
public final class TankMenu extends SyncedMenu {
    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<ResKey>> FLUID = ByteBufCodecs.optional(ByteBufCodecs.fromCodecWithRegistries(GraphCodecs.KEY));
    private final @Nullable TankEntity tank;

    public @Nullable ResKey fluid;
    public long stored, capacity;
    public int joined;

    public TankMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, (TankEntity) null);
        extra.readBlockPos();
    }
    TankMenu(int id, Inventory inventory, @Nullable TankEntity tank) {
        super(Tanks.MENU.get(), id, inventory);
        this.tank = tank;
    }

    @Override public boolean stillValid(Player player) { return tank == null || Container.stillValidBlockEntity(tank, player); }
    @Override protected void write(RegistryFriendlyByteBuf buf) {
        FLUID.encode(buf, Optional.ofNullable(tank.fluid()));
        buf.writeVarLong(tank.stored());
        buf.writeVarLong(tank.capacity());
        buf.writeVarInt(tank.joined());
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        fluid = FLUID.decode(buf).orElse(null);
        stored = buf.readVarLong(); capacity = buf.readVarLong();
        joined = buf.readVarInt();
    }
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}

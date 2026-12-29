package dev.siliconics.far;

import dev.siliconics.core.radio.Weather;
import dev.siliconics.core.security.Right;
import dev.siliconics.gear.Router;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Remote;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** The screen of a dish: its name, its partner or the dishes it could have. */
public final class DishMenu extends SyncedMenu {
    public static final int PAIR = 0, UNPAIR = 1, RENAME = 2, ASK = 3, TAKE_BACK = 4;
    /** The most dishes sent to the screen. The nearest come first. */
    private static final int LISTED = 100;

    /** A dish as the client shows it. */
    public record Row(long id, String name, BlockPos pos, int distance) {}

    /** The other dish of a message-only link. The screen is not told where it is or how far. */
    public record Stranger(String name, String owner, String address) {}
    private enum Partner { NONE, FULL, MESSAGES }

    private final DishEntity.@Nullable Dish dish;
    private List<Row> found = List.of();
    private int age;

    /** {@link #asked} is the address this dish has asked for a message-only link, or empty. */
    public String name = "", address = "", asked = "";
    public DishEntity.Dish.Status status = DishEntity.Dish.Status.UNPAIRED;
    public Weather weather = Weather.CLEAR;
    public long mbps;
    public boolean limited;
    public int relays;
    public @Nullable Row partner;
    public @Nullable Stranger stranger;
    public List<Row> choices = List.of();

    public DishMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        super(Far.DISH_MENU.get(), id, inventory);
        extra.readBlockPos();
        dish = null;
    }
    DishMenu(int id, InventoryPlayer inventory, DishEntity.Dish dish) {
        super(Far.DISH_MENU.get(), id, inventory);
        this.dish = dish;
    }

    @Override public boolean canInteractWith(EntityPlayer player) {
        return dish == null || Remote.stillValid(player, dish);
    }
    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) { return ItemStack.EMPTY; }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        Networks n = dish.networks();
        buf.writeUtf(dish.customName());
        buf.writeUtf(Router.address(dish.id()));
        buf.writeEnum(dish.status);
        buf.writeEnum(Relays.weather(dish));
        buf.writeVarLong(dish.mbps);
        buf.writeBoolean(dish.limited);
        buf.writeVarInt(Far.RELAYS.get());
        long id = Dishes.partner(n.server(), dish.id()), hidden = MessageLinks.partner(n.server(), dish.id());
        Networks.Entry other = n.entry(id != 0 ? id : hidden);
        buf.writeEnum(other == null ? Partner.NONE : id != 0 ? Partner.FULL : Partner.MESSAGES);
        if (other != null && id == 0) {
            buf.writeUtf(other.name());
            buf.writeUtf(MessageLinks.owner(n, hidden));
            buf.writeUtf(Router.address(hidden));
            return;
        }
        if (other != null) {
            row(buf, new Row(id, other.name(), other.pos().pos(), (int) Math.round(Math.sqrt(dish.pos().distanceSq(other.pos().pos())))));
            return;
        }
        buf.writeUtf(MessageLinks.asked(n.server(), dish.id()));
        // Looking for dishes walks every network, so once a second is enough.
        if (age++ % 5 == 0) {
            found = Dishes.choices((EntityPlayerMP) player, dish).stream().limit(LISTED)
                    .map(c -> new Row(c.id(), c.name(), c.pos().pos(), c.distance())).toList();
        }
        buf.writeVarInt(found.size());
        found.forEach(r -> row(buf, r));
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        name = buf.readUtf();
        address = buf.readUtf();
        status = buf.readEnum(DishEntity.Dish.Status.class);
        weather = buf.readEnum(Weather.class);
        mbps = buf.readVarLong();
        limited = buf.readBoolean();
        relays = buf.readVarInt();
        Partner kind = buf.readEnum(Partner.class);
        partner = kind == Partner.FULL ? row(buf) : null;
        stranger = kind == Partner.MESSAGES ? new Stranger(buf.readUtf(), buf.readUtf(), buf.readUtf()) : null;
        asked = kind == Partner.NONE ? buf.readUtf() : "";
        if (kind != Partner.NONE) {
            choices = List.of();
            return;
        }
        List<Row> rows = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) rows.add(row(buf));
        choices = rows;
    }

    private static void row(RegistryFriendlyByteBuf buf, Row r) {
        buf.writeVarLong(r.id);
        buf.writeUtf(r.name);
        buf.writeBlockPos(r.pos);
        buf.writeVarInt(r.distance);
    }
    private static Row row(RegistryFriendlyByteBuf buf) { return new Row(buf.readVarLong(), buf.readUtf(), buf.readBlockPos(), buf.readVarInt()); }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        String problem = null;
        switch (action) {
            case PAIR -> problem = Dishes.pair(player, dish, buf.readVarLong());
            case UNPAIR -> problem = Dishes.unpair(player, dish);
            case ASK -> problem = MessageLinks.ask(player, dish, buf.readUtf(32));
            case TAKE_BACK -> {
                if (dish.networks().allows(player, dish.id(), Right.REWIRE)) MessageLinks.takeBack(dish.networks().server(), dish.id());
                else problem = "siliconics.refused.rewire";
            }
            case RENAME -> {
                if (dish.networks().allows(player, dish.id(), Right.MANAGE)) dish.rename(buf.readUtf(32));
                else problem = "siliconics.refused.manage";
            }
            default -> { return; }
        }
        if (problem != null) Players.displayClientMessage(player, Component.translatable(problem), true);
        age = 0;
        syncSoon();
    }
}

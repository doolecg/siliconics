package dev.siliconics.terminal;

import dev.siliconics.mc.SlotList;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A terminal on the network, with the cards and the crafting grid that belong to it. */
public final class TerminalDevice extends ScreenDevice implements TerminalAccess {
    private final TerminalKind screen;
    private final BooleanSupplier present;
    private final SimpleContainer cards = contents(CARDS), grid = contents(CRAFTING_SLOTS);
    private final Draft draft = new Draft(() -> host.setChanged());

    /** @param present false once the terminal has been taken off its block */
    TerminalDevice(BlockEntity host, int slot, TerminalKind screen, Consumer<Boolean> look, BooleanSupplier present) {
        super(host, slot, look);
        this.screen = screen;
        this.present = present;
    }

    private SimpleContainer contents(int size) {
        return new SimpleContainer(size) {
            @Override public void setChanged() {
                super.setChanged();
                host.setChanged();
            }
        };
    }

    @Override public TerminalKind screen() { return screen; }
    @Override public String kind() {
        return "siliconics.device." + switch (screen) { case PLAIN -> "terminal"; case CRAFTING -> "crafting_terminal"; case PATTERN -> "pattern_terminal"; };
    }
    @Override public @Nullable TerminalDevice device() { return this; }
    @Override public Container cards() { return cards; }
    @Override public @Nullable Container grid() { return screen == TerminalKind.PLAIN ? null : grid; }
    @Override public @Nullable Draft draft() { return screen == TerminalKind.PATTERN ? draft : null; }
    @Override public boolean stillValid(Player player) {
        return !host.isRemoved() && present.getAsBoolean() && Container.stillValidBlockEntity(host, player);
    }

    @Override public boolean open(ServerPlayer player) {
        return show(player, (id, inventory, who) -> new TerminalMenu(id, inventory, this), buf -> buf.writeEnum(screen));
    }

    /** Takes out everything, for dropping when the terminal goes. */
    List<ItemStack> takeAll() {
        List<ItemStack> out = new ArrayList<>();
        for (SimpleContainer c : List.of(cards, grid)) {
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack stack = c.removeItemNoUpdate(i);
                if (!stack.isEmpty()) out.add(stack);
            }
        }
        return out;
    }

    @Override public void save(ValueOutput out) {
        super.save(out);
        save(out.child("cards"), cards);
        save(out.child("grid"), grid);
        if (screen == TerminalKind.PATTERN) draft.save(out.child("draft"));
    }
    @Override public void load(ValueInput in) {
        super.load(in);
        load(in, "cards", cards);
        load(in, "grid", grid);
        in.child("draft").ifPresent(draft::load);
    }
    private static void save(ValueOutput out, SimpleContainer from) { ContainerHelper.saveAllItems(out.tag(), SlotList.items(from), true); }
    private static void load(ValueInput in, String name, SimpleContainer into) {
        NonNullList<ItemStack> items = SlotList.items(into);
        items.clear();
        in.child(name).ifPresent(child -> ContainerHelper.loadAllItems(child.tag(), items));
    }
}

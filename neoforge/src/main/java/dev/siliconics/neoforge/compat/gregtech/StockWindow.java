package dev.siliconics.neoforge.compat.gregtech;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.GuiDraw;
import brachy.modularui.screen.RichTooltip;
import brachy.modularui.screen.viewport.ModularGuiContext;
import brachy.modularui.theme.WidgetThemeEntry;
import brachy.modularui.utils.Alignment;
import brachy.modularui.utils.MouseData;
import brachy.modularui.value.sync.FluidSlotSyncHandler;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.LongSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.PhantomItemSlotSyncHandler;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.layout.Flow;
import brachy.modularui.widgets.slot.FluidSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.slot.PhantomItemSlot;
import brachy.modularui.widgets.textfield.TextFieldWidget;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.IFluidTank;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** The inside of the window of a stocking part. The frame, the circuit slot and the buttons beside it are GregTech's own. */
final class StockWindow {
    private StockWindow() {}

    private static final int ROW = 8;

    static void fill(ParentWidget<?> main, PanelSyncManager sync, Player player, Stock stock) {
        sync.syncValue("state", new IntSyncValue(() -> stock.state().ordinal(), v -> stock.show(Stock.State.values()[v])));
        Flow all = Flow.col().coverChildren().childPadding(3);
        all.child(Text.dynamic(() -> Component.translatable("siliconics.stocking." + stock.state().name().toLowerCase(java.util.Locale.ROOT))).asWidget());
        Choice choice = new Choice(stock);
        for (int y = 0; y < Stock.SLOTS / ROW; y++) {
            Flow row = Flow.row().coverChildren();
            for (int x = 0; x < ROW; x++) {
                int slot = y * ROW + x;
                sync.syncValue("has", slot, new LongSyncValue(() -> stock.has(slot), v -> stock.show(slot, v)));
                row.child(stock.fluids ? new Tank(stock, slot).syncHandler(new PickFluid(new Kind(stock, slot), stock, player))
                        : new Item(stock, slot).syncHandler(new PickItem(new ModularSlot(choice, slot), stock, player)));
            }
            all.child(row);
        }
        all.child(Flow.row().coverChildren().childPadding(4)
                .child(Text.lang("siliconics.stocking.keep").asWidget())
                .child(new TextFieldWidget().size(64, 14).setNumbersLong(() -> 0, () -> 1_000_000_000_000L)
                        .value(new LongSyncValue(stock::keep, v -> { if (may(stock, player)) stock.keep(v); }).allowC2S())
                        .tooltip(t -> t.addLine(Text.lang(stock.fluids ? "siliconics.stocking.keep.fluids" : "siliconics.stocking.keep.items")))));
        main.child(all.center());
    }

    /** Whether a player may change what is stocked. A client is asked nothing: the server decides. */
    private static boolean may(Stock stock, Player player) { return !(player instanceof ServerPlayer p) || stock.allows(p, Right.MANAGE); }

    private static void amount(ModularGuiContext context, Stock stock, int slot) {
        if (stock.wanted(slot) == null) return;
        long n = stock.has(slot);
        String text = !stock.fluids ? dev.siliconics.Text.brief(n) : n < 1_000 ? n + "m" : dev.siliconics.Text.buckets(n) + "B";
        GuiDraw.drawScaledAlignedTextInBox(context, text, 1, 1, 17, 17, Alignment.BottomRight, 1, context.getCurrentDrawingZ() + 300);
    }
    private static void stored(RichTooltip tooltip, Stock stock, int slot) {
        if (stock.wanted(slot) == null) tooltip.addLine(Text.lang(stock.fluids ? "siliconics.stocking.empty.fluids" : "siliconics.stocking.empty.items"));
        else tooltip.addLine(Text.lang("siliconics.stocking.stored", dev.siliconics.Text.count(stock.has(slot)) + (stock.fluids ? " mB" : "")));
    }

    // ------------------------------------------------------------------ items
    private static final class Item extends PhantomItemSlot {
        private final Stock stock;
        private final int slot;

        Item(Stock stock, int slot) {
            this.stock = stock;
            this.slot = slot;
            tooltip(t -> stored(t, stock, slot));
        }
        @Override public void buildTooltip(ItemStack stack, RichTooltip tooltip) {
            super.buildTooltip(stack, tooltip);
            stored(tooltip, stock, slot);
        }
        @Override protected void drawOverlay(ModularGuiContext context) {
            super.drawOverlay(context);
            amount(context, stock, slot);
        }
    }

    /** A click sets the slot to what is in the hand, or clears it. */
    private static final class PickItem extends PhantomItemSlotSyncHandler {
        private final Stock stock;
        private final Player player;

        PickItem(ModularSlot slot, Stock stock, Player player) {
            super(slot);
            this.stock = stock;
            this.player = player;
        }
        @Override public void readOnServer(int id, RegistryFriendlyByteBuf buf) {
            if (id < SYNC_CLICK || may(stock, player)) super.readOnServer(id, buf);
        }
        @Override protected void phantomClick(MouseData mouse, ItemStack held) { getSlot().set(held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1)); }
        @Override protected void phantomScroll(MouseData mouse, double x, double y) {}
    }

    /** The kinds of a bus as slots, with one of each in them. */
    private record Choice(Stock stock) implements IItemHandlerModifiable {
        @Override public int getSlots() { return Stock.SLOTS; }
        @Override public ItemStack getStackInSlot(int slot) {
            ResKey key = stock.wanted(slot);
            return key == null ? ItemStack.EMPTY : Keys.in(stock.registries()).stack(key, 1);
        }
        @Override public void setStackInSlot(int slot, ItemStack stack) { stock.want(slot, Keys.in(stock.registries()).of(stack)); }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return true; }
    }

    // ------------------------------------------------------------------ fluids
    private static final class Tank extends FluidSlot {
        private final Stock stock;
        private final int slot;

        Tank(Stock stock, int slot) {
            this.stock = stock;
            this.slot = slot;
        }
        @Override protected void addTooltip(RichTooltip tooltip) {
            FluidStack fluid = getFluidStack();
            if (!fluid.isEmpty()) tooltip.addLine(fluid.getHoverName());
            stored(tooltip, stock, slot);
        }
        @Override public void drawOverlay(ModularGuiContext context, WidgetThemeEntry<?> theme) {
            super.drawOverlay(context, theme);
            amount(context, stock, slot);
        }
    }

    private static final class PickFluid extends FluidSlotSyncHandler {
        private final Stock stock;
        private final Player player;

        PickFluid(Kind kind, Stock stock, Player player) {
            super(kind);
            this.stock = stock;
            this.player = player;
            phantom(true);
            controlsAmount(false);
        }
        @Override public void readOnServer(int id, RegistryFriendlyByteBuf buf) {
            if (id != SYNC_CONTROLS_AMOUNT && may(stock, player)) super.readOnServer(id, buf);
        }
        @Override public void tryScrollPhantom(MouseData mouse) {}
    }

    /** One kind of a hatch as a tank with a drop of it. */
    private record Kind(Stock stock, int slot) implements IFluidTank {
        @Override public FluidStack getFluid() { return stock.tank(stock.wanted(slot), 1); }
        @Override public int getFluidAmount() { return stock.wanted(slot) == null ? 0 : 1; }
        @Override public int getCapacity() { return Integer.MAX_VALUE; }
        @Override public boolean isFluidValid(FluidStack stack) { return true; }
        @Override public int fill(FluidStack resource, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction action) {
            if (resource.isEmpty()) return 0;
            if (action.execute()) stock.want(slot, Keys.in(stock.registries()).of(resource.getFluid(), resource.getComponentsPatch()));
            return resource.getAmount();
        }
        @Override public FluidStack drain(int most, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction action) {
            FluidStack was = getFluid();
            if (action.execute() && most > 0) stock.want(slot, null);
            return was;
        }
        @Override public FluidStack drain(FluidStack resource, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction action) {
            return FluidStack.isSameFluidSameComponents(resource, getFluid()) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }
    }
}

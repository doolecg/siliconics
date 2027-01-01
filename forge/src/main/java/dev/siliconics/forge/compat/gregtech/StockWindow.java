package dev.siliconics.forge.compat.gregtech;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.widget.PhantomFluidWidget;
import com.gregtechceu.gtceu.api.gui.widget.PhantomSlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.utils.Position;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.DataComponentPatch;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

/** The inside of the window of a stocking part. The frame, the circuit slot and the buttons beside it are GregTech's own. */
final class StockWindow {
    private StockWindow() {}

    private static final int ROW = 8, LEFT = 10, WIDTH = 2 * LEFT + 18 * ROW;
    private static final long MOST = 1_000_000_000_000L;

    static Widget of(Stock stock) {
        WidgetGroup all = new WidgetGroup(0, 0, WIDTH, 72);
        all.addWidget(new Amounts(stock));
        all.addWidget(new LabelWidget(LEFT, 2, () -> "siliconics.stocking." + stock.state().name().toLowerCase(Locale.ROOT)));
        Choice choice = new Choice(stock);
        Kinds kinds = new Kinds(stock);
        for (int slot = 0; slot < Stock.SLOTS; slot++) {
            int x = LEFT + slot % ROW * 18, y = 14 + slot / ROW * 18;
            all.addWidget(stock.fluids ? new Tank(stock, kinds, slot, x, y) : new Item(stock, choice, slot, x, y));
        }
        all.addWidget(new LabelWidget(LEFT, 57, "siliconics.stocking.keep"));
        all.addWidget(new Keep(stock, WIDTH - LEFT - 60, 54));
        return all;
    }

    /** Whether the player at the window may change what is stocked. A client is asked nothing: the server decides. */
    private static boolean may(Widget widget, Stock stock) {
        return !(widget.getGui().entityPlayer instanceof ServerPlayer p) || stock.allows(p, Right.MANAGE);
    }

    private static Component stored(Stock stock, int slot, boolean chosen) {
        String kind = stock.fluids ? "fluids" : "items";
        return chosen ? Component.translatable("siliconics.stocking.stored", Text.count(stock.has(slot)) + (stock.fluids ? " mB" : ""))
                : Component.translatable("siliconics.stocking.empty." + kind);
    }

    @OnlyIn(Dist.CLIENT)
    private static void amount(GuiGraphics gui, Position at, Stock stock, int slot) {
        long n = stock.has(slot);
        String text = !stock.fluids ? Text.brief(n) : n < 1_000 ? n + "m" : Text.buckets(n) + "B";
        Font font = Minecraft.getInstance().font;
        float scale = Math.min(1, 16f / font.width(text));
        gui.pose().pushPose();
        // Over the item, which reaches far to the front.
        gui.pose().translate(at.x + 17 - font.width(text) * scale, at.y + 17 - 8 * scale, 300);
        gui.pose().scale(scale, scale, 1);
        gui.drawString(font, text, 0, 0, 0xFFFFFF, true);
        gui.pose().popPose();
    }

    /** Draws nothing. It tells the client how much there is of each kind, which the slots themselves do not know. */
    private static final class Amounts extends Widget {
        private final Stock stock;
        private final long[] told = new long[Stock.SLOTS];

        Amounts(Stock stock) {
            super(0, 0, 0, 0);
            this.stock = stock;
        }
        private void write(FriendlyByteBuf buf) { for (int i = 0; i < told.length; i++) buf.writeVarLong(told[i] = stock.has(i)); }
        private void read(FriendlyByteBuf buf) { for (int i = 0; i < told.length; i++) stock.show(i, buf.readVarLong()); }

        @Override public void writeInitialData(FriendlyByteBuf buf) {
            super.writeInitialData(buf);
            write(buf);
        }
        @Override public void readInitialData(FriendlyByteBuf buf) {
            super.readInitialData(buf);
            read(buf);
        }
        @Override public void detectAndSendChanges() {
            super.detectAndSendChanges();
            for (int i = 0; i < told.length; i++) if (told[i] != stock.has(i)) {
                writeUpdateInfo(1, this::write);
                return;
            }
        }
        @OnlyIn(Dist.CLIENT)
        @Override public void readUpdateInfo(int id, FriendlyByteBuf buf) {
            if (id == 1) read(buf);
            else super.readUpdateInfo(id, buf);
        }
    }

    private static final class Keep extends TextFieldWidget {
        private final Stock stock;

        Keep(Stock stock, int x, int y) {
            super(x, y, 60, 14, () -> Long.toString(stock.keep()), text -> stock.keep(Long.parseLong(text)));
            this.stock = stock;
            setNumbersOnly(0, MOST);
            setHoverTooltips(stock.fluids ? "siliconics.stocking.keep.fluids" : "siliconics.stocking.keep.items");
        }
        @Override public void handleClientAction(int id, FriendlyByteBuf buf) { if (may(this, stock)) super.handleClientAction(id, buf); }
    }

    // ------------------------------------------------------------------ items
    /** A click sets the slot to what is in the hand, or clears it. */
    private static final class Item extends PhantomSlotWidget {
        private final Stock stock;
        private final int slot;

        Item(Stock stock, Choice choice, int slot, int x, int y) {
            super(choice, slot, x, y);
            this.stock = stock;
            this.slot = slot;
            setBackgroundTexture(GuiTextures.SLOT);
            setHoverTooltips(stored(stock, slot, false));
        }
        @Override public ItemStack slotClickPhantom(Slot at, int button, ClickType type, ItemStack held) {
            boolean click = type == ClickType.PICKUP || type == ClickType.QUICK_MOVE || type == ClickType.CLONE;
            if (click && may(this, stock)) at.set(held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(1));
            return ItemStack.EMPTY;
        }
        @Override public void handleClientAction(int id, FriendlyByteBuf buf) { if (may(this, stock)) super.handleClientAction(id, buf); }
        /** Under the item's own lines. An empty slot shows the line it was given above. */
        @Override public List<Component> getTooltipTexts() { return List.of(stored(stock, slot, true)); }
        @OnlyIn(Dist.CLIENT)
        @Override public void drawInBackground(GuiGraphics gui, int mouseX, int mouseY, float partial) {
            super.drawInBackground(gui, mouseX, mouseY, partial);
            if (!getItem().isEmpty()) amount(gui, getPosition(), stock, slot);
        }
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
    private static final class Tank extends PhantomFluidWidget {
        private final Stock stock;
        private final int slot;

        Tank(Stock stock, Kinds kinds, int slot, int x, int y) {
            super(kinds, slot, x, y, 18, 18, () -> kinds.getFluidInTank(slot), fluid -> stock.want(slot, kinds.key(fluid)));
            this.stock = stock;
            this.slot = slot;
            setShowAmount(false);
            setBackground(GuiTextures.FLUID_SLOT);
        }
        @Override public void handleClientAction(int id, FriendlyByteBuf buf) { if (may(this, stock)) super.handleClientAction(id, buf); }
        private boolean chosen() { return lastFluidInTank != null && !lastFluidInTank.isEmpty(); }
        @Override public List<Component> getFullTooltipTexts() {
            Component line = stored(stock, slot, chosen());
            return chosen() ? List.of(lastFluidInTank.getDisplayName(), line) : List.of(line);
        }
        @OnlyIn(Dist.CLIENT)
        @Override public void drawInBackground(GuiGraphics gui, int mouseX, int mouseY, float partial) {
            super.drawInBackground(gui, mouseX, mouseY, partial);
            if (chosen()) amount(gui, getPosition(), stock, slot);
        }
    }

    /** The kinds of a hatch as tanks with a drop of each. */
    private record Kinds(Stock stock) implements IFluidHandler {
        ResKey key(FluidStack fluid) { return fluid.isEmpty() ? null : Keys.in(stock.registries()).of(fluid.getFluid(), DataComponentPatch.ofTag(fluid.getTag())); }

        @Override public int getTanks() { return Stock.SLOTS; }
        @Override public FluidStack getFluidInTank(int slot) { return stock.tank(stock.wanted(slot), 1); }
        @Override public int getTankCapacity(int slot) { return 1; }
        @Override public boolean isFluidValid(int slot, FluidStack stack) { return true; }
        @Override public int fill(FluidStack resource, FluidAction action) { return 0; }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int most, FluidAction action) { return FluidStack.EMPTY; }
    }
}

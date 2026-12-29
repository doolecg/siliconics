package dev.siliconics.wifi;

import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Platform;
import dev.siliconics.terminal.TerminalEntity;
import dev.siliconics.terminal.TerminalKind;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalPart;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/**
 * The crafting terminal as an item. It is linked by using it on an access point or a terminal of a network, and works while a
 * powered access point of that network is in range, or a quantum computer of it reaches everywhere, and its own battery has charge.
 */
public final class PortableTerminalItem extends HandTool {
    private static final int BAR = 13, CHARGE_EVERY = 20;

    PortableTerminalItem(ItemProperties properties) { super(properties); }

    // ------------------------------------------------------------------ energy
    /** FE in the battery of a portable terminal. */
    public static int energy(ItemStack stack) { return Math.min(Wifi.capacity(), Stacks.getOrDefault(stack, Wifi.ENERGY.get(), 0)); }
    public static void setEnergy(ItemStack stack, int fe) { Stacks.set(stack, Wifi.ENERGY.get(), Math.max(0, Math.min(Wifi.capacity(), fe))); }
    /** What one second of use costs. It is paid ahead, so less than this left counts as flat. */
    static int secondCost() { return Wifi.USE.get() * 20; }

    /** The portable terminals in the player's inventory and in the slots other mods add for things to wear. */
    static List<ItemStack> carriedBy(EntityPlayer player) {
        List<ItemStack> out = new ArrayList<>();
        InventoryPlayer inventory = player.inventory;
        for (int i = 0; i < inventory.getSizeInventory(); i++) if (Stacks.is(inventory.getStackInSlot(i), Wifi.PORTABLE.get())) out.add(inventory.getStackInSlot(i));
        for (ItemStack stack : Platform.GET.worn(player)) if (Stacks.is(stack, Wifi.PORTABLE.get())) out.add(stack);
        return out;
    }

    /** Every second, fills the portable terminals of players who stand near a powered access point. */
    static void chargeNearby(MinecraftServer server) {
        long gain = (long) Wifi.CHARGE.get() * CHARGE_EVERY;
        if (gain <= 0 || Coverage.isEmpty() || server.getTickCounter() % CHARGE_EVERY != 0) return;
        for (EntityPlayerMP player : server.getPlayerList().getPlayers()) {
            boolean near = false;
            for (ItemStack stack : carriedBy(player)) {
                if (energy(stack) >= Wifi.capacity()) continue;
                if (!near && !(near = !Coverage.around(player).isEmpty())) break;
                setEnergy(stack, (int) Math.min(Wifi.capacity(), energy(stack) + gain));
            }
        }
    }

    // ------------------------------------------------------------------ linking
    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        EntityPlayer player = context.getPlayer();
        if (player == null) return EnumActionResult.PASS;
        NetDevice device = linkable(context, player);
        if (device == null) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP p) {
            if (!device.networks().allows(p, device.id(), Right.VIEW)) Players.displayClientMessage(p, Component.translatable("siliconics.refused.view"), true);
            else {
                Stacks.set(stack, Wifi.LINK.get(), device.id());
                Players.displayClientMessage(p, Text.of("wifi.linked"), true);
            }
        }
        return EnumActionResult.SUCCESS;
    }

    /** The access point or terminal clicked, or null. On the client only whether it is one matters. */
    private static @Nullable NetDevice linkable(UseOnContext context, EntityPlayer player) {
        var at = context.getLevel().getTileEntity(context.getClickedPos());
        if (at instanceof TerminalEntity terminal) return terminal.terminal();
        if (!(at instanceof CableEntity cable)) return null;
        CableEntity.Target t = cable.target(player);
        if (t == null) return null;
        return t.part() instanceof AccessPoint point ? point.device() : t.part() instanceof TerminalPart screen ? screen.device() : null;
    }

    // ------------------------------------------------------------------ opening
    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        if (player instanceof EntityPlayerMP p) open(p, p.getHeldItem(hand));
        return EnumActionResult.SUCCESS;
    }

    /** For the key: opens a portable terminal from anywhere on the player, preferring one that is linked and has charge. */
    static void openCarried(EntityPlayerMP player) {
        if (player.openContainer != player.inventoryContainer || player.isSpectator()) return;
        ItemStack best = Stacks.is(player.getHeldItemMainhand(), Wifi.PORTABLE.get()) ? player.getHeldItemMainhand() : ItemStack.EMPTY;
        for (ItemStack stack : carriedBy(player)) if (best.isEmpty() || !ready(best) && ready(stack)) best = stack;
        if (best.isEmpty()) Players.displayClientMessage(player, Text.of("portable.none"), true);
        else open(player, best);
    }

    private static boolean ready(ItemStack stack) { return Stacks.has(stack, Wifi.LINK.get()) && energy(stack) >= secondCost(); }

    private static void open(EntityPlayerMP player, ItemStack stack) {
        PortableAccess access = new PortableAccess(player, stack);
        String problem = access.problem();
        if (problem != null) {
            Players.displayClientMessage(player, Text.of(problem), true);
            return;
        }
        NetDevice point = access.device();
        if (point == null || !point.networks().allows(player, point.id(), Right.VIEW)) {
            Players.displayClientMessage(player, Component.translatable("siliconics.refused.view"), true);
            return;
        }
        access.pay();
        Platform.GET.openMenu(player, new SimpleMenuProvider((id, inventory, who) -> new TerminalMenu(id, inventory, access), Text.of("terminal.crafting")),
                buf -> buf.writeEnum(TerminalKind.CRAFTING));
    }

    // ------------------------------------------------------------------ looks
    /** Forge asks this by name. A charge that rises or falls in the hand must not swing the terminal down and up again. */
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        if (slotChanged || !Stacks.is(from, to.getItem())) return true;
        ItemStack a = from.copy(), b = to.copy();
        Stacks.remove(a, Wifi.ENERGY.get());
        Stacks.remove(b, Wifi.ENERGY.get());
        return !Stacks.isSameItemSameComponents(a, b);
    }
    @Override public boolean isBarVisible(ItemStack stack) { return true; }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(BAR * (float) energy(stack) / Wifi.capacity()); }
    @Override public int getBarColor(ItemStack stack) {
        float share = (float) energy(stack) / Wifi.capacity();
        return 0xFF000000 | (share > 0.5f ? 0x57C25C : share > 0.2f ? 0xE0A63A : 0xD9534F);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        lines.accept(Text.of("portable.charge", Text.percent((double) energy(stack) / Wifi.capacity())).copy().withStyle(TextFormatting.GRAY));
        if (Stacks.has(stack, Wifi.LINK.get())) lines.accept(Text.of("portable.linked").copy().withStyle(TextFormatting.GRAY));
    }
}

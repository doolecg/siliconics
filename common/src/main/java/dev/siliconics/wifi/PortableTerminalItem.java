package dev.siliconics.wifi;

import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Platform;
import dev.siliconics.terminal.TerminalEntity;
import dev.siliconics.terminal.TerminalKind;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalPart;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * The crafting terminal as an item. It is linked by using it on an access point or a terminal of a network, and works while a
 * powered access point of that network is in range, or a quantum computer of it reaches everywhere, and its own battery has charge.
 */
public final class PortableTerminalItem extends HandTool {
    private static final int BAR = 13, CHARGE_EVERY = 20;

    PortableTerminalItem(Properties properties) { super(properties); }

    // ------------------------------------------------------------------ energy
    /** FE in the battery of a portable terminal. */
    public static int energy(ItemStack stack) { return Math.min(Wifi.capacity(), stack.getOrDefault(Wifi.ENERGY.get(), 0)); }
    public static void setEnergy(ItemStack stack, int fe) { stack.set(Wifi.ENERGY.get(), Math.max(0, Math.min(Wifi.capacity(), fe))); }
    /** What one second of use costs. It is paid ahead, so less than this left counts as flat. */
    static int secondCost() { return Wifi.USE.get() * 20; }

    /** The portable terminals in the player's inventory and in the slots other mods add for things to wear. */
    static List<ItemStack> carriedBy(Player player) {
        List<ItemStack> out = new ArrayList<>();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i).is(Wifi.PORTABLE.get())) out.add(inventory.getItem(i));
        for (ItemStack stack : Platform.GET.worn(player)) if (stack.is(Wifi.PORTABLE.get())) out.add(stack);
        return out;
    }

    /** Every second, fills the portable terminals of players who stand near a powered access point. */
    static void chargeNearby(MinecraftServer server) {
        long gain = (long) Wifi.CHARGE.get() * CHARGE_EVERY;
        if (gain <= 0 || Coverage.isEmpty() || server.getTickCount() % CHARGE_EVERY != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean near = false;
            for (ItemStack stack : carriedBy(player)) {
                if (energy(stack) >= Wifi.capacity()) continue;
                if (!near && !(near = !Coverage.around(player).isEmpty())) break;
                setEnergy(stack, (int) Math.min(Wifi.capacity(), energy(stack) + gain));
            }
        }
    }

    // ------------------------------------------------------------------ linking
    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        NetDevice device = linkable(context, player);
        if (device == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            if (!device.networks().allows(p, device.id(), Right.VIEW)) p.displayClientMessage(Component.translatable("siliconics.refused.view"), true);
            else {
                stack.set(Wifi.LINK.get(), device.id());
                p.displayClientMessage(Text.of("wifi.linked"), true);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** The access point or terminal clicked, or null. On the client only whether it is one matters. */
    private static @Nullable NetDevice linkable(UseOnContext context, Player player) {
        var at = context.getLevel().getBlockEntity(context.getClickedPos());
        if (at instanceof TerminalEntity terminal) return terminal.terminal();
        if (!(at instanceof CableEntity cable)) return null;
        CableEntity.Target t = cable.target(player);
        if (t == null) return null;
        return t.part() instanceof AccessPoint point ? point.device() : t.part() instanceof TerminalPart screen ? screen.device() : null;
    }

    // ------------------------------------------------------------------ opening
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) open(p, p.getItemInHand(hand));
        return InteractionResult.SUCCESS;
    }

    /** For the key: opens a portable terminal from anywhere on the player, preferring one that is linked and has charge. */
    static void openCarried(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu || player.isSpectator()) return;
        ItemStack best = player.getMainHandItem().is(Wifi.PORTABLE.get()) ? player.getMainHandItem() : ItemStack.EMPTY;
        for (ItemStack stack : carriedBy(player)) if (best.isEmpty() || !ready(best) && ready(stack)) best = stack;
        if (best.isEmpty()) player.displayClientMessage(Text.of("portable.none"), true);
        else open(player, best);
    }

    private static boolean ready(ItemStack stack) { return stack.has(Wifi.LINK.get()) && energy(stack) >= secondCost(); }

    private static void open(ServerPlayer player, ItemStack stack) {
        PortableAccess access = new PortableAccess(player, stack);
        String problem = access.problem();
        if (problem != null) {
            player.displayClientMessage(Text.of(problem), true);
            return;
        }
        NetDevice point = access.device();
        if (point == null || !point.networks().allows(player, point.id(), Right.VIEW)) {
            player.displayClientMessage(Component.translatable("siliconics.refused.view"), true);
            return;
        }
        access.pay();
        Platform.GET.openMenu(player, new SimpleMenuProvider((id, inventory, who) -> new TerminalMenu(id, inventory, access), Text.of("terminal.crafting")),
                buf -> buf.writeEnum(TerminalKind.CRAFTING));
    }

    // ------------------------------------------------------------------ looks
    /** NeoForge asks this by name. A charge that rises or falls in the hand must not swing the terminal down and up again. */
    public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        if (slotChanged || !from.is(to.getItem())) return true;
        ItemStack a = from.copy(), b = to.copy();
        a.remove(Wifi.ENERGY.get());
        b.remove(Wifi.ENERGY.get());
        return !ItemStack.isSameItemSameComponents(a, b);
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
        lines.accept(Text.of("portable.charge", Text.percent((double) energy(stack) / Wifi.capacity())).copy().withStyle(ChatFormatting.GRAY));
        if (stack.has(Wifi.LINK.get())) lines.accept(Text.of("portable.linked").copy().withStyle(ChatFormatting.GRAY));
    }
}

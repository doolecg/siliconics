package dev.siliconics.cable;

import org.jspecify.annotations.Nullable;
import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import dev.siliconics.block.HandTool;
import dev.siliconics.core.CableType;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.sound.Sounds;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * Click one port, then another. Clicks on plain blocks in between guide the cable. Sneak-click a port to serve it and carry on.
 * A click on a cable of the same kind and colour joins the two, and a sneak-click passes along it. Sneak-click the air to start again.
 */
public final class CableItem extends HandTool {
    public final CableType type;

    public CableItem(Properties properties, CableType type) { super(properties); this.type = type; }

    public static ItemStack stack(CableType type, int colour, int count) {
        ItemStack s = new ItemStack(Cables.item(type), count);
        if (colour >= 0) s.set(Cables.JACKET.get(), DyeColor.byId(colour));
        return s;
    }
    public static int colour(ItemStack stack) { DyeColor c = stack.get(Cables.JACKET.get()); return c == null ? -1 : c.getId(); }

    /** The point a click with this cable means, or null if a cable cannot go there. {@link #refused} may say why. */
    public static LayState.@org.jspecify.annotations.Nullable Point point(Level level, Player player, BlockPos pos, Direction face, double y, ItemStack held) {
        if (level.getBlockEntity(pos) instanceof CableEntity c) {
            CableEntity.Target t = c.target(player);
            if (t != null && t.strand() != null && !player.isShiftKeyDown() && held.getItem() instanceof CableItem i && i.type == t.strand().type() && colour(held) == t.strand().colour())
                return new LayState.Point(pos.immutable(), Optional.empty(), 0, Optional.of(t.strand().run()));
            return new LayState.Point(pos.immutable(), t != null && t.part() != null ? Optional.of(t.part().direction()) : Optional.empty(), y);
        }
        // Whatever side was clicked, the cable goes round to the port.
        if (level.getBlockEntity(pos) instanceof DeviceHost h && h.port() != null) { face = h.port(); y = 0.5; }
        if (held.getItem() instanceof CableItem i && level.getBlockEntity(pos) instanceof DeviceHost h) {
            if (h.refuses(face, y, i.type) != null) return null;
            if ((Object) h.portBlock(face, i.type) instanceof BlockPos other) pos = other;
        }
        BlockPos cell = pos.relative(face);
        if (!CableBlock.canPass(level, cell)) return null;
        boolean port = Laying.takesCable(level, pos, face.getOpposite());
        return new LayState.Point(cell, port ? Optional.of(face.getOpposite()) : Optional.empty(), y);
    }

    /** Why the block will not take this cable where it was clicked, as a translation key, or null. */
    public static @org.jspecify.annotations.Nullable String refused(Level level, BlockPos pos, Direction face, double y, ItemStack held) {
        return held.getItem() instanceof CableItem i && level.getBlockEntity(pos) instanceof DeviceHost h ? h.refuses(face, y, i.type) : null;
    }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (player == null) return InteractionResult.PASS;
        double y = context.getClickLocation().y - context.getClickedPos().getY();
        if ((Object) refused(level, context.getClickedPos(), context.getClickedFace(), y, stack) instanceof String why) {
            if (player instanceof ServerPlayer server) Laying.warn(server, why);
            return InteractionResult.SUCCESS;
        }
        LayState.Point p = point(level, player, context.getClickedPos(), context.getClickedFace(), y, stack);
        if (p == null && level.getBlockEntity(context.getClickedPos()) instanceof DeviceHost h && h.port() != null) {
            if (player instanceof ServerPlayer server) Laying.warn(server, "siliconics.lay.back");
            return InteractionResult.SUCCESS;
        }
        LayState state = stack.get(Cables.LAYING.get());
        if (state != null && !state.level().equals(level.dimension())) state = null;
        if (p == null || state == null && !p.ends()) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
        LayState next = state == null ? new LayState(level.dimension(), List.of(p)) : state.with(p);
        boolean last = state != null && p.ends() && !player.isShiftKeyDown();
        if (!last) {
            Laying.Result r = state == null ? null : Laying.route(level, type, next, false);
            if (r != null && r.problem() != null) { Laying.warn(server, r.problem()); return InteractionResult.SUCCESS; }
            stack.set(Cables.LAYING.get(), next);
            Sounds.play(level, p.cell(), Sounds.PLUG);
            return InteractionResult.SUCCESS;
        }
        // Clicking the first port again gives up.
        if (next.points().size() == 2 && next.points().get(0).equals(p)) { stack.remove(Cables.LAYING.get()); return InteractionResult.SUCCESS; }
        int colour = colour(stack);
        String problem = Laying.lay(server, type, colour, next);
        if (problem != null) Laying.warn(server, problem);
        else {
            stack.remove(Cables.LAYING.get());
        }
        return InteractionResult.SUCCESS;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || !stack.has(Cables.LAYING.get())) return InteractionResult.PASS;
        stack.remove(Cables.LAYING.get());
        return InteractionResult.SUCCESS;
    }

    @Override public Component getName(ItemStack stack) {
        DyeColor c = stack.get(Cables.JACKET.get());
        return c == null ? super.getName(stack) : Component.translatable("item.siliconics.dyed_cable", Component.translatable("color.minecraft." + c.getName()), super.getName(stack));
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        if (type.carriesData()) lines.accept(Component.translatable("item.siliconics.cable.speed", (int) type.gb, type.maxLength).withStyle(ChatFormatting.GRAY));
        else lines.accept(Component.translatable("item.siliconics.cable.length", type.maxLength).withStyle(ChatFormatting.GRAY));
    }
}

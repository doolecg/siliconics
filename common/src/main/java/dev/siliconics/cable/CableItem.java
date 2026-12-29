package dev.siliconics.cable;

import dev.siliconics.block.HandTool;
import dev.siliconics.core.CableType;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.sound.Sounds;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/**
 * Click one port, then another. Clicks on plain blocks in between guide the cable. Sneak-click a port to serve it and carry on.
 * A click on a cable of the same kind and colour joins the two, and a sneak-click passes along it. Sneak-click the air to start again.
 */
public final class CableItem extends HandTool {
    public final CableType type;

    public CableItem(ItemProperties properties, CableType type) { super(properties); this.type = type; }

    public static ItemStack stack(CableType type, int colour, int count) {
        ItemStack s = Stacks.of(Cables.item(type), count);
        if (colour >= 0) Stacks.set(s, Cables.JACKET.get(), EnumDyeColor.byMetadata(colour));
        return s;
    }
    public static int colour(ItemStack stack) { EnumDyeColor c = Stacks.get(stack, Cables.JACKET.get()); return c == null ? -1 : c.getMetadata(); }

    /** The point a click with this cable means, or null if a cable cannot go there. {@link #refused} may say why. */
    public static LayState.@org.jspecify.annotations.Nullable Point point(World level, EntityPlayer player, BlockPos pos, EnumFacing face, double y, ItemStack held) {
        if (level.getTileEntity(pos) instanceof CableEntity c) {
            CableEntity.Target t = c.target(player);
            if (t != null && t.strand() != null && !player.isSneaking() && held.getItem() instanceof CableItem i && i.type == t.strand().type() && colour(held) == t.strand().colour())
                return new LayState.Point(pos.toImmutable(), Optional.empty(), 0, Optional.of(t.strand().run()));
            return new LayState.Point(pos.toImmutable(), t != null && t.part() != null ? Optional.of(t.part().direction()) : Optional.empty(), y);
        }
        // Whatever side was clicked, the cable goes round to the port.
        if (level.getTileEntity(pos) instanceof DeviceHost h && h.port() != null) { face = h.port(); y = 0.5; }
        if (held.getItem() instanceof CableItem i && level.getTileEntity(pos) instanceof DeviceHost h) {
            if (h.refuses(face, y, i.type) != null) return null;
            if (h.portBlock(face, i.type) instanceof BlockPos other) pos = other;
        }
        BlockPos cell = pos.offset(face);
        if (!CableBlock.canPass(level, cell)) return null;
        boolean port = Laying.takesCable(level, pos, face.getOpposite());
        return new LayState.Point(cell, port ? Optional.of(face.getOpposite()) : Optional.empty(), y);
    }

    /** Why the block will not take this cable where it was clicked, as a translation key, or null. */
    public static @org.jspecify.annotations.Nullable String refused(World level, BlockPos pos, EnumFacing face, double y, ItemStack held) {
        return held.getItem() instanceof CableItem i && level.getTileEntity(pos) instanceof DeviceHost h ? h.refuses(face, y, i.type) : null;
    }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        EntityPlayer player = context.getPlayer();
        World level = context.getLevel();
        if (player == null) return EnumActionResult.PASS;
        double y = context.getClickLocation().y - context.getClickedPos().getY();
        if (refused(level, context.getClickedPos(), context.getClickedFace(), y, stack) instanceof String why) {
            if (player instanceof EntityPlayerMP server) Laying.warn(server, why);
            return EnumActionResult.SUCCESS;
        }
        LayState.Point p = point(level, player, context.getClickedPos(), context.getClickedFace(), y, stack);
        if (p == null && level.getTileEntity(context.getClickedPos()) instanceof DeviceHost h && h.port() != null) {
            if (player instanceof EntityPlayerMP server) Laying.warn(server, "siliconics.lay.back");
            return EnumActionResult.SUCCESS;
        }
        LayState state = Stacks.get(stack, Cables.LAYING.get());
        if (state != null && !state.level().equals(Levels.dimension(level))) state = null;
        if (p == null || state == null && !p.ends()) return EnumActionResult.PASS;
        if (!(player instanceof EntityPlayerMP server)) return EnumActionResult.SUCCESS;
        LayState next = state == null ? new LayState(Levels.dimension(level), List.of(p)) : state.with(p);
        boolean last = state != null && p.ends() && !player.isSneaking();
        if (!last) {
            Laying.Result r = state == null ? null : Laying.route(level, type, next, false);
            if (r != null && r.problem() != null) { Laying.warn(server, r.problem()); return EnumActionResult.SUCCESS; }
            Stacks.set(stack, Cables.LAYING.get(), next);
            Sounds.play(level, p.cell(), Sounds.PLUG);
            return EnumActionResult.SUCCESS;
        }
        // Clicking the first port again gives up.
        if (next.points().size() == 2 && next.points().get(0).equals(p)) { Stacks.remove(stack, Cables.LAYING.get()); return EnumActionResult.SUCCESS; }
        int colour = colour(stack);
        String problem = Laying.lay(server, type, colour, next);
        if (problem != null) Laying.warn(server, problem);
        else {
            Stacks.remove(stack, Cables.LAYING.get());
        }
        return EnumActionResult.SUCCESS;
    }

    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!player.isSneaking() || !Stacks.has(stack, Cables.LAYING.get())) return EnumActionResult.PASS;
        Stacks.remove(stack, Cables.LAYING.get());
        return EnumActionResult.SUCCESS;
    }

    @Override public Component getName(ItemStack stack) {
        EnumDyeColor c = Stacks.get(stack, Cables.JACKET.get());
        return c == null ? super.getName(stack) : Component.translatable("item.siliconics.dyed_cable", Component.translatable("color.minecraft." + c.getName()), super.getName(stack));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        if (type.carriesData()) lines.accept(Component.translatable("item.siliconics.cable.speed", (int) type.gb, type.maxLength).withStyle(TextFormatting.GRAY));
        else lines.accept(Component.translatable("item.siliconics.cable.length", type.maxLength).withStyle(TextFormatting.GRAY));
    }
}

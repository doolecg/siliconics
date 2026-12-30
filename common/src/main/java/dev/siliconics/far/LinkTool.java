package dev.siliconics.far;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Reg;
import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.whole.TunnelEnd;
import dev.siliconics.whole.Tunnels;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.StreamCodec;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.mc.Util;
import dev.siliconics.network.Networks;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Use on a block, then on a link, or on one end of a tunnel and then the other. */
public final class LinkTool extends HandTool {
    /** A block a link may be bound to, as it was when the player pointed at it. */
    public record Target(GlobalPos pos, ResourceLocation block) {
        static final Codec<Target> CODEC = RecordCodecBuilder.create(i -> i.group(
                GlobalPos.CODEC.fieldOf("pos").forGetter(Target::pos), GameCodecs.ID.fieldOf("block").forGetter(Target::block)).apply(i, Target::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Target> STREAM = StreamCodec.composite(
                GlobalPos.STREAM_CODEC, Target::pos, GameCodecs.ID_STREAM, Target::block, Target::new);
    }

    static final Reg.Entry<DataComponentType<Target>> TARGET = Reg.component("link_target", Target.CODEC, Target.STREAM);

    LinkTool(ItemProperties properties) { super(properties); }

    static void register() {}

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        if (!(context.getPlayer() instanceof EntityPlayerMP player) || !(context.getLevel() instanceof WorldServer level)) return EnumActionResult.SUCCESS;
        BlockPos pos = context.getClickedPos();
        Target saved = Stacks.get(stack, TARGET.get());
        if (level.getTileEntity(pos) instanceof LinkEntity link) {
            if (player.isSneaking()) {
                if (Networks.of(level.getMinecraftServer()).allows(player, link.device().id(), Right.REWIRE) && Players.mayInteract(player, level, pos)) {
                    Links.unbind(level.getMinecraftServer(), link.at());
                    MessageLinks.end(level.getMinecraftServer(), link.device().id());
                    MessageLinks.takeBack(level.getMinecraftServer(), link.device().id());
                    say(player, Text.of("link.unbound"));
                } else say(player, Text.of("refused.rewire"));
                return EnumActionResult.SUCCESS;
            }
            if (saved != null) {
                String problem = Links.bind(player, link, saved);
                if (problem == null || problem.equals(Links.REQUESTED)) Stacks.remove(stack, TARGET.get());
                say(player, Component.translatable(problem == null ? "siliconics.link.bound" : problem));
                return EnumActionResult.SUCCESS;
            }
        }
        if (Tunnels.at(level, pos) instanceof TunnelEnd end) {
            tunnel(player, stack, level, end, saved);
            return EnumActionResult.SUCCESS;
        }
        Stacks.set(stack, TARGET.get(), Links.targetOf(level, pos));
        say(player, Text.of("link.saved"));
        return EnumActionResult.SUCCESS;
    }

    /** Click one end of a tunnel, then the other. */
    private static void tunnel(EntityPlayerMP player, ItemStack stack, WorldServer level, TunnelEnd end, @Nullable Target saved) {
        if (player.isSneaking()) {
            boolean may = end.allows(player, Right.REWIRE) && Players.mayInteract(player, level, end.getPos());
            if (may) Tunnels.part(level.getMinecraftServer(), end);
            say(player, Text.of(may ? "tunnel.parted" : "refused.rewire"));
            return;
        }
        Target own = Links.targetOf(level, end.getPos());
        if (saved == null || !Tunnels.isEnd(saved.block()) || saved.block().equals(own.block())) {
            Stacks.set(stack, TARGET.get(), own);
            say(player, Text.of(end.receiver() ? "tunnel.saved.receiver" : "tunnel.saved.broadcaster"));
            return;
        }
        String problem = Tunnels.link(player, end, saved.pos());
        if (problem == null) Stacks.remove(stack, TARGET.get());
        say(player, Component.translatable(problem == null ? "siliconics.tunnel.linked" : problem));
    }

    private static void say(EntityPlayerMP player, Component what) { Players.displayClientMessage(player, what, true); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        Target t = Stacks.get(stack, TARGET.get());
        if (t != null) lines.accept(Text.of("link.tool_target", Component.translatable(Util.makeDescriptionId("block", t.block())),
                t.pos().pos().getX(), t.pos().pos().getY(), t.pos().pos().getZ()).copy().withStyle(TextFormatting.GRAY));
    }
}

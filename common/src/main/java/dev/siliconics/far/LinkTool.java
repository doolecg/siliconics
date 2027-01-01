package dev.siliconics.far;

import net.minecraft.world.level.Level;
import dev.siliconics.mc.GameCodecs;
import java.util.List;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Reg;
import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.Networks;
import dev.siliconics.whole.TunnelEnd;
import dev.siliconics.whole.Tunnels;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import dev.siliconics.mc.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import org.jspecify.annotations.Nullable;

/** Use on a block, then on a link, or on one end of a tunnel and then the other. */
public final class LinkTool extends HandTool {
    /** A block a link may be bound to, as it was when the player pointed at it. */
    public record Target(GlobalPos pos, ResourceLocation block) {
        static final Codec<Target> CODEC = RecordCodecBuilder.create(i -> i.group(
                GlobalPos.CODEC.fieldOf("pos").forGetter(Target::pos), ResourceLocation.CODEC.fieldOf("block").forGetter(Target::block)).apply(i, Target::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Target> STREAM = StreamCodec.composite(
                GameCodecs.GLOBAL_POS_STREAM, Target::pos, GameCodecs.ID_STREAM, Target::block, Target::new);
    }

    static final Reg.Entry<DataComponentType<Target>> TARGET = Reg.component("link_target", Target.CODEC, Target.STREAM);

    LinkTool(Properties properties) { super(properties); }

    static void register() {}

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player) || !(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos pos = context.getClickedPos();
        Target saved = stack.get(TARGET.get());
        if (level.getBlockEntity(pos) instanceof LinkEntity link) {
            if (player.isSecondaryUseActive()) {
                if (Networks.of(level.getServer()).allows(player, link.device().id(), Right.REWIRE) && player.mayInteract(level, pos)) {
                    Links.unbind(level.getServer(), link.at());
                    MessageLinks.end(level.getServer(), link.device().id());
                    MessageLinks.takeBack(level.getServer(), link.device().id());
                    say(player, Text.of("link.unbound"));
                } else say(player, Text.of("refused.rewire"));
                return InteractionResult.SUCCESS;
            }
            if (saved != null) {
                String problem = Links.bind(player, link, saved);
                if (problem == null || problem.equals(Links.REQUESTED)) stack.remove(TARGET.get());
                say(player, Component.translatable(problem == null ? "siliconics.link.bound" : problem));
                return InteractionResult.SUCCESS;
            }
        }
        if ((Object) Tunnels.at(level, pos) instanceof TunnelEnd end) {
            tunnel(player, stack, level, end, saved);
            return InteractionResult.SUCCESS;
        }
        stack.set(TARGET.get(), Links.targetOf(level, pos));
        say(player, Text.of("link.saved"));
        return InteractionResult.SUCCESS;
    }

    /** Click one end of a tunnel, then the other. */
    private static void tunnel(ServerPlayer player, ItemStack stack, ServerLevel level, TunnelEnd end, @Nullable Target saved) {
        if (player.isSecondaryUseActive()) {
            boolean may = end.allows(player, Right.REWIRE) && player.mayInteract(level, end.getBlockPos());
            if (may) Tunnels.part(level.getServer(), end);
            say(player, Text.of(may ? "tunnel.parted" : "refused.rewire"));
            return;
        }
        Target own = Links.targetOf(level, end.getBlockPos());
        if (saved == null || !Tunnels.isEnd(saved.block()) || saved.block().equals(own.block())) {
            stack.set(TARGET.get(), own);
            say(player, Text.of(end.receiver() ? "tunnel.saved.receiver" : "tunnel.saved.broadcaster"));
            return;
        }
        String problem = Tunnels.link(player, end, saved.pos());
        if (problem == null) stack.remove(TARGET.get());
        say(player, Component.translatable(problem == null ? "siliconics.tunnel.linked" : problem));
    }

    private static void say(ServerPlayer player, Component what) { player.displayClientMessage(what, true); }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        Target t = stack.get(TARGET.get());
        if (t != null) lines.accept(Text.of("link.tool_target", Component.translatable(net.minecraft.Util.makeDescriptionId("block", t.block())),
                t.pos().pos().getX(), t.pos().pos().getY(), t.pos().pos().getZ()).copy().withStyle(ChatFormatting.GRAY));
    }
}

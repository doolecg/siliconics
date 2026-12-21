package dev.siliconics.rack;

import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.Laying;
import dev.siliconics.core.CableType;
import dev.siliconics.sound.Sounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A thin cable between two units of one rack. Click one unit, then the other. Sneak-click the air to start again. */
public final class LeadItem extends HandTool {
    /**
     * The end that is already plugged in.
     *
     * @param place a rack unit, or {@link RackEntity#SOCKET}
     */
    public record Started(GlobalPos rack, int place) {
        public static final Codec<Started> CODEC = RecordCodecBuilder.create(i -> i.group(
                GlobalPos.CODEC.fieldOf("rack").forGetter(Started::rack), Codec.INT.fieldOf("place").forGetter(Started::place)).apply(i, Started::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Started> STREAM = ByteBufCodecs.fromCodecWithRegistries(CODEC);
    }

    public final CableType type;

    LeadItem(Properties properties, CableType type) { super(properties); this.type = type; }

    /** The end this stack is plugged into already, if that is in this rack. */
    public static @Nullable Started started(ItemStack stack, RackEntity rack) {
        Started s = stack.get(Rack.STARTED.get());
        return s != null && rack.getLevel() != null && s.rack.equals(GlobalPos.of(rack.getLevel().dimension(), rack.getBlockPos())) ? s : null;
    }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        BlockPos pos = context.getClickedPos();
        RackEntity rack = RackBlock.rack(context.getLevel(), pos);
        if (rack == null) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        Direction side = context.getClickedFace();
        int place = rack.facesUnits(side) ? RackEntity.socketAt(context.getClickLocation().y - rack.getBlockPos().getY()) : -1;
        String problem = place < 0 ? "siliconics.lead.side" : rack.leadProblem(place);
        Started from = started(stack, rack);
        if (problem == null && from != null) {
            // Clicking the first unit again gives up.
            if (rack.sameEnd(from.place, place)) { stack.remove(Rack.STARTED.get()); return InteractionResult.SUCCESS; }
            problem = rack.lead(player, from.place, place, type);
            if (problem == null) {
                stack.remove(Rack.STARTED.get());
                if (!player.isCreative()) stack.shrink(1);
            }
        } else if (problem == null) stack.set(Rack.STARTED.get(), new Started(GlobalPos.of(context.getLevel().dimension(), rack.getBlockPos()), place));
        if (problem != null) Laying.warn(player, problem);
        else Sounds.play(context.getLevel(), pos, Sounds.PLUG);
        return InteractionResult.SUCCESS;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || !stack.has(Rack.STARTED.get())) return InteractionResult.PASS;
        stack.remove(Rack.STARTED.get());
        return InteractionResult.SUCCESS;
    }
}

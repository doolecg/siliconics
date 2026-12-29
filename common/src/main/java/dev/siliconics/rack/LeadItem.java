package dev.siliconics.rack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.Laying;
import dev.siliconics.core.CableType;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.StreamCodec;
import dev.siliconics.mc.UseOnContext;
import dev.siliconics.sound.Sounds;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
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

    LeadItem(ItemProperties properties, CableType type) { super(properties); this.type = type; }

    /** The end this stack is plugged into already, if that is in this rack. */
    public static @Nullable Started started(ItemStack stack, RackEntity rack) {
        Started s = Stacks.get(stack, Rack.STARTED.get());
        return s != null && rack.getWorld() != null && s.rack.equals(GlobalPos.of(Levels.dimension(rack.getWorld()), rack.getPos())) ? s : null;
    }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        BlockPos pos = context.getClickedPos();
        RackEntity rack = RackBlock.rack(context.getLevel(), pos);
        if (rack == null) return EnumActionResult.PASS;
        if (!(context.getPlayer() instanceof EntityPlayerMP player)) return EnumActionResult.SUCCESS;
        EnumFacing side = context.getClickedFace();
        int place = rack.facesUnits(side) ? RackEntity.socketAt(context.getClickLocation().y - rack.getPos().getY()) : -1;
        String problem = place < 0 ? "siliconics.lead.side" : rack.leadProblem(place);
        Started from = started(stack, rack);
        if (problem == null && from != null) {
            // Clicking the first unit again gives up.
            if (rack.sameEnd(from.place, place)) { Stacks.remove(stack, Rack.STARTED.get()); return EnumActionResult.SUCCESS; }
            problem = rack.lead(player, from.place, place, type);
            if (problem == null) {
                Stacks.remove(stack, Rack.STARTED.get());
                if (!player.isCreative()) stack.shrink(1);
            }
        } else if (problem == null) Stacks.set(stack, Rack.STARTED.get(), new Started(GlobalPos.of(Levels.dimension(context.getLevel()), rack.getPos()), place));
        if (problem != null) Laying.warn(player, problem);
        else Sounds.play(context.getLevel(), pos, Sounds.PLUG);
        return EnumActionResult.SUCCESS;
    }

    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!player.isSneaking() || !Stacks.has(stack, Rack.STARTED.get())) return EnumActionResult.PASS;
        Stacks.remove(stack, Rack.STARTED.get());
        return EnumActionResult.SUCCESS;
    }
}

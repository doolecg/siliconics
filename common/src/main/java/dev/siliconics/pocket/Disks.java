package dev.siliconics.pocket;

import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import java.util.List;
import dev.siliconics.Text;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/** The disks a world loader takes: one holds a world, the others fill the pad. */
public final class Disks {
    private Disks() {}

    private static void line(Consumer<Component> lines, Component text) { lines.accept(text.copy().withStyle(ChatFormatting.GRAY)); }

    public static final class World extends Item {
        World(Properties properties) { super(properties.stacksTo(1)); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Pocket p = stack.get(Pockets.WORLD.get());
            if (p == null) { line(lines, Text.of("world_disk.blank")); return; }
            line(lines, Text.of("world_disk.holds", p.width(), p.depth(), p.height(), Text.count(p.blocks())));
            line(lines, Text.of("world_disk.needs", Text.count(p.qubits()), Text.size(p.ramMb() * 1_000), Text.count(p.running())));
            int first = stack.getOrDefault(Pockets.PRIORITY.get(), 0);
            if (first != 0) line(lines, Text.of("world_disk.priority", first));
        }
    }

    public static final class Ore extends Item {
        Ore(Properties properties) { super(properties.stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            line(lines, Text.of("ore_disk.tip"));
        }
    }

    public static final class Liquid extends Item {
        Liquid(Properties properties) { super(properties.stacksTo(1)); }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
        private InteractionResult used(Level level, Player player, InteractionHand hand) {
            BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            BlockPos at = hit.getBlockPos();
            if (hit.getType() != HitResult.Type.BLOCK || level.getFluidState(at).isEmpty()) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer to)) return InteractionResult.SUCCESS;
            Fluid fluid = level.getFluidState(at).getType();
            boolean may = level.getFluidState(at).is(Pockets.PAD_FLUIDS);
            if (may) player.getItemInHand(hand).set(Pockets.FLUID.get(), BuiltInRegistries.FLUID.getKey(fluid));
            to.displayClientMessage(Text.of(may ? "fluid_disk.set" : "fluid_disk.refused", name(fluid)), true);
            return InteractionResult.SUCCESS;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Fluid f = fluid(stack);
            line(lines, f == null ? Text.of("fluid_disk.blank") : Text.of("fluid_disk.holds", name(f)));
        }
    }

    private static Component name(Fluid fluid) { return fluid.defaultFluidState().createLegacyBlock().getBlock().getName(); }

    /** The fluid a fluid disk is set to, or null. */
    static @Nullable Fluid fluid(ItemStack disk) {
        ResourceLocation id = disk.get(Pockets.FLUID.get());
        return id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
    }
}

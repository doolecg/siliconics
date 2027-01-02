package dev.siliconics.pocket;

import dev.siliconics.core.Maths;
import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Results;
import dev.siliconics.platform.Platform;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import dev.siliconics.mc.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

/** The disks a world loader takes: one holds a world, the others say what it does on its pad. */
public final class Disks {
    private Disks() {}

    private static void line(Consumer<Component> lines, Component text) { lines.accept(text.copy().withStyle(ChatFormatting.GRAY)); }

    public static final class World extends Item {
        World(Properties properties) { super(properties.stacksTo(1)); }

        @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Pocket p = stack.get(Pockets.WORLD.get());
            if (p == null) { line(lines, Text.of("world_disk.blank")); return; }
            line(lines, Text.of("world_disk.holds", p.width(), p.depth(), p.height(), Text.count(p.blocks())));
            line(lines, Text.of("world_disk.needs", Text.count(p.qubits()), Text.size(p.ramMb() * 1_000), Text.count(p.running())));
            int first = stack.getOrDefault(Pockets.PRIORITY.get(), 0);
            if (first != 0) line(lines, Text.of("world_disk.priority", first));
        }
    }

    /** A disk that is set by using it on something. Sneaking and using it in the air takes that off again. */
    private abstract static class Set extends HandTool {
        private final Supplier<? extends DataComponentType<?>> what;
        private final String cleared;
        Set(Properties properties, Supplier<? extends DataComponentType<?>> what, String cleared) { super(properties.stacksTo(1)); this.what = what; this.cleared = cleared; }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
        private InteractionResult used(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            // A click on a block that did not react comes here too.
            if (!player.isSecondaryUseActive() || !stack.has(what.get()) || getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE).getType() == HitResult.Type.BLOCK) return InteractionResult.PASS;
            if (player instanceof ServerPlayer to) {
                stack.remove(what.get());
                to.displayClientMessage(Text.of(cleared), true);
            }
            return InteractionResult.SUCCESS;
        }
    }

    /** Redstone ore reacts to a click itself, so this has to act before the block does. */
    public static final class Ore extends Set {
        Ore(Properties properties) { super(properties, () -> Pockets.ORE.get(), "ore_disk.cleared"); }

        @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
            // A chest or a machine is there to be opened.
            if (context.getLevel().getBlockEntity(context.getClickedPos()) != null) return InteractionResult.PASS;
            if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
            Block block = context.getLevel().getBlockState(context.getClickedPos()).getBlock();
            boolean may = PadOre.mix(player.level().registryAccess()).has(block);
            if (may) stack.set(Pockets.ORE.get(), BuiltInRegistries.BLOCK.getKey(block));
            player.displayClientMessage(Text.of(may ? "ore_disk.set" : "ore_disk.refused", block.getName()), true);
            return InteractionResult.SUCCESS;
        }

        @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            line(lines, Text.of("ore_disk.tip"));
            Block ore = ore(stack);
            if (ore == null) { super.appendHoverText(stack, context, tooltip, flag); return; }
            line(lines, Text.of("ore_disk.set", ore.getName()));
            line(lines, Text.of("loader.qubits", qubits(stack)));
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

        @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Fluid f = fluid(stack);
            line(lines, f == null ? Text.of("fluid_disk.blank") : Text.of("fluid_disk.holds", name(f)));
        }
    }

    public static final class Growth extends Item {
        Growth(Properties properties) { super(properties.stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            line(lines, Text.of("growth_disk.tip"));
            line(lines, Text.of("loader.qubits", qubits(stack)));
        }
    }

    /** Used on a loader it notes its place, so it has to act before the screen of the loader opens. */
    public static final class Jump extends Set {
        Jump(Properties properties) { super(properties, () -> Pockets.JUMP.get(), "jump_disk.cleared"); }

        @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
            if (!(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof WorldLoader loader)) return InteractionResult.PASS;
            if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
            ServerLevel level = (ServerLevel) context.getLevel();
            BlockPos at = loader.getBlockPos();
            if (level.dimension().equals(Pockets.LEVEL)) player.displayClientMessage(Text.of("loader.jump_in_world"), true);
            else if (!player.mayInteract(level, at) || !loader.allows(player, Right.MANAGE)) player.displayClientMessage(Component.translatable("siliconics.refused.manage"), true);
            else {
                stack.set(Pockets.JUMP.get(), GlobalPos.of(level.dimension(), at));
                player.displayClientMessage(Text.of("jump_disk.set", at.getX(), at.getY(), at.getZ()), true);
            }
            return InteractionResult.SUCCESS;
        }

        @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            GlobalPos to = stack.get(Pockets.JUMP.get());
            if (to == null) super.appendHoverText(stack, context, tooltip, flag);
            else line(lines, Text.of("jump_disk.holds", to.pos().getX(), to.pos().getY(), to.pos().getZ(), name(to.dimension())));
        }
    }

    public static final class Mob extends Item {
        Mob(Properties properties) { super(properties.stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            EntityType<?> kind = mob(stack);
            if (kind == null) { line(lines, Text.of("mob_disk.blank")); return; }
            line(lines, Text.of("mob_disk.holds", kind.getDescription()));
            line(lines, Text.of("loader.qubits", qubits(stack)));
        }
    }
    /** A mob disk is set before the mob reacts, or the player would ride the horse. */
    static InteractionResult usedOn(Player player, Entity entity, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(Pockets.MOB_DISK.get()) || !(entity instanceof LivingEntity)) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer to)) return InteractionResult.SUCCESS;
        EntityType<?> kind = entity.getType();
        boolean may = entity instanceof net.minecraft.world.entity.Mob && kind.canSummon() && !kind.builtInRegistryHolder().is(Pockets.NOT_ON_PAD);
        if (may) stack.set(Pockets.MOB.get(), BuiltInRegistries.ENTITY_TYPE.getKey(kind));
        to.displayClientMessage(Text.of(may ? "mob_disk.set" : "mob_disk.refused", kind.getDescription()), true);
        return InteractionResult.SUCCESS;
    }

    /** The game itself has no names for dimensions. */
    private static Component name(ResourceKey<Level> dimension) {
        ResourceLocation id = dimension.location();
        return Component.translatableWithFallback("dimension." + id.getNamespace() + "." + id.getPath(), id.getPath());
    }
    private static Component name(Fluid fluid) { return Platform.GET.fluidName(fluid, DataComponentPatch.EMPTY); }

    /** The ore an ore disk favours, or null if it has none or its mod is gone. */
    static @Nullable Block ore(ItemStack disk) {
        ResourceLocation id = disk.get(Pockets.ORE.get());
        return id == null ? null : BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
    }
    /** The kind a mob disk makes, or null if it is not set or its mod is gone. */
    static @Nullable EntityType<?> mob(ItemStack disk) {
        ResourceLocation id = disk.get(Pockets.MOB.get());
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }
    /** Whether a loader works on its pad with this disk for as long as it lies in it. */
    public static boolean works(ItemStack disk) {
        return disk.is(Pockets.ORE_DISK.get()) || disk.is(Pockets.FLUID_DISK.get()) || disk.is(Pockets.GROWTH_DISK.get()) || disk.is(Pockets.JUMP_DISK.get()) || disk.is(Pockets.MOB_DISK.get());
    }
    /** How many qubits one press of a button changes, and what a disk that works with nothing but qubits starts at. */
    public static final int STEP = 16;
    /** Whether the player chooses how many qubits this disk holds. */
    public static boolean tunes(ItemStack disk) { return ore(disk) != null || disk.is(Pockets.GROWTH_DISK.get()) || mob(disk) != null; }
    private static int least(ItemStack disk) { return disk.is(Pockets.ORE_DISK.get()) ? 0 : STEP; }
    /** The qubits this disk makes a pad hold. */
    public static int qubits(ItemStack disk) {
        if (disk.is(Pockets.JUMP_DISK.get())) return Pockets.JUMP_QUBITS.get();
        return tunes(disk) ? hold(disk, disk.getOrDefault(Pockets.PAD_QUBITS.get(), least(disk))) : 0;
    }
    /** What a press of a button with this step would set it to. */
    public static int next(ItemStack disk, int by) { return hold(disk, qubits(disk) + by); }
    /** What a disk that holds qubits is set to, or null. */
    public static @Nullable Component set(ItemStack disk) {
        if ((Object) ore(disk) instanceof Block ore) return ore.getName();
        if (disk.is(Pockets.GROWTH_DISK.get())) return Text.of("loader.plants");
        if ((Object) disk.get(Pockets.JUMP.get()) instanceof GlobalPos to) return name(to.dimension());
        return (Object) mob(disk) instanceof EntityType<?> kind ? kind.getDescription() : null;
    }
    static int hold(ItemStack disk, int qubits) {
        int most = Pockets.PAD_MOST_QUBITS.get();
        return Maths.clamp(qubits, Math.min(least(disk), most), most);
    }

    /** The fluid a fluid disk is set to, or null. */
    static @Nullable Fluid fluid(ItemStack disk) {
        ResourceLocation id = disk.get(Pockets.FLUID.get());
        return id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
    }
}

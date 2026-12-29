package dev.siliconics.pocket;

import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.ClipContext;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.EntityType;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.HitResult;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.mc.UseOnContext;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The disks a world loader takes: one holds a world, the others say what it does on its pad. */
public final class Disks {
    private Disks() {}

    private static void line(Consumer<Component> lines, Component text) { lines.accept(text.copy().withStyle(TextFormatting.GRAY)); }

    public static final class World extends BaseItem {
        World(ItemProperties properties) { super(properties.stacksTo(1)); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Pocket p = Stacks.get(stack, Pockets.WORLD.get());
            if (p == null) { line(lines, Text.of("world_disk.blank")); return; }
            line(lines, Text.of("world_disk.holds", p.width(), p.depth(), p.height(), Text.count(p.blocks())));
            line(lines, Text.of("world_disk.needs", Text.count(p.qubits()), Text.size(p.ramMb() * 1_000), Text.count(p.running())));
            int first = Stacks.getOrDefault(stack, Pockets.PRIORITY.get(), 0);
            if (first != 0) line(lines, Text.of("world_disk.priority", first));
        }
    }

    /** A disk that is set by using it on something. Sneaking and using it in the air takes that off again. */
    private abstract static class Set extends HandTool {
        private final Supplier<? extends DataComponentType<?>> what;
        private final String cleared;
        Set(ItemProperties properties, Supplier<? extends DataComponentType<?>> what, String cleared) { super(properties.stacksTo(1)); this.what = what; this.cleared = cleared; }

        @Override public InteractionResultHolder<ItemStack> use(net.minecraft.world.World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
        private EnumActionResult used(net.minecraft.world.World level, EntityPlayer player, EnumHand hand) {
            ItemStack stack = player.getHeldItem(hand);
            // A click on a block that did not react comes here too.
            if (!player.isSneaking() || !Stacks.has(stack, what.get()) || Stacks.lookingAt(level, player, ClipContext.Fluid.NONE).getType() == HitResult.Type.BLOCK) return EnumActionResult.PASS;
            if (player instanceof EntityPlayerMP to) {
                Stacks.remove(stack, what.get());
                Players.displayClientMessage(to, Text.of(cleared), true);
            }
            return EnumActionResult.SUCCESS;
        }
    }

    /** Redstone ore reacts to a click itself, so this has to act before the block does. */
    public static final class Ore extends Set {
        Ore(ItemProperties properties) { super(properties, () -> Pockets.ORE.get(), "ore_disk.cleared"); }

        @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
            // A chest or a machine is there to be opened.
            if (context.getLevel().getTileEntity(context.getClickedPos()) != null) return EnumActionResult.PASS;
            if (!(context.getPlayer() instanceof EntityPlayerMP player)) return EnumActionResult.SUCCESS;
            IBlockState block = context.getLevel().getBlockState(context.getClickedPos());
            boolean may = PadOre.mix(Entities.registryAccess(player)).has(block);
            if (may) Stacks.set(stack, Pockets.ORE.get(), States.id(block));
            Players.displayClientMessage(player, Text.of(may ? "ore_disk.set" : "ore_disk.refused", States.getName(block)), true);
            return EnumActionResult.SUCCESS;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            line(lines, Text.of("ore_disk.tip"));
            IBlockState ore = ore(stack);
            if (ore == null) { super.appendHoverText(stack, context, tooltip, flag); return; }
            line(lines, Text.of("ore_disk.set", States.getName(ore)));
            line(lines, Text.of("loader.qubits", qubits(stack)));
        }
    }


    public static final class Liquid extends BaseItem {
        Liquid(ItemProperties properties) { super(properties.stacksTo(1)); }

        @Override public InteractionResultHolder<ItemStack> use(net.minecraft.world.World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
        private EnumActionResult used(net.minecraft.world.World level, EntityPlayer player, EnumHand hand) {
            BlockHitResult hit = Stacks.lookingAt(level, player, ClipContext.Fluid.SOURCE_ONLY);
            BlockPos at = hit.getBlockPos();
            if (hit.getType() != HitResult.Type.BLOCK || Levels.getFluidState(level, at).isEmpty()) return EnumActionResult.PASS;
            if (!(player instanceof EntityPlayerMP to)) return EnumActionResult.SUCCESS;
            Fluid fluid = Levels.getFluidState(level, at).getType();
            boolean may = Levels.getFluidState(level, at).is(Pockets.PAD_FLUIDS);
            if (may) Stacks.set(player.getHeldItem(hand), Pockets.FLUID.get(), BuiltInRegistries.FLUID.getKey(fluid));
            Players.displayClientMessage(to, Text.of(may ? "fluid_disk.set" : "fluid_disk.refused", name(fluid)), true);
            return EnumActionResult.SUCCESS;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            Fluid f = fluid(stack);
            line(lines, f == null ? Text.of("fluid_disk.blank") : Text.of("fluid_disk.holds", name(f)));
        }
    }

    public static final class Growth extends BaseItem {
        Growth(ItemProperties properties) { super(properties.stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            line(lines, Text.of("growth_disk.tip"));
            line(lines, Text.of("loader.qubits", qubits(stack)));
        }
    }

    /** Used on a loader it notes its place, so it has to act before the screen of the loader opens. */
    public static final class Jump extends Set {
        Jump(ItemProperties properties) { super(properties, () -> Pockets.JUMP.get(), "jump_disk.cleared"); }

        @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
            if (!(context.getLevel().getTileEntity(context.getClickedPos()) instanceof WorldLoader loader)) return EnumActionResult.PASS;
            if (!(context.getPlayer() instanceof EntityPlayerMP player)) return EnumActionResult.SUCCESS;
            WorldServer level = (WorldServer) context.getLevel();
            BlockPos at = loader.getPos();
            if (Levels.dimension(level).equals(Pockets.LEVEL)) Players.displayClientMessage(player, Text.of("loader.jump_in_world"), true);
            else if (!Players.mayInteract(player, level, at) || !loader.allows(player, Right.MANAGE)) Players.displayClientMessage(player, Component.translatable("siliconics.refused.manage"), true);
            else {
                Stacks.set(stack, Pockets.JUMP.get(), GlobalPos.of(Levels.dimension(level), at));
                Players.displayClientMessage(player, Text.of("jump_disk.set", at.getX(), at.getY(), at.getZ()), true);
            }
            return EnumActionResult.SUCCESS;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            GlobalPos to = Stacks.get(stack, Pockets.JUMP.get());
            if (to == null) super.appendHoverText(stack, context, tooltip, flag);
            else line(lines, Text.of("jump_disk.holds", to.pos().getX(), to.pos().getY(), to.pos().getZ(), name(to.dimension())));
        }
    }

    public static final class Mob extends BaseItem {
        Mob(ItemProperties properties) { super(properties.stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            Consumer<Component> lines = tooltip::add;
            EntityType<?> kind = mob(stack);
            if (kind == null) { line(lines, Text.of("mob_disk.blank")); return; }
            line(lines, Text.of("mob_disk.holds", kind.getDescription()));
            line(lines, Text.of("loader.qubits", qubits(stack)));
        }
    }
    /** A mob disk is set before the mob reacts, or the player would ride the horse. */
    static EnumActionResult usedOn(EntityPlayer player, Entity entity, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!Stacks.is(stack, Pockets.MOB_DISK.get()) || !(entity instanceof EntityLivingBase)) return EnumActionResult.PASS;
        if (!(player instanceof EntityPlayerMP to)) return EnumActionResult.SUCCESS;
        EntityType<?> kind = Entities.getType(entity);
        boolean may = entity instanceof EntityLiving && kind.canSummon() && !kind.builtInRegistryHolder().is(Pockets.NOT_ON_PAD);
        if (may) Stacks.set(stack, Pockets.MOB.get(), BuiltInRegistries.ENTITY_TYPE.getKey(kind));
        Players.displayClientMessage(to, Text.of(may ? "mob_disk.set" : "mob_disk.refused", kind.getDescription()), true);
        return EnumActionResult.SUCCESS;
    }

    /** The game itself has no names for dimensions. */
    private static Component name(ResourceKey<net.minecraft.world.World> dimension) {
        ResourceLocation id = dimension.location();
        return Component.translatableWithFallback("dimension." + id.getNamespace() + "." + id.getPath(), id.getPath());
    }
    private static Component name(Fluid fluid) { return fluid.getName(); }

    /** The ore an ore disk favours, or null if it has none or its mod is gone. */
    static @Nullable IBlockState ore(ItemStack disk) {
        ResourceLocation id = Stacks.get(disk, Pockets.ORE.get());
        return id == null ? null : States.byId(id);
    }
    /** The kind a mob disk makes, or null if it is not set or its mod is gone. */
    static @Nullable EntityType<?> mob(ItemStack disk) {
        ResourceLocation id = Stacks.get(disk, Pockets.MOB.get());
        return id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
    }
    /** Whether a loader works on its pad with this disk for as long as it lies in it. */
    public static boolean works(ItemStack disk) {
        return Stacks.is(disk, Pockets.ORE_DISK.get()) || Stacks.is(disk, Pockets.FLUID_DISK.get()) || Stacks.is(disk, Pockets.GROWTH_DISK.get()) || Stacks.is(disk, Pockets.JUMP_DISK.get()) || Stacks.is(disk, Pockets.MOB_DISK.get());
    }
    /** How many qubits one press of a button changes, and what a disk that works with nothing but qubits starts at. */
    public static final int STEP = 16;
    /** Whether the player chooses how many qubits this disk holds. */
    public static boolean tunes(ItemStack disk) { return ore(disk) != null || Stacks.is(disk, Pockets.GROWTH_DISK.get()) || mob(disk) != null; }
    private static int least(ItemStack disk) { return Stacks.is(disk, Pockets.ORE_DISK.get()) ? 0 : STEP; }
    /** The qubits this disk makes a pad hold. */
    public static int qubits(ItemStack disk) {
        if (Stacks.is(disk, Pockets.JUMP_DISK.get())) return Pockets.JUMP_QUBITS.get();
        return tunes(disk) ? hold(disk, Stacks.getOrDefault(disk, Pockets.PAD_QUBITS.get(), least(disk))) : 0;
    }
    /** What a press of a button with this step would set it to. */
    public static int next(ItemStack disk, int by) { return hold(disk, qubits(disk) + by); }
    /** What a disk that holds qubits is set to, or null. */
    public static @Nullable Component set(ItemStack disk) {
        if (ore(disk) instanceof Block ore) return States.getName(ore);
        if (Stacks.is(disk, Pockets.GROWTH_DISK.get())) return Text.of("loader.plants");
        if (Stacks.get(disk, Pockets.JUMP.get()) instanceof GlobalPos to) return name(to.dimension());
        return mob(disk) instanceof EntityType<?> kind ? kind.getDescription() : null;
    }
    static int hold(ItemStack disk, int qubits) {
        int most = Pockets.PAD_MOST_QUBITS.get();
        return Math.clamp(qubits, Math.min(least(disk), most), most);
    }

    /** The fluid a fluid disk is set to, or null. */
    static @Nullable Fluid fluid(ItemStack disk) {
        ResourceLocation id = Stacks.get(disk, Pockets.FLUID.get());
        return id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
    }
}

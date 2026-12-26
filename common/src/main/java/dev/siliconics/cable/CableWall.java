package dev.siliconics.cable;

import dev.siliconics.Siliconics;
import dev.siliconics.block.ModelBox;
import dev.siliconics.block.ModelBox.Face;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Places;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.mc.TagValueOutput;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.platform.Platform;
import dev.siliconics.security.Protection;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** The steel frame in a wall that cables go through, and the full block it is made to look like. */
public final class CableWall {
    private CableWall() {}

    private static final TagKey<Block> WITH_DATA = TagKey.create(Registries.BLOCK, Siliconics.id("cover_with_data"));

    static final String TEXTURE = "block/cable_cover_block";
    /** Of the frame where cables come out: the room it leaves round them, how wide its rim is and how far that stands out. */
    private static final double ROOM = .6, RIM = 1, DEEP = 1, BACK = .3;

    /** What a frame looks like after a click with this item, or null if the item is no full block or one with contents. A log keeps the direction it would be placed in. */
    public static @Nullable BlockState look(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof BlockItem item)) return null;
        BlockState placed = item.getBlock().getStateForPlacement(new BlockPlaceContext(player, hand, stack, hit)), look = placed == null ? item.getBlock().defaultBlockState() : placed;
        boolean fits = look.getRenderShape() == RenderShape.MODEL && (!look.hasBlockEntity() || look.is(WITH_DATA)) && !(look.getBlock() instanceof CableBlock) && Block.isShapeFullBlock(look.getCollisionShape(level, pos));
        return fits ? look : null;
    }

    /** Whether the player may put a frame here, take it off or change its look. */
    public static boolean may(ServerPlayer player, CableEntity cable) { return player.mayInteract(player.level(), cable.getBlockPos()) && Protection.mayRewire(player, cable); }

    /** Makes a frame look like a block, which is used up. The one it looked like before comes back. */
    public static boolean disguise(ServerPlayer player, CableEntity cable, ItemStack stack, BlockState look) {
        if (!may(player, cable)) return false;
        Level level = player.level();
        CompoundTag data = null;
        if (look.hasBlockEntity()) {
            if (!look.is(WITH_DATA) || stack.has(DataComponents.BLOCK_ENTITY_DATA) || stack.has(DataComponents.CONTAINER)
                    || stack.has(DataComponents.CONTAINER_LOOT)) return false;
            BlockEntity entity = ((EntityBlock) look.getBlock()).newBlockEntity(cable.getBlockPos(), look);
            if (entity == null || entity instanceof Container || entity instanceof DeviceHost || Platform.GET.holdsResources(level, entity)) return false;
            look = Platform.GET.applyCoverItem(level, entity, stack);
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            out.store("item", ItemStack.CODEC, stack.copyWithCount(1));
            out.store("entity", CompoundTag.CODEC, entity.saveWithoutMetadata(level.registryAccess()));
            data = out.buildResult();
        }
        ItemStack old = cable.coverStack(), material = cable.coverMaterialStack();
        cable.cover(look, data);
        if (!player.isCreative()) {
            stack.shrink(1);
            if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old);
            if (!material.isEmpty()) player.getInventory().placeItemBackInInventory(material);
        }
        SoundType sounds = look.getSoundType();
        player.level().playSound(null, cable.getBlockPos(), sounds.getPlaceSound(), SoundSource.BLOCKS, (sounds.getVolume() + 1) / 2, sounds.getPitch() * 0.8f);
        return true;
    }

    static boolean applyMaterial(ServerPlayer player, CableEntity cable, ItemStack stack, InteractionHand hand, BlockHitResult hit) {
        BlockState cover = cable.cover();
        CompoundTag data = cable.coverData();
        if (cover == null || data == null || data.getBoolean("has_material") || !may(player, cable)) return false;
        var entity = Platform.GET.applyCopycatMaterial(player, cable.getBlockPos(), cover, data.getCompound("entity"), stack, hand, hit);
        if (entity == null) return false;
        CompoundTag updated = data.copy();
        updated.put("entity", entity);
        updated.putBoolean("has_material", true);
        if (!player.isCreative()) {
            updated.put("material", stack.copyWithCount(1).save(player.registryAccess()));
            stack.shrink(1);
        }
        cable.cover(cover, updated);
        return true;
    }

    static @Nullable BlockEntity renderEntity(Level level, BlockPos pos, BlockState look, CompoundTag data) {
        if (!(look.getBlock() instanceof EntityBlock block)) return null;
        if (!data.contains("entity", net.minecraft.nbt.Tag.TAG_COMPOUND)) return null;
        BlockEntity entity = block.newBlockEntity(pos, look);
        if (entity != null) {
            entity.loadWithComponents(data.getCompound("entity"), level.registryAccess());
            entity.setLevel(level);
        }
        return entity;
    }

    /** A thin steel frame round everything that goes on through one side, with a dark inside. It is as large as the bundle needs. */
    static void collar(List<Strand> strands, Side side, List<ModelBox> out) {
        double[] low = {16, 16, 16}, high = {0, 0, 0};
        boolean any = false;
        for (Strand s : strands) {
            if (!s.passes(side)) continue;
            any = true;
            double[] at = Places.point(s.place());
            for (int q = 0; q < 3; q++) {
                low[q] = Math.min(low[q], at[q] - s.type().radius - ROOM);
                high[q] = Math.max(high[q], at[q] + s.type().radius + ROOM);
            }
        }
        if (!any) return;
        int axis = side.axis(), u = (axis + 1) % 3, v = (axis + 2) % 3;
        double face = side.sign() > 0 ? 16 : 0;
        out.add(box(axis, face, face + BACK * side.sign(), u, low[u], high[u], v, low[v], high[v], Map.of(side, new Face("block/part/dark", new ModelBox.Uv(4, 4, 8, 8), 0, false))));
        double front = face + DEEP * side.sign();
        Map<Side, Face> steel = ModelBox.all(new Face(StrandLook.RIM_TEXTURE));
        out.add(box(axis, face, front, u, low[u] - RIM, high[u] + RIM, v, low[v] - RIM, low[v], steel));
        out.add(box(axis, face, front, u, low[u] - RIM, high[u] + RIM, v, high[v], high[v] + RIM, steel));
        out.add(box(axis, face, front, u, low[u] - RIM, low[u], v, low[v], high[v], steel));
        out.add(box(axis, face, front, u, high[u], high[u] + RIM, v, low[v], high[v], steel));
    }
    private static ModelBox box(int axis, double from, double to, int u, double u0, double u1, int v, double v0, double v1, Map<Side, Face> faces) {
        double[] a = new double[3], b = new double[3];
        a[axis] = Math.min(from, to); b[axis] = Math.max(from, to);
        a[u] = u0; b[u] = u1;
        a[v] = v0; b[v] = v1;
        return new ModelBox(a[0], a[1], a[2], b[0], b[1], b[2], null, faces);
    }
}

package dev.siliconics.cable;

import dev.siliconics.Siliconics;
import dev.siliconics.block.ModelBox.Face;
import dev.siliconics.block.ModelBox;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Places;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockPlaceContext;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.RenderShape;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TagKey;
import dev.siliconics.mc.TagValueOutput;
import dev.siliconics.mc.Tiles;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.platform.Platform;
import dev.siliconics.security.Protection;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import org.jspecify.annotations.Nullable;

/** The steel frame in a wall that cables go through, and the full block it is made to look like. */
public final class CableWall {
    private CableWall() {}

    private static final TagKey<Block> WITH_DATA = TagKey.create(Registries.BLOCK, Siliconics.id("cover_with_data"));

    static final String TEXTURE = "block/cable_cover_block";
    /** Of the frame where cables come out: the room it leaves round them, how wide its rim is and how far that stands out. */
    private static final double ROOM = .6, RIM = 1, DEEP = 1, BACK = .3;

    /** What a frame looks like after a click with this item, or null if the item is no full block or one with contents. A log keeps the direction it would be placed in. */
    public static @Nullable IBlockState look(ItemStack stack, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof ItemBlock item)) return null;
        IBlockState placed = States.placed(item.getBlock(), new BlockPlaceContext(player, hand, stack, hit), stack), look = placed == null ? item.getBlock().getDefaultState() : placed;
        boolean fits = States.getRenderShape(look) == RenderShape.MODEL && (!States.hasBlockEntity(look) || States.is(look, WITH_DATA)) && !(look.getBlock() instanceof CableBlock) && States.isShapeFullBlock(States.getCollisionShape(look, level, pos));
        return fits ? look : null;
    }

    /** Whether the player may put a frame here, take it off or change its look. */
    public static boolean may(EntityPlayerMP player, CableEntity cable) { return Players.mayInteract(player, player.world, cable.getPos()) && Protection.mayRewire(player, cable); }

    /** Makes a frame look like a block, which is used up. The one it looked like before comes back. */
    public static boolean disguise(EntityPlayerMP player, CableEntity cable, ItemStack stack, IBlockState look) {
        if (!may(player, cable)) return false;
        World level = player.world;
        NBTTagCompound data = null;
        if (States.hasBlockEntity(look)) {
            if (!States.is(look, WITH_DATA) || Stacks.has(stack, DataComponents.BLOCK_ENTITY_DATA) || Stacks.has(stack, DataComponents.CONTAINER)
                    || Stacks.has(stack, DataComponents.CONTAINER_LOOT)) return false;
            TileEntity entity = look.getBlock().createTileEntity(level, look);
            if (entity == null || entity instanceof IInventory || entity instanceof DeviceHost || Platform.GET.holdsResources(level, entity)) return false;
            look = Platform.GET.applyCoverItem(level, entity, stack);
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, Levels.registryAccess(level));
            out.store("item", GameCodecs.STACK, Stacks.copyWithCount(stack, 1));
            out.store("entity", GameCodecs.TAG, Tiles.saveWithoutMetadata(entity, Levels.registryAccess(level)));
            data = out.buildResult();
        }
        ItemStack old = cable.coverStack(), material = cable.coverMaterialStack();
        cable.cover(look, data);
        if (!player.isCreative()) {
            stack.shrink(1);
            if (!old.isEmpty()) Players.giveBack(player.inventory, old);
            if (!material.isEmpty()) Players.giveBack(player.inventory, material);
        }
        SoundType sounds = States.getSoundType(look);
        Levels.playSound(player.world, null, cable.getPos(), sounds.getPlaceSound(), SoundCategory.BLOCKS, (sounds.getVolume() + 1) / 2, sounds.getPitch() * 0.8f);
        return true;
    }

    static boolean applyMaterial(EntityPlayerMP player, CableEntity cable, ItemStack stack, EnumHand hand, BlockHitResult hit) {
        IBlockState cover = cable.cover();
        NBTTagCompound data = cable.coverData();
        if (cover == null || data == null || data.getBoolean("has_material") || !may(player, cable)) return false;
        var entity = Platform.GET.applyCopycatMaterial(player, cable.getPos(), cover, data.getCompoundTag("entity"), stack, hand, hit);
        if (entity == null) return false;
        NBTTagCompound updated = data.copy();
        updated.setTag("entity", entity);
        updated.setBoolean("has_material", true);
        if (!player.isCreative()) {
            updated.setTag("material", Stacks.save(Stacks.copyWithCount(stack, 1), Entities.registryAccess(player)));
            stack.shrink(1);
        }
        cable.cover(cover, updated);
        return true;
    }

    static @Nullable TileEntity renderEntity(World level, BlockPos pos, IBlockState look, NBTTagCompound data) {
        if (!States.hasBlockEntity(look)) return null;
        if (!data.hasKey("entity", Constants.NBT.TAG_COMPOUND)) return null;
        TileEntity entity = look.getBlock().createTileEntity(level, look);
        if (entity != null) {
            entity.setPos(pos);
            Tiles.loadWithComponents(entity, data.getCompoundTag("entity"), Levels.registryAccess(level));
            entity.setWorld(level);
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

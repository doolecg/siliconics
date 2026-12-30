package dev.siliconics.test;

import dev.siliconics.mc.DimensionDataStorage;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.EntityType;
import dev.siliconics.mc.Flat;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import dev.siliconics.tank.Tanks;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;
import net.minecraft.world.MinecraftException;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.storage.RegionFileCache;
import net.minecraft.world.storage.ISaveHandler;
import net.minecraft.world.storage.MapStorage;
import net.minecraftforge.common.ForgeChunkManager;
import org.jspecify.annotations.Nullable;

/** What tests do to players and things, where newer versions have a method for it. */
final class Acts {
    private Acts() {}

    static void move(Entity e, Vec3d to) { move(e, to.x, to.y, to.z); }
    static void move(Entity e, double x, double y, double z) {
        e.setPosition(x, y, z);
        // Without a game behind them nothing else says which chunk a player is in.
        if (e instanceof EntityPlayerMP p) p.getServerWorld().getMinecraftServer().getPlayerList().serverUpdateMovingPlayer(p);
    }
    /** The middle of the floor of a block. */
    static Vec3d floor(BlockPos at) { return new Vec3d(at.getX() + 0.5, at.getY(), at.getZ() + 0.5); }
    static void look(EntityPlayer p, Vec3d at) {
        Vec3d way = at.subtract(p.getPositionEyes(1));
        p.rotationPitch = MathHelper.wrapDegrees((float) -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z))));
        p.rotationYaw = p.rotationYawHead = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
        p.prevRotationPitch = p.rotationPitch;
        p.prevRotationYaw = p.prevRotationYawHead = p.rotationYaw;
    }
    /** Uses a stack in the air. */
    static void use(ItemStack stack, World level, EntityPlayer p, EnumHand hand) { stack.useItemRightClick(level, p, hand); }
    static ItemStack worn(ItemStack stack, int damage) { stack.setItemDamage(damage); return stack; }
    static void leave(EntityPlayerMP p) { p.getServerWorld().getMinecraftServer().getPlayerList().playerLoggedOut(p); }

    // ------------------------------------------------------------------ land and files
    private static final Map<World, ForgeChunkManager.Ticket> TICKETS = new HashMap<>();
    /** Keeps a chunk loaded, or no longer. */
    static void force(WorldServer level, ChunkPos chunk, boolean on) {
        ForgeChunkManager.Ticket ticket = TICKETS.computeIfAbsent(level, w -> ForgeChunkManager.requestTicket(TestRunner.instance, w, ForgeChunkManager.Type.NORMAL));
        if (on) ForgeChunkManager.forceChunk(ticket, chunk); else ForgeChunkManager.unforceChunk(ticket, chunk);
    }
    static void rain(WorldServer level, boolean on) {
        level.getWorldInfo().setRaining(on);
        level.rainingStrength = level.prevRainingStrength = on ? 1 : 0;
    }
    static void biome(WorldServer level, BlockPos from, BlockPos to, Biome biome) {
        for (BlockPos at : BlockPos.getAllInBoxMutable(from, to)) level.getChunk(at).getBiomeArray()[(at.getZ() & 15) << 4 | at.getX() & 15] = (byte) Biome.getIdForBiome(biome);
    }
    /** What the region file holds of the chunk of this block, or null. */
    static @Nullable NBTTagCompound saved(WorldServer level, BlockPos at) {
        try (DataInputStream in = RegionFileCache.getChunkInputStream(level.getChunkSaveLocation(), at.getX() >> 4, at.getZ() >> 4)) {
            return in == null ? null : CompressedStreamTools.read(in).getCompoundTag("Level");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
    /** Writes a world as /save-all does. */
    static void save(WorldServer level) {
        try {
            level.saveAllChunks(true, null);
        } catch (MinecraftException e) {
            throw new IllegalStateException(e);
        }
    }
    /** The saved files in a folder, read anew as after a restart. */
    static DimensionDataStorage files(Path folder) {
        return new DimensionDataStorage(new MapStorage((ISaveHandler) Proxy.newProxyInstance(Acts.class.getClassLoader(), new Class<?>[] {ISaveHandler.class}, (p, method, args) -> {
            if (args == null || args.length != 1 || !(args[0] instanceof String name)) throw new UnsupportedOperationException(method.getName());
            return folder.resolve(name + ".dat").toFile();
        })));
    }
    private static final ResKey WATER = ResKey.fluid("minecraft:water");
    /** A tank of the mod with this much water, where newer versions would use a cauldron. */
    static void tank(WorldServer level, BlockPos at, long water) {
        level.setBlockState(at, Tanks.TANK.get().getDefaultState(), 3);
        if (water > 0) Platform.GET.neighbour(level, at, EnumFacing.UP).fluids().insert(WATER, water, true);
    }
    static long water(WorldServer level, BlockPos at) { return Platform.GET.neighbour(level, at, EnumFacing.UP).fluids().count(WATER); }
    static void dropSlot(NBTTagList items, int slot) { for (int i = items.tagCount() - 1; i >= 0; i--) if (items.getCompoundTagAt(i).getInteger("Slot") == slot) items.removeTag(i); }

    // ------------------------------------------------------------------ things
    static long count(IInventory box, String item) {
        long n = 0;
        for (int i = 0; i < box.getSizeInventory(); i++) if (Flat.is(box.getStackInSlot(i), item)) n += box.getStackInSlot(i).getCount();
        return n;
    }
    static boolean hasWords(String key) { return I18n.canTranslate(key); }

    static final EntityType<?> COW = kind("cow"), HORSE = kind("horse"), VILLAGER = kind("villager"), ZOMBIE = kind("zombie"), IRON_GOLEM = kind("villager_golem"), ARMOR_STAND = kind("armor_stand");
    private static EntityType<?> kind(String id) { return new EntityType<>(new ResourceLocation(id)); }
    static List<Entity> living(World level, EntityType<?> kind, AxisAlignedBB in) { return level.getEntitiesWithinAABB(Entity.class, in, e -> e.isEntityAlive() && kind.equals(Entities.getType(e))); }
}

package dev.siliconics.forge;

import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.util.Constants;

/**
 * Chunks kept loaded, each for the blocks that asked. Forge counts tickets for each mod and lets each hold a few chunks, so a ticket is
 * filled with chunks of any owner before the next one is asked for. Every ticket has its chunks and their owners written on it, which
 * is what Forge hands back when the world opens again.
 */
final class LoadedChunks {
    private LoadedChunks() {}

    private static final class Held {
        final ForgeChunkManager.Ticket ticket;
        final Map<ChunkPos, Set<BlockPos>> chunks = new HashMap<>();
        Held(ForgeChunkManager.Ticket ticket) { this.ticket = ticket; }

        void write() {
            NBTTagList all = new NBTTagList();
            chunks.forEach((chunk, owners) -> {
                NBTTagCompound one = new NBTTagCompound();
                one.setInteger("x", chunk.x);
                one.setInteger("z", chunk.z);
                NBTTagList by = new NBTTagList();
                for (BlockPos owner : owners) by.appendTag(new net.minecraft.nbt.NBTTagLong(owner.toLong()));
                one.setTag("owners", by);
                all.appendTag(one);
            });
            ticket.getModData().setTag("chunks", all);
        }
    }
    private static final Map<World, List<Held>> WORLDS = new WeakHashMap<>();

    static void register(Object mod) {
        ForgeChunkManager.setForcedChunkLoadingCallback(mod, (tickets, world) -> {
            List<Held> all = new ArrayList<>();
            for (ForgeChunkManager.Ticket ticket : tickets) {
                Held held = new Held(ticket);
                NBTTagList chunks = ticket.getModData().getTagList("chunks", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < chunks.tagCount(); i++) {
                    NBTTagCompound one = chunks.getCompoundTagAt(i);
                    Set<BlockPos> owners = new HashSet<>();
                    for (var owner : one.getTagList("owners", Constants.NBT.TAG_LONG)) owners.add(BlockPos.fromLong(((net.minecraft.nbt.NBTTagLong) owner).getLong()));
                    if (!owners.isEmpty()) held.chunks.put(new ChunkPos(one.getInteger("x"), one.getInteger("z")), owners);
                }
                if (held.chunks.isEmpty()) { ForgeChunkManager.releaseTicket(ticket); continue; }
                all.add(held);
            }
            WORLDS.put(world, all);
            for (Held held : all) for (ChunkPos chunk : held.chunks.keySet()) ForgeChunkManager.forceChunk(held.ticket, chunk);
        });
    }

    /** True if this changed anything. */
    static boolean set(WorldServer level, BlockPos owner, ChunkPos chunk, boolean on) {
        List<Held> all = WORLDS.computeIfAbsent(level, k -> new ArrayList<>());
        for (Held held : all) {
            Set<BlockPos> owners = held.chunks.get(chunk);
            if (owners == null) continue;
            if (on ? !owners.add(owner.toImmutable()) : !owners.remove(owner)) return false;
            if (owners.isEmpty()) {
                held.chunks.remove(chunk);
                ForgeChunkManager.unforceChunk(held.ticket, chunk);
            }
            if (held.chunks.isEmpty()) {
                all.remove(held);
                ForgeChunkManager.releaseTicket(held.ticket);
            } else {
                held.write();
            }
            return true;
        }
        if (!on) return false;
        Held into = null;
        for (Held held : all) if (held.chunks.size() < held.ticket.getMaxChunkListDepth()) { into = held; break; }
        if (into == null) {
            ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(SiliconicsForge.instance, level, ForgeChunkManager.Type.NORMAL);
            if (ticket == null) {
                Siliconics.LOG.warn("Chunk {} is not kept loaded: Forge gives this mod no more tickets. Its limit is in config/forgeChunkLoading.cfg", chunk);
                return false;
            }
            all.add(into = new Held(ticket));
        }
        into.chunks.put(chunk, new HashSet<>(Set.of(owner.toImmutable())));
        into.write();
        ForgeChunkManager.forceChunk(into.ticket, chunk);
        return true;
    }

    // ------------------------------------------------------------------ for a moment
    private static final int VISIT = 300;
    private static final class Visit {
        final ForgeChunkManager.Ticket ticket;
        long until;
        Visit(ForgeChunkManager.Ticket ticket) { this.ticket = ticket; }
    }
    private static final Map<World, Map<BlockPos, Visit>> VISITS = new WeakHashMap<>();

    static void visit(WorldServer level, BlockPos at, Collection<ChunkPos> land) {
        Map<BlockPos, Visit> here = VISITS.computeIfAbsent(level, k -> new HashMap<>());
        Visit visit = here.get(at);
        if (visit == null) {
            ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(SiliconicsForge.instance, level, ForgeChunkManager.Type.NORMAL);
            if (ticket == null) return;
            here.put(at.toImmutable(), visit = new Visit(ticket));
        }
        visit.until = level.getTotalWorldTime() + VISIT;
        for (ChunkPos chunk : land) if (!visit.ticket.getChunkList().contains(chunk)) ForgeChunkManager.forceChunk(visit.ticket, chunk);
    }
    /** Call at the end of every tick. */
    static void endVisits() {
        VISITS.forEach((level, here) -> here.values().removeIf(visit -> {
            if (level.getTotalWorldTime() < visit.until) return false;
            ForgeChunkManager.releaseTicket(visit.ticket);
            return true;
        }));
    }

    /**
     * The game forgets that it wanted to let go of a chunk as soon as anybody looks into it, and the mod looks at its machines in every tick.
     * So land that nobody is near is offered again after the mod's work. The game does the same whenever it saves, but before that work.
     */
    static void letGo(MinecraftServer server) {
        if (server.getTickCounter() % 200 != 0) return;
        for (WorldServer level : server.worlds) {
            for (Chunk chunk : List.copyOf(level.getChunkProvider().getLoadedChunks())) if (!level.getPlayerChunkMap().contains(chunk.x, chunk.z)) level.getChunkProvider().queueUnload(chunk);
        }
    }
}

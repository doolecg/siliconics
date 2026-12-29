package dev.siliconics.test;

import com.google.common.collect.Lists;
import dev.siliconics.Siliconics;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/**
 * Runs the game tests on a server, because 1.12.2 has nothing that does. It starts with {@code -Dsiliconics.tests=<pattern>}, runs the
 * tests whose names have the pattern in them, writes down which failed and stops the server.
 */
@Mod(modid = "siliconics_tests", name = "Siliconics tests", version = "1", dependencies = "required-after:siliconics", acceptableRemoteVersions = "*")
public final class TestRunner {
    /** Tests that run beside each other, as many as in newer versions. */
    private static final int BATCH = 50;
    /** Chunks from one platform to the next. A platform covers two, and the ones around it are kept loaded with it. */
    private static final int APART = 4;
    /** The world is made with one layer of stone at this height. */
    static final int FLOOR = 64;

    private record Place(GameTestHelper h, ForgeChunkManager.Ticket ticket) {}

    @Mod.Instance static TestRunner instance;
    private MinecraftServer server;
    private WorldServer level;
    private final List<List<SharedGameTests.Test>> batches = new ArrayList<>();
    private final List<Place> running = new ArrayList<>();
    private final Map<String, Throwable> failed = new TreeMap<>();
    private int total, placed, wait;

    @Mod.EventHandler public void early(FMLPreInitializationEvent e) { if (System.getProperty("siliconics.tests") != null) MinecraftForge.EVENT_BUS.register(new Object() { @SubscribeEvent public void blocks(RegistryEvent.Register<Block> r) { TestTank.register(r); } }); }
    @Mod.EventHandler public void ready(FMLPostInitializationEvent e) {
        ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, world) -> {});
    }

    @Mod.EventHandler public void started(FMLServerStartedEvent e) {
        String wanted = System.getProperty("siliconics.tests");
        if (wanted == null) return;
        server = net.minecraftforge.fml.common.FMLCommonHandler.instance().getMinecraftServerInstance();
        level = server.getWorld(0);
        GameRules rules = level.getGameRules();
        for (String off : List.of("doMobSpawning", "doWeatherCycle", "doFireTick", "doDaylightCycle")) rules.setOrCreateGameRule(off, "false");
        // Crops need light, and it is never night.
        level.setWorldTime(6_000);
        // Machines count from the last time they did something, which in a new world would be now.
        level.getWorldInfo().setWorldTotalTime(1_000_000);
        SharedGameTests.register();
        Pattern pattern = Pattern.compile(wanted);
        List<SharedGameTests.Test> together = new ArrayList<>(), alone = new ArrayList<>();
        for (SharedGameTests.Test t : SharedGameTests.all()) if (pattern.matcher(t.id().getPath()).find()) (t.alone() ? alone : together).add(t);
        batches.addAll(Lists.partition(together, BATCH));
        alone.forEach(t -> batches.add(List.of(t)));
        total = together.size() + alone.size();
        Siliconics.LOG.info("{} game tests in {} batches", total, batches.size());
        MinecraftForge.EVENT_BUS.register(this);
    }

    /** Before the mod does its own work at the end of a tick, which is where newer versions run theirs. */
    @SubscribeEvent(priority = EventPriority.HIGHEST) public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        hurry();
        for (Place p : List.copyOf(running)) {
            p.h.step();
            if (p.h.isDone()) finish(p);
        }
        if (!running.isEmpty() || wait-- > 0) return;
        if (batches.isEmpty()) { report(); return; }
        // What the last batch left behind has a moment to go before the next one starts.
        wait = 5;
        List<Place> next = new ArrayList<>();
        for (SharedGameTests.Test t : batches.removeFirst()) next.add(place(t));
        running.addAll(next);
        for (Place p : next) p.h.start();
    }

    /** The server waits for the next twentieth of a second. Setting its clock back makes it go on at once. */
    private void hurry() {
        long now = ReflectionHelper.<Long, MinecraftServer>getPrivateValue(MinecraftServer.class, server, "currentTime", "field_175591_ab");
        ReflectionHelper.setPrivateValue(MinecraftServer.class, server, now - 50, "currentTime", "field_175591_ab");
    }

    private Place place(SharedGameTests.Test t) {
        int n = placed++;
        ChunkPos first = new ChunkPos(8 + n % 16 * APART, 8 + n / 16 * APART);
        ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(this, level, ForgeChunkManager.Type.NORMAL);
        for (int x = -1; x <= 2; x++) for (int z = -1; z <= 2; z++) {
            ChunkPos c = new ChunkPos(first.x + x, first.z + z);
            level.getChunk(c.x, c.z);
            ForgeChunkManager.forceChunk(ticket, c);
        }
        BlockPos origin = new BlockPos(first.getXStart(), FLOOR, first.getZStart());
        return new Place(new GameTestHelper(t, level, origin), ticket);
    }

    private void finish(Place p) {
        running.remove(p);
        String name = p.h.test.id().getPath();
        Throwable problem = p.h.problem();
        if (problem != null) {
            failed.put(name, problem);
            Siliconics.LOG.error("FAILED {}: {}", name, problem.toString(), problem instanceof Failure ? null : problem);
        }
        AxisAlignedBB all = p.h.getBounds().grow(3);
        for (EntityPlayerMP who : List.copyOf(server.getPlayerList().getPlayers())) if (all.contains(who.getPositionVector())) server.getPlayerList().playerLoggedOut(who);
        BlockPos from = new BlockPos(all.minX, all.minY, all.minZ), to = new BlockPos(all.maxX, all.maxY, all.maxZ);
        for (BlockPos at : BlockPos.getAllInBoxMutable(from, to)) {
            IBlockState clean = (at.getY() == FLOOR ? Blocks.STONE : Blocks.AIR).getDefaultState();
            if (level.getBlockState(at) == clean) continue;
            if (level.getTileEntity(at) instanceof IInventory box) box.clear();
            level.setBlockState(at, clean, 2);
        }
        for (Entity left : level.getEntitiesWithinAABB(Entity.class, all.grow(5))) if (!(left instanceof EntityPlayerMP)) left.setDead();
        ForgeChunkManager.releaseTicket(p.ticket);
    }

    private void report() {
        MinecraftForge.EVENT_BUS.unregister(this);
        failed.forEach((name, why) -> Siliconics.LOG.info("  - {}: {}", name, why.toString()));
        if (failed.isEmpty()) Siliconics.LOG.info("All {} required tests passed", total);
        else Siliconics.LOG.info("{} of {} required tests failed", failed.size(), total);
        server.initiateShutdown();
    }
}

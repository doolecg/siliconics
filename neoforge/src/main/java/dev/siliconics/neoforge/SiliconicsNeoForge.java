package dev.siliconics.neoforge;

import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Part;
import dev.siliconics.pocket.PadOre;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.quantum.MatterCost;
import dev.siliconics.test.LoaderCardsTests;
import dev.siliconics.test.LoaderWifiTests;
import dev.siliconics.test.SharedGameTests;
import net.minecraft.core.Registry;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

@Mod(Siliconics.ID)
public final class SiliconicsNeoForge {
    public SiliconicsNeoForge(IEventBus bus, ModContainer container) {
        Siliconics.init();
        boolean tests = System.getProperty("neoforge.enabledGameTestNamespaces", "").contains(Siliconics.ID);
        if (tests) {
            SharedGameTests.mockConnection = net.neoforged.neoforge.network.registration.NetworkRegistry::configureMockConnection;
            SharedGameTests.register();
            if (System.getProperty("siliconicsSoakMinutes") == null) {
                LoaderCardsTests.register(bus);
                LoaderWifiTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("refinedstorage")) dev.siliconics.test.RefinedStorageTests.register();
                LyingHandlerTests.register();
                dev.siliconics.test.AccessMoverTests.register();
                dev.siliconics.test.RecipeViewerTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("pipe_connector")) dev.siliconics.test.PipeConnectorTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) dev.siliconics.test.ComputerCraftTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("kubejs")) dev.siliconics.test.KubeJSTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("mekanism")) dev.siliconics.test.MekanismTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("sophisticatedstorage")) dev.siliconics.test.SophisticatedStorageTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("create")) dev.siliconics.test.CreateTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("pipez")) dev.siliconics.test.PipezTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("simulated")) dev.siliconics.test.AeronauticsTests.register();
                if (NeoForgePlatform.gregTech()) {
                    dev.siliconics.test.GregTechTests.register();
                    dev.siliconics.test.StockingTests.register();
                }
            }
            String pack = System.getProperty("siliconics.testPack");
            if (pack != null) bus.addListener((AddPackFindersEvent e) -> {
                if (e.getPackType() != PackType.SERVER_DATA) return;
                PackLocationInfo info = new PackLocationInfo("siliconics_tests", Component.empty(), PackSource.BUILT_IN, Optional.empty());
                Pack found = Pack.readMetaAndCreate(info, new PathPackResources.PathResourcesSupplier(Path.of(pack)), PackType.SERVER_DATA,
                        new PackSelectionConfig(true, Pack.Position.TOP, false));
                if (found != null) e.addRepositorySource(add -> add.accept(found));
            });
        }
        if (net.neoforged.fml.ModList.get().isLoaded("ae2")) {
            dev.siliconics.neoforge.compat.SiliconicsAe2.install(bus);
            if (tests && System.getProperty("siliconicsSoakMinutes") == null) dev.siliconics.test.Ae2Tests.register();
        }
        if (NeoForgePlatform.gregTech()) dev.siliconics.neoforge.compat.gregtech.GregTechParts.install(bus);
        if (net.neoforged.fml.ModList.get().isLoaded("refinedstorage")) {
            bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) ->
                    e.enqueueWork(dev.siliconics.neoforge.compat.SiliconicsRefinedStorage::install));
        }
        NeoForgeConfig config = new NeoForgeConfig();
        container.registerConfig(ModConfig.Type.SERVER, config.server);
        container.registerConfig(ModConfig.Type.CLIENT, config.client);
        bus.addListener(config::reloaded);

        bus.addListener(SiliconicsNeoForge::register);
        bus.addListener(SiliconicsNeoForge::payloads);
        bus.addListener((RegisterTicketControllersEvent e) -> e.register(NeoForgePlatform.CHUNKS));
        bus.addListener((RegisterCapabilitiesEvent e) -> NeoForgeFaces.register(e));
        // Named only here, behind the check, so that its classes load only with CC: Tweaked present.
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) dev.siliconics.neoforge.compat.SiliconicsComputerCraft.install(bus);
        bus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(Part.REGISTRY, Part.CODEC, Part.CODEC));
        bus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(MatterCost.REGISTRY, MatterCost.CODEC));
        bus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(PadOre.REGISTRY, PadOre.CODEC));
        if (tests) bus.addListener(SiliconicsNeoForge::gameTests);

        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener((ServerTickEvent.Post e) -> {
            config.serverTick(e.getServer());
            Hooks.run(Hooks.SERVER_TICK, e.getServer());
        });
        game.addListener((ServerStartedEvent e) -> Hooks.run(Hooks.SERVER_STARTED, e.getServer()));
        game.addListener((ServerStoppingEvent e) -> Hooks.run(Hooks.SERVER_STOPPING, e.getServer()));
        game.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e) -> Hooks.run(Hooks.SERVER_STOPPED, e.getServer()));
        game.addListener((net.neoforged.neoforge.event.level.ChunkDataEvent.Save e) -> {
            if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel level) Hooks.CHUNK_SAVED.forEach(hook -> hook.accept(level, e.getChunk().getPos()));
        });
        game.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Hooks.run(Hooks.PLAYER_JOINED, p); });
        game.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Hooks.run(Hooks.PLAYER_LEFT, p); });
        game.addListener((PlayerEvent.ItemCraftedEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                for (int i = 0; i < e.getInventory().getContainerSize(); i++) {
                    ItemStack used = e.getInventory().getItem(i);
                    if (!used.isEmpty()) Hooks.CRAFTED.forEach(hook -> hook.accept(p, used));
                }
            }
        });
        game.addListener(NeoForgePlatform::joining);
        // An item is not told when it lies about for too long or falls out of the world.
        game.addListener((EntityLeaveLevelEvent e) -> {
            if (!(e.getEntity() instanceof ItemEntity i) || i.getRemovalReason() != Entity.RemovalReason.DISCARDED) return;
            // The game's /give drops a copy for show that cannot be picked up and goes a tick later. The player has the real one.
            if (i.hasPickUpDelay() && i.getAge() >= i.lifespan - 1) return;
            if (i.getAge() >= i.lifespan || i.getY() < i.level().getMinBuildHeight() - 64) DriveItem.lost(i);
        });
        game.addListener((EntityTravelToDimensionEvent e) -> { if (!Pockets.mayTravel(e.getEntity(), e.getDimension())) e.setCanceled(true); });
        game.addListener((PlayerInteractEvent.EntityInteract e) -> {
            InteractionResult done = Hooks.entityUsed(e.getEntity(), e.getTarget(), e.getHand());
            if (done == InteractionResult.PASS) return;
            e.setCancellationResult(done);
            e.setCanceled(true);
        });
        game.addListener((RegisterCommandsEvent e) -> Hooks.run(Hooks.COMMANDS, e.getDispatcher()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void register(RegisterEvent e) {
        for (Reg.Entry<?> entry : Reg.entries()) {
            if (entry.registry.equals(e.getRegistryKey())) Registry.register((Registry) e.getRegistry(), entry.id, entry.create());
        }
    }

    private static void payloads(RegisterPayloadHandlersEvent e) {
        var channel = e.registrar("1");
        // Only a client receives this, and only a client has listeners for its channels.
        channel.playToClient(Packets.ToClient.TYPE, Packets.ToClient.CODEC, (message, context) -> Packets.receive(message, context.player().registryAccess()));
        channel.playToServer(Packets.ToServer.TYPE, Packets.ToServer.CODEC, (message, context) -> Packets.receive(message, (ServerPlayer) context.player()));
    }

    private static void gameTests(RegisterGameTestsEvent e) {
        try {
            e.register(SiliconicsNeoForge.class.getDeclaredMethod("tests"));
        } catch (NoSuchMethodException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private static final int PLATFORM = 32;

    /**
     * Tests of one batch run side by side in one world, so a test that must be alone gets a batch of its own. None gets a roof,
     * which a sensor would take for the surface.
     */
    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> out = new ArrayList<>();
        // -Ponly=name,name runs these tests and no others.
        String only = System.getProperty("siliconicsOnly");
        Set<String> wanted = only == null ? null : Set.of(only.toLowerCase(java.util.Locale.ROOT).split(","));
        for (SharedGameTests.Test t : SharedGameTests.all()) {
            if (wanted != null && !wanted.contains(t.id().getPath().replace("_", ""))) continue;
            String batch = t.alone() ? Siliconics.ID + "_alone_" + t.id().getPath() : Siliconics.ID;
            out.add(new TestFunction(batch, Siliconics.ID + "." + t.id().getPath(), Siliconics.id(t.structure()).toString(), Rotation.NONE, t.ticks(), 0, true, false, 1, 1, true,
                    h -> {
                        // Later versions leave this on in a test world.
                        h.getLevel().getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(3, h.getLevel().getServer());
                        floor(h);
                        t.function().accept(h);
                    }));
        }
        return out;
    }

    /**
     * 1.21.1 counts places in a test from the structure block, one layer below the structure, where later versions count from
     * the structure itself. So the platform is empty here and its floor is laid on that layer, and every test keeps its numbers.
     * The structure block in the corner stays, as the test needs it.
     */
    private static void floor(GameTestHelper h) {
        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState();
        for (int x = 0; x < PLATFORM; x++) for (int z = 0; z < PLATFORM; z++) if (x != 0 || z != 0) h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 0, z)), stone, 2);
    }
}

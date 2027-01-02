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
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.TestData;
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
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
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
            // Other mods write to every player who joins, so all channels are there. Not the one for settings: NeoForge would
            // expect these players to have come through the configuration phase.
            SharedGameTests.mockConnection = c -> {
                net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(c);
                net.neoforged.neoforge.network.registration.ChannelAttributes.getPayloadSetup(c).channels().values()
                        .forEach(ids -> ids.remove(net.neoforged.neoforge.network.payload.ConfigFilePayload.TYPE.id()));
            };
            SharedGameTests.register();
            if (System.getProperty("siliconicsSoakMinutes") == null) {
                LoaderCardsTests.register(bus);
                LoaderWifiTests.register();
                dev.siliconics.test.AccessMoverTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("sophisticatedstorage")) dev.siliconics.test.SophisticatedStorageTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("pipez")) dev.siliconics.test.PipezTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("pipe_connector")) dev.siliconics.test.PipeConnectorTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("refinedstorage")) dev.siliconics.test.RefinedStorageTests.register();
                if (net.neoforged.fml.ModList.get().isLoaded("kubejs")) dev.siliconics.test.KubeJSTests.register();
            }
        }
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) {
            try {
                Class.forName("dev.siliconics.neoforge.compat.SiliconicsComputerCraft")
                        .getMethod("install", IEventBus.class, boolean.class).invoke(null, bus, tests && System.getProperty("siliconicsSoakMinutes") == null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Could not register the CC: Tweaked integration", e);
            }
        }
        if (net.neoforged.fml.ModList.get().isLoaded("ae2")) {
            dev.siliconics.neoforge.compat.SiliconicsAe2.install(bus);
            if (tests && System.getProperty("siliconicsSoakMinutes") == null) dev.siliconics.test.Ae2Tests.register();
        }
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
            if (i.getAge() >= i.lifespan || i.getY() < i.level().getMinY() - 64) DriveItem.lost(i);
        });
        game.addListener((EntityTravelToDimensionEvent e) -> { if (!Pockets.mayTravel(e.getEntity(), e.getDimension())) e.setCanceled(true); });
        game.addListener((PlayerInteractEvent.EntityInteract e) -> {
            InteractionResult done = Hooks.entityUsed(e.getEntity(), e.getTarget(), e.getHand());
            if (done == InteractionResult.PASS) return;
            e.setCancellationResult(done);
            e.setCanceled(true);
        });
        game.addListener((RegisterCommandsEvent e) -> Hooks.run(Hooks.COMMANDS, e.getDispatcher()));
        game.addListener((OnDatapackSyncEvent e) -> Hooks.SYNCED_RECIPES.forEach(type -> e.sendRecipes(type.get())));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void register(RegisterEvent e) {
        for (Reg.Entry<?> entry : Reg.entries()) {
            if (entry.registry.equals(e.getRegistryKey())) Registry.register((Registry) e.getRegistry(), entry.id, entry.create());
        }
    }

    private static void payloads(RegisterPayloadHandlersEvent e) {
        var channel = e.registrar("1");
        channel.playToClient(Packets.ToClient.TYPE, Packets.ToClient.CODEC);
        channel.playToServer(Packets.ToServer.TYPE, Packets.ToServer.CODEC, (message, context) -> Packets.receive(message, (ServerPlayer) context.player()));
    }

    private static void gameTests(RegisterGameTestsEvent e) {
        // Tests of one environment run side by side in one world, so a test that must be alone gets another.
        var environments = Stream.of("default", "alone", "quiet").collect(Collectors.toMap(name -> name, name -> e.registerEnvironment(Siliconics.id(name))));
        for (SharedGameTests.Test t : SharedGameTests.all()) {
            e.registerTest(t.id(), new FunctionGameTestInstance(t.function(), new TestData<>(environments.get(t.environment()), Siliconics.id(t.structure()), t.ticks(), 0, true)));
        }
    }
}

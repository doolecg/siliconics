package dev.siliconics.forge;

import dev.siliconics.Hooks;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Part;
import dev.siliconics.forge.client.SiliconicsForgeClient;
import dev.siliconics.pocket.PadOre;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.quantum.MatterCost;
import dev.siliconics.test.LoaderCardsTests;
import dev.siliconics.test.LoaderWifiTests;
import dev.siliconics.test.SharedGameTests;
import dev.siliconics.world.Milestones;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootTableReference;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DataPackRegistryEvent;
import net.minecraftforge.registries.RegisterEvent;

@Mod(Siliconics.ID)
public final class SiliconicsForge {
    /** The chests of the game where the odd broken part turns up. */
    private static final Set<ResourceLocation> PART_CHESTS = Set.of(new ResourceLocation("chests/simple_dungeon"), new ResourceLocation("chests/abandoned_mineshaft"),
            new ResourceLocation("chests/stronghold_corridor"), new ResourceLocation("chests/stronghold_crossing"), new ResourceLocation("chests/stronghold_library"));

    public SiliconicsForge() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Siliconics.init();
        ForgeNetwork.register();
        boolean tests = System.getProperty("forge.enabledGameTestNamespaces", "").contains(Siliconics.ID);
        if (tests) {
            SharedGameTests.mockConnection = connection -> {};
            SharedGameTests.register();
            if (System.getProperty("siliconicsSoakMinutes") == null) {
                LoaderCardsTests.register(bus);
                LoaderWifiTests.register();
                dev.siliconics.test.RecipeViewerTests.register();
                if (ModList.get().isLoaded("refinedstorage")) dev.siliconics.test.RefinedStorageTests.register();
                if (ModList.get().isLoaded("pipe_connector")) dev.siliconics.test.PipeConnectorTests.register();
                if (ModList.get().isLoaded("computercraft")) dev.siliconics.test.ComputerCraftTests.register();
                if (ModList.get().isLoaded("kubejs")) dev.siliconics.test.KubeJSTests.register();
                if (ModList.get().isLoaded("mekanism")) dev.siliconics.test.MekanismTests.register();
                if (ModList.get().isLoaded("ae2")) dev.siliconics.test.Ae2Tests.register();
                if (ModList.get().isLoaded("sophisticatedstorage")) dev.siliconics.test.SophisticatedStorageTests.register();
                if (ModList.get().isLoaded("create")) dev.siliconics.test.CreateTests.register();
                if (ModList.get().isLoaded("pipez")) dev.siliconics.test.PipezTests.register();
                if (ModList.get().isLoaded("gtceu")) {
                    dev.siliconics.test.GregTechTests.register();
                    dev.siliconics.test.StockingTests.register();
                }
                LyingHandlerTests.register();
                dev.siliconics.test.AccessMoverTests.register();
            }
            // The test server takes packs in the order of their names, and this one has to lie over the game's own.
            String pack = System.getProperty("siliconics.testPack");
            if (pack != null) bus.addListener((AddPackFindersEvent e) -> {
                if (e.getPackType() != PackType.SERVER_DATA) return;
                Pack found = Pack.readMetaAndCreate("zz_siliconics_tests", Component.empty(), true, id -> new PathPackResources(id, Path.of(pack), false),
                        PackType.SERVER_DATA, Pack.Position.TOP, PackSource.BUILT_IN);
                if (found != null) e.addRepositorySource(add -> add.accept(found));
            });
        }
        ForgeConfig config = new ForgeConfig();
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, config.server);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, config.client);
        bus.addListener(config::reloaded);

        if (ModList.get().isLoaded("gtceu")) dev.siliconics.forge.compat.gregtech.GregTechParts.install(bus);
        if (ModList.get().isLoaded("ae2")) dev.siliconics.forge.compat.SiliconicsAe2.install();
        if (ModList.get().isLoaded("computercraft")) dev.siliconics.forge.compat.SiliconicsComputerCraft.install();
        if (ForgePlatform.chemicalMod() != null) ForgePlatform.chemicalMod().install();
        // Refined Storage makes its list of providers while it is set up itself.
        if (ModList.get().isLoaded("refinedstorage")) bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(dev.siliconics.forge.compat.SiliconicsRefinedStorage::install));

        bus.addListener(SiliconicsForge::register);
        // The game keeps its triggers in a plain map, which only one thread may add to at a time.
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> CriteriaTriggers.register(Milestones.trigger())));
        bus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(Part.REGISTRY, Part.CODEC, Part.CODEC));
        bus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(MatterCost.REGISTRY, MatterCost.CODEC));
        bus.addListener((DataPackRegistryEvent.NewRegistry e) -> e.dataPackRegistry(PadOre.REGISTRY, PadOre.CODEC));
        if (tests) bus.addListener(SiliconicsForge::gameTests);
        if (FMLEnvironment.dist == Dist.CLIENT) SiliconicsForgeClient.init(bus);

        IEventBus game = MinecraftForge.EVENT_BUS;
        game.addGenericListener(BlockEntity.class, (AttachCapabilitiesEvent<BlockEntity> e) -> ForgeFaces.attach(e));
        game.addGenericListener(ItemStack.class, (AttachCapabilitiesEvent<ItemStack> e) -> ForgeFaces.attachItem(e));
        game.addListener((LootTableLoadEvent e) -> {
            if (PART_CHESTS.contains(e.getName())) e.getTable().addPool(LootPool.lootPool().add(LootTableReference.lootTableReference(Siliconics.id("chests/broken_parts"))).build());
        });
        game.addListener((TickEvent.ServerTickEvent e) -> {
            if (e.phase != TickEvent.Phase.END) return;
            config.serverTick(e.getServer());
            Hooks.run(Hooks.SERVER_TICK, e.getServer());
        });
        game.addListener((ServerStartedEvent e) -> Hooks.run(Hooks.SERVER_STARTED, e.getServer()));
        game.addListener((ServerStoppingEvent e) -> Hooks.run(Hooks.SERVER_STOPPING, e.getServer()));
        game.addListener((ServerStoppedEvent e) -> Hooks.run(Hooks.SERVER_STOPPED, e.getServer()));
        game.addListener((ChunkDataEvent.Save e) -> {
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
        game.addListener(ForgePlatform::joining);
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
            if (e.getRegistryKey().equals(entry.registry)) e.register((net.minecraft.resources.ResourceKey) entry.registry, entry.id, () -> entry.create());
        }
    }

    private static void gameTests(RegisterGameTestsEvent e) {
        try {
            e.register(SiliconicsForge.class.getDeclaredMethod("tests"));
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
            out.add(new TestFunction(batch, Siliconics.ID + "." + t.id().getPath(), Siliconics.id(t.structure()).toString(), Rotation.NONE, t.ticks(), 0, true, 1, 1,
                    h -> {
                        // Later versions leave this on in a test world.
                        h.getLevel().getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(3, h.getLevel().getServer());
                        // Forge gives the test world the rules of a normal one. Without this, mobs and their paths take half of the time.
                        for (var off : List.of(GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DOFIRETICK))
                            h.getLevel().getGameRules().getRule(off).set(false, h.getLevel().getServer());
                        floor(h);
                        t.function().accept(h);
                    }));
        }
        return out;
    }

    /**
     * 1.20.1 counts places in a test from the structure block, one layer below the structure, where later versions count from
     * the structure itself. So the platform is empty here and its floor is laid on that layer, and every test keeps its numbers.
     * The structure block in the corner stays, as the test needs it.
     */
    private static void floor(GameTestHelper h) {
        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState();
        for (int x = 0; x < PLATFORM; x++) for (int z = 0; z < PLATFORM; z++) if (x != 0 || z != 0) h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 0, z)), stone, 2);
    }
}

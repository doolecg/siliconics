package dev.siliconics.forge;

import dev.siliconics.Hooks;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.forge.compat.SiliconicsAe2;
import dev.siliconics.forge.compat.SiliconicsComputerCraft;
import dev.siliconics.forge.compat.SiliconicsRefinedStorage;
import dev.siliconics.mc.PackFiles;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.CreativeModeTab;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.RecipeSerializer;
import dev.siliconics.mc.RecipeType;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.practice.Words;
import dev.siliconics.world.Milestones;
import java.util.List;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLInterModComms;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;
import net.minecraftforge.fml.common.registry.GameRegistry;

@Mod(modid = Siliconics.ID, name = "Siliconics", useMetadata = true, acceptedMinecraftVersions = "[1.12.2]", guiFactory = "dev.siliconics.forge.client.ConfigScreens")
public final class SiliconicsForge {
    @Mod.Instance public static SiliconicsForge instance;
    @SidedProxy(serverSide = "dev.siliconics.forge.Sides", clientSide = "dev.siliconics.forge.client.ClientSides") public static Sides sides;
    public static ForgeConfig config;

    /** Each kind of thing after those it is made with. */
    private static final List<ResourceKey<?>> ORDER = List.of(Registries.DATA_COMPONENT_TYPE, Registries.SOUND_EVENT, Registries.BLOCK, Registries.ITEM, Registries.BLOCK_ENTITY_TYPE, Registries.MENU,
            Registries.RECIPE_TYPE, Registries.RECIPE_SERIALIZER, Registries.CREATIVE_MODE_TAB);

    @Mod.EventHandler
    public void setUp(FMLPreInitializationEvent event) {
        PackFiles.in(event.getModConfigurationDirectory().toPath().resolve("siliconics/data"));
        Siliconics.init();
        config = new ForgeConfig(event.getSuggestedConfigurationFile());
        for (Reg.Entry<?> entry : Reg.entries()) if (!ORDER.contains(entry.registry)) throw new IllegalStateException("Nobody registers " + entry.id + " in " + entry.registry);
        for (ResourceKey<?> registry : ORDER) for (Reg.Entry<?> entry : Reg.entries()) if (entry.registry.equals(registry)) make(entry);
        // The game wants the class of each block entity, and making one takes everything else.
        for (Reg.Entry<? extends BlockEntityType<?>> entity : Reg.entities()) GameRegistry.registerTileEntity(entity.get().create(BlockPos.ORIGIN, null).getClass(), entity.id);
        CriteriaTriggers.register(Milestones.EVENT);
        PocketWorld.register();
        ForgeNetwork.register();
        LoadedChunks.register(this);
        GameRegistry.registerWorldGenerator(new Worldgen(), 10);
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(ForgeEvents.class);
        sides.setUp();
    }

    private static void make(Reg.Entry<?> entry) {
        switch (entry.create()) {
            case Block b -> b.setRegistryName(entry.id);
            case Item i -> i.setRegistryName(entry.id);
            case SoundEvent s -> {}
            case DataComponentType<?> t -> { t.named(entry.id); BuiltInRegistries.DATA_COMPONENT_TYPE.register(entry.id, t); }
            case BlockEntityType<?> t -> BuiltInRegistries.BLOCK_ENTITY_TYPE.register(entry.id, t);
            case MenuType<?> t -> BuiltInRegistries.MENU.register(entry.id, t);
            case RecipeType<?> t -> BuiltInRegistries.RECIPE_TYPE.register(entry.id, t);
            case RecipeSerializer<?> s -> BuiltInRegistries.RECIPE_SERIALIZER.register(entry.id, s);
            // The search page and other mods only list items that belong to a page.
            case CreativeModeTab tab -> Reg.fillTab(stack -> stack.getItem().setCreativeTab(tab));
            default -> throw new IllegalStateException("Nobody registers " + entry.id);
        }
    }

    @SubscribeEvent public void blocks(RegistryEvent.Register<Block> e) { for (Reg.Entry<?> entry : Reg.entries()) if (entry.get() instanceof Block b) e.getRegistry().register(b); }
    @SubscribeEvent public void items(RegistryEvent.Register<Item> e) {
        for (Reg.Entry<?> entry : Reg.entries()) if (entry.get() instanceof Item i) e.getRegistry().register(i);
        ForgeData.ores();
    }
    @SubscribeEvent public void entities(RegistryEvent.Register<EntityEntry> e) {
        e.getRegistry().register(EntityEntryBuilder.create().entity(Words.class).id(Words.ID, 0).name(Siliconics.ID + ".words").tracker(Words.FAR, 200, false).build());
    }
    @SubscribeEvent public void sounds(RegistryEvent.Register<SoundEvent> e) { for (Reg.Entry<?> entry : Reg.entries()) if (entry.get() instanceof SoundEvent s) e.getRegistry().register(s); }

    @Mod.EventHandler public void data(FMLInitializationEvent e) {
        ForgeData.load();
        others();
    }
    /** Each class is only touched when its mod is there. */
    private static void others() {
        if (Loader.isModLoaded("appliedenergistics2")) SiliconicsAe2.install();
        if (Loader.isModLoaded("refinedstorage")) SiliconicsRefinedStorage.install();
        if (ForgePlatform.chemicalMod() instanceof ForgeFaces.Extra tubes) ForgeFaces.EXTRAS.add(tubes);
        if (Loader.isModLoaded("computercraft")) SiliconicsComputerCraft.install();
        if (Loader.isModLoaded("theoneprobe")) FMLInterModComms.sendFunctionMessage("theoneprobe", "getTheOneProbe", "dev.siliconics.forge.compat.SiliconicsTop");
    }
    @Mod.EventHandler public void ready(FMLLoadCompleteEvent e) {
        ForgeData.settled();
        sides.ready();
    }

    private static MinecraftServer server() { return FMLCommonHandler.instance().getMinecraftServerInstance(); }
    @Mod.EventHandler public void starting(FMLServerStartingEvent e) { ForgeCommand.register(e); }
    @Mod.EventHandler public void started(FMLServerStartedEvent e) { Hooks.run(Hooks.SERVER_STARTED, server()); }
    @Mod.EventHandler public void stopping(FMLServerStoppingEvent e) { Hooks.run(Hooks.SERVER_STOPPING, server()); }
    @Mod.EventHandler public void stopped(FMLServerStoppedEvent e) {
        Hooks.run(Hooks.SERVER_STOPPED, server());
        FaceChanges.clear();
    }
}

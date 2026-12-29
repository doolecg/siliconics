package dev.siliconics.forge;

import dev.siliconics.Hooks;
import dev.siliconics.Siliconics;
import dev.siliconics.forge.compat.BaublesWorn;
import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.Levels;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.wifi.Wifi;
import java.util.Set;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootEntryTable;
import net.minecraft.world.storage.loot.LootPool;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.LootEntry;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Hands the game's events on to the features. */
public final class ForgeEvents {
    private ForgeEvents() {}

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        SiliconicsForge.config.serverTick(server);
        Hooks.run(Hooks.SERVER_TICK, server);
        Worldgen.lookForFinders(server);
        FaceChanges.tell();
        LoadedChunks.endVisits();
        LoadedChunks.letGo(server);
    }
    @SubscribeEvent public static void saved(ChunkDataEvent.Save e) {
        if (e.getWorld() instanceof WorldServer level) Hooks.CHUNK_SAVED.forEach(hook -> hook.accept(level, e.getChunk().getPos()));
    }
    @SubscribeEvent public static void joined(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.player instanceof EntityPlayerMP p)) return;
        SiliconicsForge.config.tell(p);
        Hooks.run(Hooks.PLAYER_JOINED, p);
    }
    @SubscribeEvent public static void left(PlayerEvent.PlayerLoggedOutEvent e) { if (e.player instanceof EntityPlayerMP p) Hooks.run(Hooks.PLAYER_LEFT, p); }
    @SubscribeEvent public static void crafted(PlayerEvent.ItemCraftedEvent e) {
        if (!(e.player instanceof EntityPlayerMP p)) return;
        for (int i = 0; i < e.craftMatrix.getSizeInventory(); i++) {
            ItemStack used = e.craftMatrix.getStackInSlot(i);
            if (!used.isEmpty()) Hooks.CRAFTED.forEach(hook -> hook.accept(p, used));
        }
    }
    @SubscribeEvent public static void opened(WorldEvent.Load e) { if (!e.getWorld().isRemote) e.getWorld().addEventListener(new BurntItems()); }
    @SubscribeEvent public static void joining(EntityJoinWorldEvent e) { ForgePlatform.joining(e); }
    @SubscribeEvent public static void travels(EntityTravelToDimensionEvent e) { if (!Pockets.mayTravel(e.getEntity(), Levels.dimension(e.getDimension()))) e.setCanceled(true); }
    @SubscribeEvent public static void clicked(PlayerInteractEvent.EntityInteract e) {
        EnumActionResult done = Hooks.entityUsed(e.getEntityPlayer(), e.getTarget(), e.getHand());
        if (done == EnumActionResult.PASS) return;
        e.setCancellationResult(done);
        e.setCanceled(true);
    }
    @SubscribeEvent public static void settings(ConfigChangedEvent.OnConfigChangedEvent e) {
        if (e.getModID().equals(Siliconics.ID)) SiliconicsForge.config.changed(FMLCommonHandler.instance().getMinecraftServerInstance());
    }

    @SubscribeEvent public static void entities(AttachCapabilitiesEvent<TileEntity> e) {
        if (e.getObject() instanceof BaseBlockEntity own) e.addCapability(Siliconics.id("faces"), new ForgeFaces.Entity(own));
    }
    @SubscribeEvent public static void stacks(AttachCapabilitiesEvent<ItemStack> e) {
        if (e.getObject().getItem() != Wifi.PORTABLE.get()) return;
        e.addCapability(Siliconics.id("energy"), new ForgeFaces.Portable(e.getObject()));
        if (ForgePlatform.BAUBLES) e.addCapability(Siliconics.id("belt"), BaublesWorn.belt());
    }

    private static final Set<ResourceLocation> OLD_CHESTS = Set.of(LootTableList.CHESTS_SIMPLE_DUNGEON, LootTableList.CHESTS_ABANDONED_MINESHAFT, LootTableList.CHESTS_STRONGHOLD_CORRIDOR,
            LootTableList.CHESTS_STRONGHOLD_CROSSING, LootTableList.CHESTS_STRONGHOLD_LIBRARY);
    @SubscribeEvent public static void loot(LootTableLoadEvent e) {
        if (!OLD_CHESTS.contains(e.getName())) return;
        LootEntry broken = new LootEntryTable(Siliconics.id("chests/broken_parts"), 1, 0, new LootCondition[0], "siliconics_broken_parts");
        e.getTable().addPool(new LootPool(new LootEntry[] {broken}, new LootCondition[0], new RandomValueRange(1), new RandomValueRange(0), "siliconics_broken_parts"));
    }
}

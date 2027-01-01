package dev.siliconics.voxelyn;

import dev.siliconics.Hooks;
import dev.siliconics.Packets;
import dev.siliconics.Reg;
import dev.siliconics.Siliconics;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.Part;
import dev.siliconics.pocket.PadOre;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.quantum.MatterCost;
import dev.siliconics.rack.Rack;
import dev.siliconics.rack.RackBlock;
import dev.siliconics.security.Protection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.voxelyn.api.ModContext;
import net.voxelyn.api.ModInitializer;
import net.voxelyn.api.block.BlockExtension;
import net.voxelyn.api.event.BlockEvents;
import net.voxelyn.api.event.ChunkEvents;
import net.voxelyn.api.event.EntityEvents;
import net.voxelyn.api.event.EntityJoinLevelEvent;
import net.voxelyn.api.event.InteractEvents;
import net.voxelyn.api.event.ItemEvents;
import net.voxelyn.api.event.PlayerEvents;
import net.voxelyn.api.event.RegisterCommandsEvent;
import net.voxelyn.api.event.ServerEvents;
import net.voxelyn.api.registry.Registrar;
import org.jspecify.annotations.Nullable;

public final class SiliconicsVoxelyn implements ModInitializer {
    /** Whether Fabric API is installed. The list of mods does not name Fabric ones. */
    static final boolean FABRIC_API = present("net.fabricmc.fabric.api.loot.v3.LootTableEvents");
    private static boolean present(String name) {
        try {
            Class.forName(name, false, SiliconicsVoxelyn.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    @Override public void onInitialize(ModContext ctx) {
        VoxelynPlatform.ctx = ctx;
        Siliconics.init();
        register(ctx);
        AddTable.TYPES.register(ctx);
        if (FABRIC_API) FabricLoot.register();
        VoxelynConfig.register(ctx);
        VoxelynPlatform.permissions(ctx.permissions());
        Stores.register();
        ctx.registries().dataPack(Part.REGISTRY, Part.CODEC, Part.CODEC);
        ctx.registries().dataPack(MatterCost.REGISTRY, MatterCost.CODEC, null);
        ctx.registries().dataPack(PadOre.REGISTRY, PadOre.CODEC, null);
        ctx.network().playToClient(Packets.ToClient.TYPE, Packets.ToClient.CODEC);
        ctx.network().playToServer(Packets.ToServer.TYPE, Packets.ToServer.CODEC, Packets::receive);
        recipes(ctx);

        var events = ctx.events();
        events.listen(ServerEvents.TickEnd.class, e -> {
            Stores.settle();
            lost();
            Hooks.run(Hooks.SERVER_TICK, e.server());
        });
        events.listen(ServerEvents.Started.class, e -> Hooks.run(Hooks.SERVER_STARTED, e.server()));
        events.listen(ServerEvents.Stopping.class, e -> Hooks.run(Hooks.SERVER_STOPPING, e.server()));
        events.listen(ServerEvents.Stopped.class, e -> Hooks.run(Hooks.SERVER_STOPPED, e.server()));
        events.listen(ChunkEvents.Save.class, e -> Hooks.CHUNK_SAVED.forEach(hook -> hook.accept(e.level(), e.chunk().getPos())));
        events.listen(PlayerEvents.Joined.class, e -> Hooks.run(Hooks.PLAYER_JOINED, e.player()));
        events.listen(PlayerEvents.Left.class, e -> Hooks.run(Hooks.PLAYER_LEFT, e.player()));
        events.listen(RegisterCommandsEvent.class, e -> Hooks.run(Hooks.COMMANDS, e.dispatcher()));
        events.listen(ItemEvents.Crafted.class, e -> {
            for (int i = 0; i < e.grid().getContainerSize(); i++) {
                ItemStack used = e.grid().getItem(i);
                if (!used.isEmpty()) Hooks.CRAFTED.forEach(hook -> hook.accept(e.player(), used));
            }
        });
        // What a rack unit holds would be lost when a crafter uses it up.
        events.listen(ItemEvents.CrafterCrafted.class, e -> {
            for (ItemStack used : e.input().items()) for (ItemStack held : Rack.inside(used, e.level().registryAccess())) if (!held.isEmpty()) e.remaining().add(held.copy());
        });
        events.listen(EntityJoinLevelEvent.class, VoxelynPlatform::joining);
        events.listen(EntityEvents.ChangeDimension.class, e -> { if (!Pockets.mayTravel(e.entity(), e.target().newLevel().dimension())) e.cancel(); });
        events.listen(InteractEvents.UseEntity.class, e -> {
            InteractionResult done = Hooks.entityUsed(e.player(), e.target(), e.hand());
            if (done != InteractionResult.PASS) e.cancelWith(done);
        });
        events.listen(BlockEvents.Break.class, SiliconicsVoxelyn::breaking);
        ctx.blockBehaviours().extend(Cables.BLOCK, new CableParts());
        ctx.entityTicks().before(EntityTypes.ITEM, SiliconicsVoxelyn::watch);
    }

    /** A block with cables loses only the piece pointed at, and looks like its cover to blocks with joined textures. */
    private static final class CableParts implements BlockExtension {
        @Override public boolean playerDestroy(BlockState state, Level level, BlockPos pos, Player player) {
            if (level.getBlockEntity(pos) == null || !(state.getBlock() instanceof CableBlock cable)) return true;
            return cable.onDestroyedByPlayer(state, level, pos, player, player.getMainHandItem(), true, state.getFluidState());
        }
        @Override public @Nullable BlockState appearance(BlockState state, BlockAndLightGetter level, BlockPos pos, Direction side, @Nullable BlockState asker, @Nullable BlockPos askerPos) {
            return level.getBlockEntity(pos) instanceof CableEntity c ? c.cover() : null;
        }
    }

    /** The age at which the game takes away an item that lies about. */
    private static final int LIFE = 6000;
    private static final List<ItemEntity> LEAVING = new ArrayList<>();
    /** An item is not told when it lies about for too long or falls out of the world, and there is no event for it, so what is about to go is noted. */
    private static void watch(ItemEntity i) {
        if (!(i.getItem().getItem() instanceof DriveItem)) return;
        // The game's /give drops a copy for show that cannot be picked up and goes a tick later. The player has the real one.
        boolean old = i.getAge() >= LIFE - 1 && !i.hasPickUpDelay();
        if (old || i.getY() < i.level().getMinY() - 64) LEAVING.add(i);
    }
    private static void lost() {
        if (LEAVING.isEmpty()) return;
        List<ItemEntity> gone = List.copyOf(LEAVING);
        LEAVING.clear();
        for (ItemEntity i : gone) if (i.getRemovalReason() == Entity.RemovalReason.DISCARDED) DriveItem.lost(i);
    }

    /** A machine stays where it is if the player may not take it. */
    private static void breaking(BlockEvents.Break e) {
        Block block = e.state().getBlock();
        if (!(block instanceof MachineBlock)) return;
        // The upper half of a tall machine holds nothing itself.
        boolean upper = !(e.level().getBlockEntity(e.pos()) instanceof MachineEntity) && e.level().getBlockState(e.pos().below()).is(block);
        BlockPos at = upper ? e.pos().below() : e.pos();
        if (e.level().getBlockEntity(at) instanceof MachineEntity m && !Protection.mayBreak(e.player(), m)) {
            e.player().sendOverlayMessage(Component.translatable("siliconics.refused.rewire"));
            e.cancel();
        } else if (upper && block instanceof RackBlock) {
            // Breaking the upper half breaks the lower one, which holds everything.
            e.level().destroyBlock(at, !e.player().isCreative(), e.player());
            e.cancel();
        }
    }

    private static void recipes(ModContext ctx) {
        for (Reg.Entry<?> entry : Reg.entries()) {
            if (Hooks.SYNCED_RECIPES.stream().anyMatch(type -> type == entry)) ctx.network().syncRecipeTypes(entry.id);
        }
    }

    private static void register(ModContext ctx) {
        Map<ResourceKey<? extends Registry<?>>, Registrar<Object>> all = new LinkedHashMap<>();
        for (Reg.Entry<?> entry : Reg.entries()) {
            // Makes no tab, but hands over what is in it.
            if (entry.registry.equals(Registries.CREATIVE_MODE_TAB)) entry.create();
            else all.computeIfAbsent(entry.registry, SiliconicsVoxelyn::registrar).register(entry.id.getPath(), entry::create);
        }
        all.values().forEach(r -> r.register(ctx));
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Registrar<Object> registrar(ResourceKey<? extends Registry<?>> registry) { return (Registrar) Registrar.create((ResourceKey) registry, Siliconics.ID); }
}

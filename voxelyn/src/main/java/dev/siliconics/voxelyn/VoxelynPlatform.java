package dev.siliconics.voxelyn;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.voxelyn.api.ModContext;
import net.voxelyn.api.client.ClientNetwork;
import net.voxelyn.api.event.EntityJoinLevelEvent;
import net.voxelyn.api.inventory.Menus;
import net.voxelyn.api.inventory.PlayerSlots;
import net.voxelyn.api.permission.ModPermissions;
import net.voxelyn.api.permission.PermissionDefault;
import net.voxelyn.api.permission.PermissionNode;
import net.voxelyn.api.registry.GameTypes;
import net.voxelyn.api.transfer.BlockLookup;
import net.voxelyn.api.transfer.EnergyStorage;
import net.voxelyn.api.transfer.FluidStack;
import net.voxelyn.api.transfer.FluidStorage;
import net.voxelyn.api.transfer.ItemFluidStorage;
import net.voxelyn.api.transfer.ItemStorage;
import net.voxelyn.api.transfer.TransferLookups;
import net.voxelyn.api.world.FakePlayers;
import net.voxelyn.api.world.Protection;
import org.jspecify.annotations.Nullable;

public final class VoxelynPlatform implements Platform {
    /** Set before anything here is called. */
    static ModContext ctx;

    /** A permission for each command, by the name the shared code has for it. Staff find them as {@code siliconics.command.*}. */
    private static final Map<String, PermissionNode> COMMANDS = new HashMap<>();
    static void permissions(ModPermissions permissions) {
        command(permissions, "profile", "See what each network costs the server: /siliconics profile");
        command(permissions, "comms.announce", "Write to every inbox: /siliconics comms announce");
        command(permissions, "comms.mute", "Stop a player from sending messages, or let them again: /siliconics comms mute, unmute");
        command(permissions, "comms.links", "List the links between bases, with owner and place: /siliconics comms links");
        command(permissions, "comms.cut", "End a link between bases: /siliconics comms cut");
    }
    private static void command(ModPermissions permissions, String name, String description) {
        COMMANDS.put(name, permissions.node("command." + name, description, PermissionDefault.OPERATORS_AND_OWNER));
    }
    @Override public Predicate<CommandSourceStack> mayRun(String command) {
        PermissionNode node = COMMANDS.get(command);
        if (node == null) throw new IllegalArgumentException("No permission for the command " + command);
        return node.require();
    }
    /** A command can ask for one permission only, so the word before them is open. Otherwise it would hide a command that somebody was given. */
    @Override public Predicate<CommandSourceStack> seesCommands() { return Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL); }

    /** What the server sends along with a menu: written on one side, and read on the other. */
    private record Extra(@Nullable Consumer<RegistryFriendlyByteBuf> write, byte[] sent) {
        static final StreamCodec<RegistryFriendlyByteBuf, Extra> CODEC = StreamCodec.of((buf, extra) -> {
            RegistryFriendlyByteBuf own = new RegistryFriendlyByteBuf(Unpooled.buffer(), buf.registries(), buf.ids());
            extra.write.accept(own);
            byte[] bytes = new byte[own.readableBytes()];
            own.readBytes(bytes);
            own.release();
            buf.writeByteArray(bytes);
        }, buf -> new Extra(null, buf.readByteArray()));
    }

    @Override public <M extends AbstractContainerMenu> MenuType<M> menuType(MenuFactory<M> factory) {
        return GameTypes.menuType((id, inventory, extra) ->
                factory.create(id, inventory, new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(extra.sent), inventory.player.registryAccess())), Extra.CODEC);
    }
    @Override public void openMenu(ServerPlayer player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra) { Menus.open(player, menu, new Extra(extra, new byte[0])); }

    @Override public void toClient(ServerPlayer player, CustomPacketPayload payload) { ctx.serverNetwork().send(player, payload); }
    @Override public void toServer(CustomPacketPayload payload) { ClientNetwork.sendToServer(payload); }

    @Override public boolean holdsResources(Level level, BlockEntity entity) {
        if (hasResources(level, entity, null)) return true;
        for (Direction side : Direction.values()) if (hasResources(level, entity, side)) return true;
        return false;
    }
    private static boolean hasResources(Level level, BlockEntity entity, @Nullable Direction side) {
        BlockPos pos = entity.getBlockPos();
        BlockState state = entity.getBlockState();
        return TransferLookups.ITEM_STORAGE.find(level, pos, state, entity, side) != null
                || TransferLookups.FLUID_STORAGE.find(level, pos, state, entity, side) != null
                || TransferLookups.ENERGY_STORAGE.find(level, pos, state, entity, side) != null;
    }

    @Override public BlockState applyCoverItem(Level level, BlockEntity entity, ItemStack stack) {
        entity.applyComponentsFromItemStack(stack);
        return entity.getBlockState();
    }

    public record Cover(BlockEntity entity) implements CoverModel {}
    @Override public CoverModel coverModel(BlockEntity entity) { return new Cover(entity); }

    @Override public void facesChanged(Level level, BlockPos pos) { if (level instanceof ServerLevel server) BlockLookup.invalidate(server, pos); }

    /** Voxelyn makes the tab itself, so there is none to return. */
    @Override public @Nullable CreativeModeTab tab(Component title, Supplier<ItemStack> icon, Consumer<Consumer<ItemStack>> items) {
        ctx.content().creativeTab("siliconics:main", tab -> tab.title(title).icon(icon).contents((parameters, out) -> items.accept(out::accept)));
        return null;
    }

    /** Voxelyn trusts the dimensions of installed mods by itself. */
    @Override public void trust(MinecraftServer server) {}
    /** The game writes over the old file here, so {@link dev.siliconics.Saves} keeps a spare of each. */
    @Override public boolean swapsSavedData() { return false; }
    @Override public boolean modLoaded(String id) { return ctx.mods().isLoaded(id); }
    @Override public String version(String id) { return ctx.mods().get(id).orElseThrow().version().toString(); }

    @Override public List<ItemStack> worn(Player player) {
        return PlayerSlots.types().stream().flatMap(type -> PlayerSlots.get(player, type).stream()).filter(stack -> !stack.isEmpty()).toList();
    }

    @Override public @Nullable Drained drain(ItemStack container) {
        ItemFluidStorage fluids = held(container);
        // On a copy, so this only asks what would happen.
        FluidStack out = fluids == null ? FluidStack.empty() : fluids.drain(Long.MAX_VALUE, false);
        return out.isEmpty() ? null : new Drained(out.fluid(), out.components(), out.amount(), fluids.container());
    }
    @Override public @Nullable Filled fill(ItemStack container, Fluid fluid, DataComponentPatch patch, long max) {
        ItemFluidStorage fluids = max <= 0 ? null : held(container);
        long in = fluids == null ? 0 : fluids.fill(FluidStack.of(fluid, max, patch), false);
        return in <= 0 ? null : new Filled(fluids.container(), in);
    }
    private static @Nullable ItemFluidStorage held(ItemStack container) { return container.isEmpty() ? null : TransferLookups.ITEM_FLUID_STORAGE.find(container.copyWithCount(1)); }

    @Override public @Nullable ResKey fluidIn(RegistryAccess registries, ItemStack stack) {
        FluidStorage fluids = held(stack);
        if (fluids == null) return null;
        for (int i = 0; i < fluids.tanks(); i++) if (!fluids.get(i).isEmpty()) return Stores.key(Keys.in(registries), fluids.get(i));
        return null;
    }

    @Override public boolean mayPlace(ServerPlayer player, BlockPos pos) { return Protection.mayPlace(player, player.level(), pos); }
    @Override public boolean mayBreak(ServerLevel level, BlockPos pos, UUID owner) { return Protection.mayFor(Protection.Action.BREAK, owner, level, pos); }

    /** Protection mods judge the owner, who need not be online. */
    private static ServerPlayer standIn(ServerLevel level, UUID owner) { return FakePlayers.get(level, owner, "[Siliconics]"); }

    @Override public boolean place(ServerLevel level, BlockPos pos, Direction facing, ItemStack stack, UUID owner) {
        if (!Protection.mayFor(Protection.Action.PLACE, owner, level, pos)) return false;
        ServerPlayer player = standIn(level, owner);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        try {
            return stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), facing.getOpposite(), pos, false))).consumesAction();
        } finally {
            player.getInventory().clearContent();
        }
    }

    @Override public @Nullable List<ItemStack> use(ServerLevel level, BlockPos pos, Direction face, ItemStack stack, UUID owner) {
        if (!Protection.mayFor(Protection.Action.INTERACT, owner, level, pos)) return null;
        ServerPlayer player = standIn(level, owner);
        Vec3 at = Vec3.atCenterOf(pos);
        player.snapTo(at.x + face.getStepX(), at.y + face.getStepY() - player.getEyeHeight(), at.z + face.getStepZ(),
                face.getAxis().isVertical() ? 0 : face.getOpposite().toYRot(), face == Direction.UP ? 90 : face == Direction.DOWN ? -90 : 0);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        try {
            BlockHitResult hit = new BlockHitResult(at.relative(face, 0.5), face, pos, false);
            if (!player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit).consumesAction()) return null;
            List<ItemStack> held = new ArrayList<>();
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) if (!player.getInventory().getItem(i).isEmpty()) held.add(player.getInventory().getItem(i));
            return held;
        } finally {
            player.getInventory().clearContent();
        }
    }

    private static @Nullable List<ItemStack> caught;
    static void joining(EntityJoinLevelEvent event) {
        if (caught == null || !event.canCancel() || event.entity().getClass() != ItemEntity.class) return;
        caught.add(((ItemEntity) event.entity()).getItem().copy());
        event.cancel();
    }
    @Override public List<ItemStack> catching(Runnable what) {
        List<ItemStack> out = new ArrayList<>(), before = caught;
        caught = out;
        try {
            what.run();
        } finally {
            caught = before;
        }
        return out;
    }

    @Override public boolean loadChunk(ServerLevel level, BlockPos owner, ChunkPos chunk, boolean on) {
        String by = "block@" + owner.asLong();
        return on ? ctx.chunkTickets().forceLoad(level, chunk, by) : ctx.chunkTickets().release(level, chunk, by);
    }

    @Override public Neighbour neighbour(ServerLevel level, BlockPos pos, Direction side) {
        var items = TransferLookups.ITEM_STORAGE.cache(level, pos);
        var fluids = TransferLookups.FLUID_STORAGE.cache(level, pos);
        var energy = TransferLookups.ENERGY_STORAGE.cache(level, pos);
        return new Neighbour() {
            private @Nullable ItemStorage lastItems;
            private @Nullable FluidStorage lastFluids;
            private @Nullable EnergyStorage lastEnergy;
            private @Nullable ResourcePort itemPort, fluidPort;
            private @Nullable EnergyPort energyPort;

            /** The next block may lie in a chunk that is on its way out, where changes are no longer saved. */
            private boolean gone() { return !level.isLoaded(pos); }

            @Override public @Nullable ResourcePort items() {
                if (gone()) return null;
                ItemStorage now = Stores.through(items.find(side));
                if (now != lastItems) { lastItems = now; itemPort = now == null ? null : Stores.port(now) instanceof ResourcePort own ? own : new Ports.Items(now, level.registryAccess()); }
                return itemPort;
            }
            @Override public @Nullable ResourcePort fluids() {
                if (gone()) return null;
                FluidStorage now = Stores.through(fluids.find(side));
                if (now != lastFluids) { lastFluids = now; fluidPort = now == null ? null : Stores.port(now) instanceof ResourcePort own ? own : new Ports.Fluids(now, level.registryAccess()); }
                return fluidPort;
            }
            @Override public @Nullable EnergyPort energy() {
                if (gone()) return null;
                EnergyStorage now = energy.find(side);
                if (now != lastEnergy) { lastEnergy = now; energyPort = now == null ? null : new Ports.Energy(now); }
                return energyPort;
            }
        };
    }
}

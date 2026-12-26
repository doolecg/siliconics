package dev.siliconics.neoforge.compat;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.impl.node.externalstorage.ExternalStorageNetworkNode;
import com.refinedmods.refinedstorage.api.network.impl.node.iface.InterfaceNetworkNode;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.ResourceKey;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.api.storage.Storage;
import com.refinedmods.refinedstorage.api.storage.external.ExternalStorageProvider;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.api.storage.externalstorage.ExternalStorageProviderFactory;
import com.refinedmods.refinedstorage.common.storage.externalstorage.AbstractExternalStorageBlockEntity;
import com.refinedmods.refinedstorage.common.support.resource.FluidResource;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import com.refinedmods.refinedstorage.neoforge.api.RefinedStorageNeoForgeApi;
import com.refinedmods.refinedstorage.neoforge.storage.externalstorage.FluidHandlerExternalStorageProviderFactory;
import com.refinedmods.refinedstorage.neoforge.storage.externalstorage.ItemHandlerPlatformExternalStorageProviderFactory;
import dev.siliconics.Keys;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.ResKey;
import dev.siliconics.neoforge.StorageNetworks;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.ResourcePort;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import org.jspecify.annotations.Nullable;

/** Whole-network storage through an unconfigured Interface or an Access plate. */
public final class SiliconicsRefinedStorage implements StorageNetworks {
    static final Actor ACTOR = () -> "Siliconics";
    private static final Map<Storage, WeakReference<PlateStorage>> PLATES = new WeakHashMap<>();
    private static final int KEY_CACHE_SIZE = 16_384;

    public static void install() {
        StorageNetworks.ALL.add(new SiliconicsRefinedStorage());
        var factories = RefinedStorageApi.INSTANCE.getExternalStorageProviderFactories();
        if (factories instanceof List<ExternalStorageProviderFactory> list) {
            // Refined Storage combines the results of all factories. Suppress its handler view of an Access plate.
            list.replaceAll(factory -> factory instanceof ItemHandlerPlatformExternalStorageProviderFactory
                    || factory instanceof FluidHandlerExternalStorageProviderFactory
                    ? (level, pos, face) -> withoutPlate(factory.create(level, pos, face), level, pos, face)
                    : factory);
            list.addFirst(PlateStorage::new);
        }
    }

    private static @Nullable CableEntity cableAt(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CableEntity cable ? cable : null;
    }

    private static boolean hasAccess(ServerLevel level, BlockPos pos, Direction face) {
        CableEntity cable = cableAt(level, pos);
        // With a machine card on the plate it takes results, which Refined Storage finds by the handlers of the loader.
        return cable != null && cable.intakeAt(face) == null && (cable.accessAt(face, false) != null || cable.accessAt(face, true) != null);
    }

    private static ExternalStorageProvider withoutPlate(ExternalStorageProvider fallback, ServerLevel level, BlockPos pos, Direction face) {
        return new ExternalStorageProvider() {
            @Override public Iterator<ResourceAmount> iterator() {
                return hasAccess(level, pos, face) ? List.<ResourceAmount>of().iterator() : fallback.iterator();
            }
            @Override public long insert(ResourceKey key, long amount, Action action, Actor actor) {
                return hasAccess(level, pos, face) ? 0 : fallback.insert(key, amount, action, actor);
            }
            @Override public long extract(ResourceKey key, long amount, Action action, Actor actor) {
                return hasAccess(level, pos, face) ? 0 : fallback.extract(key, amount, action, actor);
            }
        };
    }

    @Override public Link link(ServerLevel level, BlockPos pos, Direction side) {
        var cache = BlockCapabilityCache.create(RefinedStorageNeoForgeApi.INSTANCE.getNetworkNodeContainerProviderCapability(), level, pos, side);
        return new Link() {
            private @Nullable InterfaceNetworkNode node() {
                var provider = cache.getCapability();
                if (provider == null) return null;
                for (var container : provider.getContainers()) {
                    if (!(container.getNode() instanceof InterfaceNetworkNode node)) continue;
                    var exports = node.getExportState();
                    for (int slot = 0; slot < exports.getSlots(); slot++) {
                        if (exports.getRequestedResource(slot) != null) return null;
                    }
                    return node;
                }
                return null;
            }

            private final ResourceKeys keys = new ResourceKeys(level);
            private final ResourcePort items = new RefinedStoragePort(level, pos, this::storage, keys, ResKey.Kind.ITEM);
            private final ResourcePort fluids = new RefinedStoragePort(level, pos, this::storage, keys, ResKey.Kind.FLUID);

            private @Nullable StorageNetworkComponent storage() {
                InterfaceNetworkNode node = node();
                if (node == null || !node.isActive() || node.getNetwork() == null) return null;
                return node.getNetwork().getComponent(StorageNetworkComponent.class);
            }

            @Override public @Nullable ResourcePort items() { return node() == null ? null : items; }
            @Override public @Nullable ResourcePort fluids() { return node() == null ? null : fluids; }
        };
    }

    private static final class PlateStorage implements ExternalStorageProvider {
        private final ServerLevel level;
        private final BlockPos pos;
        private final Direction face;
        private final ResourceKeys keys;
        private boolean listedPlate;

        private PlateStorage(ServerLevel level, BlockPos pos, Direction face) {
            this.level = level;
            this.pos = pos.immutable();
            this.face = face;
            keys = new ResourceKeys(level);
            if (level.getBlockEntity(pos.relative(face)) instanceof AbstractExternalStorageBlockEntity external) {
                for (var container : external.getContainerProvider().getContainers()) {
                    if (container.getNode() instanceof ExternalStorageNetworkNode node) {
                        PLATES.put(node.getStorage(), new WeakReference<>(this));
                    }
                }
            }
        }

        private Faces.@Nullable Access access(boolean fluid) {
            CableEntity cable = cableAt(level, pos);
            Faces.Access access = cable == null || cable.intakeAt(face) != null ? null : cable.accessAt(face, fluid);
            return access == null ? null : access.own();
        }

        @Override public Iterator<ResourceAmount> iterator() {
            listedPlate = hasAccess(level, pos, face);
            if (!listedPlate) return List.<ResourceAmount>of().iterator();
            List<ResourceAmount> contents = new ArrayList<>();
            for (boolean fluid : new boolean[]{false, true}) {
                Faces.Access access = access(fluid);
                if (access == null) continue;
                access.each((key, amount) -> {
                    ResourceKey resource = keys.resource(key);
                    if (resource != null) contents.add(new ResourceAmount(resource, amount));
                });
            }
            return contents.iterator();
        }

        private long transfer(ResourceKey resource, long amount, Action action, Actor actor, boolean in) {
            if (actor == ACTOR || amount <= 0) return 0;
            ResKey key = keys.key(resource);
            Faces.Access access = key == null ? null : access(key.kind() == ResKey.Kind.FLUID);
            if (access == null) return 0;
            long moved = access.can(key, amount, in);
            if (action == Action.EXECUTE && moved > 0) {
                access.hold(key, moved, in);
                access.move(key, moved, in);
            }
            return moved;
        }

        @Override public long insert(ResourceKey key, long amount, Action action, Actor actor) {
            return transfer(key, amount, action, actor, true);
        }

        @Override public long extract(ResourceKey key, long amount, Action action, Actor actor) {
            return transfer(key, amount, action, actor, false);
        }
    }

    private static boolean listedPlate(Storage storage) {
        var ref = PLATES.get(storage);
        PlateStorage plate = ref == null ? null : ref.get();
        return plate != null && plate.listedPlate;
    }

    static long plateCount(StorageNetworkComponent root, ResourceKey key) {
        long[] amount = {0};
        root.hasSource(storage -> {
            if (listedPlate(storage)) for (ResourceAmount entry : storage.getAll()) {
                if (entry.resource().equals(key)) amount[0] += entry.amount();
            }
            return false;
        });
        return amount[0];
    }

    static Map<ResourceKey, Long> plateCounts(StorageNetworkComponent root) {
        Map<ResourceKey, Long> counts = new HashMap<>();
        root.hasSource(storage -> {
            if (listedPlate(storage)) {
                for (ResourceAmount entry : storage.getAll()) counts.merge(entry.resource(), entry.amount(), Long::sum);
            }
            return false;
        });
        return counts;
    }

    static final class ResourceKeys {
        private final Keys keys;
        private final Map<ResourceKey, ResKey> toKeys = cache();
        private final Map<ResKey, ResourceKey> toResources = cache();

        ResourceKeys(ServerLevel level) { keys = Keys.in(level.registryAccess()); }

        private static <K, V> Map<K, V> cache() {
            return new LinkedHashMap<>(32, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) { return size() > KEY_CACHE_SIZE; }
            };
        }

        @Nullable ResKey key(ResourceKey resource) {
            return toKeys.computeIfAbsent(resource, r -> switch (r) {
                case ItemResource item -> keys.of(item.item(), item.components());
                case FluidResource fluid -> keys.of(fluid.fluid(), fluid.components());
                default -> null;
            });
        }

        @Nullable ResourceKey resource(ResKey key) {
            return toResources.computeIfAbsent(key, k -> {
                var patch = keys.patch(k);
                if (patch == null) return null;
                var item = Keys.item(k);
                if (item != null) return new ItemResource(item, patch);
                var fluid = Keys.fluid(k);
                return fluid == null ? null : new FluidResource(fluid, patch);
            });
        }
    }
}

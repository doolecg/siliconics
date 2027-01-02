package dev.siliconics.test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeAccess;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FuelValues;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;
import org.jspecify.annotations.Nullable;

/**
 * The blocks and block entities of a test as the game of a player has them. It knows only what the server sent, and it takes
 * that as a client does: a chunk carries no update tag without anything in it.
 */
final class ClientCopy extends Level {
    private final ServerLevel server;
    private final AABB area;
    private final Map<BlockPos, BlockState> states = new HashMap<>();
    private final Map<BlockPos, BlockEntity> entities = new HashMap<>();

    /** @param area the blocks it follows, in the world */
    ClientCopy(ServerLevel server, AABB area) {
        super(server.getServer().getWorldData().overworldData(), server.dimension(), server.registryAccess(), server.dimensionTypeRegistration(), true, false, 0, 0);
        this.server = server;
        this.area = area;
    }

    /** What a player has who comes here now: every chunk as it would be sent, and nothing from before. */
    static ClientCopy arriving(ServerLevel server, AABB area) {
        ClientCopy out = new ClientCopy(server, area);
        out.each(pos -> out.state(pos, server.getBlockState(pos)));
        out.each(pos -> { if (server.getBlockEntity(pos) instanceof BlockEntity be) out.arrive(pos, be.getUpdateTag(server.registryAccess())); });
        return out;
    }

    void each(Consumer<BlockPos> seen) {
        for (BlockPos p : BlockPos.betweenClosed((int) area.minX, (int) area.minY, (int) area.minZ, (int) area.maxX - 1, (int) area.maxY - 1, (int) area.maxZ - 1)) seen.accept(p.immutable());
    }
    private boolean follows(BlockPos p) { return area.contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    // ------------------------------------------------------------------ what the server sends
    void take(Object packet) {
        if (packet instanceof BundlePacket<?> all) all.subPackets().forEach(this::take);
        else if (packet instanceof ClientboundBlockUpdatePacket p) state(p.getPos(), p.getBlockState());
        else if (packet instanceof ClientboundSectionBlocksUpdatePacket p) p.runUpdates((pos, state) -> state(pos.immutable(), state));
        else if (packet instanceof ClientboundBlockEntityDataPacket p) { if (getBlockEntity(p.getPos()) instanceof BlockEntity be && be.getType() == p.getType()) data(p.getPos(), p.getTag()); }
        else if (packet instanceof ClientboundLevelChunkWithLightPacket p) chunk(p);
    }
    private void chunk(ClientboundLevelChunkWithLightPacket p) {
        each(pos -> {
            if (pos.getX() >> 4 != p.getX() || pos.getZ() >> 4 != p.getZ()) return;
            states.remove(pos);
            entities.remove(pos);
            // The packet was made at the end of the last tick, and whatever came after that has a packet of its own.
            state(pos, server.getBlockState(pos));
        });
        p.getChunkData().getBlockEntitiesTagsConsumer(p.getX(), p.getZ()).accept((pos, type, tag) -> { if (tag != null) arrive(pos.immutable(), tag); });
    }
    /** As a chunk does it: a block that only changes its state keeps its block entity. */
    private void state(BlockPos pos, BlockState now) {
        if (!follows(pos)) return;
        BlockState was = states.put(pos, now);
        BlockEntity be = entities.get(pos);
        if (be != null && (was == null || !was.is(now.getBlock()) || !be.isValidBlockState(now))) { entities.remove(pos); be = null; }
        if (be != null) be.setBlockState(now);
        else if (now.getBlock() instanceof EntityBlock b && b.newBlockEntity(pos, now) instanceof BlockEntity made) {
            made.setLevel(this);
            entities.put(pos, made);
        }
    }
    private void arrive(BlockPos pos, CompoundTag tag) { if (!tag.isEmpty()) data(pos, tag); }
    private void data(BlockPos pos, CompoundTag tag) {
        BlockEntity be = entities.get(pos);
        if (be != null) be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registryAccess(), tag.copy()));
    }

    @Override public BlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) { return entities.get(pos); }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public boolean isLoaded(BlockPos pos) { return true; }

    // ------------------------------------------------------------------ what a level has to have besides
    @Override public void sendBlockUpdated(BlockPos pos, BlockState was, BlockState now, int flags) {}
    @Override public void playSeededSound(@Nullable Entity except, double x, double y, double z, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {}
    @Override public void playSeededSound(@Nullable Entity except, Entity at, Holder<SoundEvent> sound, SoundSource source, float volume, float pitch, long seed) {}
    @Override public void explode(@Nullable Entity source, @Nullable DamageSource damage, @Nullable ExplosionDamageCalculator calculator, double x, double y, double z, float radius, boolean fire,
            ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large, WeightedList<ExplosionParticleInfo> blocks, Holder<SoundEvent> sound) {}
    @Override public void setRespawnData(LevelData.RespawnData data) {}
    @Override public LevelData.RespawnData getRespawnData() { return server.getRespawnData(); }
    @Override public @Nullable Entity getEntity(int id) { return null; }
    @Override public List<EnderDragonPart> dragonParts() { return List.of(); }
    @Override public TickRateManager tickRateManager() { return server.tickRateManager(); }
    @Override public @Nullable MapItemSavedData getMapData(MapId id) { return null; }
    @Override public void destroyBlockProgress(int id, BlockPos pos, int progress) {}
    @Override public Scoreboard getScoreboard() { return server.getScoreboard(); }
    @Override public WorldBorder getWorldBorder() { return server.getWorldBorder(); }
    @Override public RecipeAccess recipeAccess() { return server.recipeAccess(); }
    @Override public ClockManager clockManager() { return server.clockManager(); }
    @Override public EnvironmentAttributeSystem environmentAttributes() { return server.environmentAttributes(); }
    @Override protected LevelEntityGetter<Entity> getEntities() {
        return new LevelEntityGetter<>() {
            @Override public @Nullable Entity get(int id) { return null; }
            @Override public @Nullable Entity get(UUID id) { return null; }
            @Override public Iterable<Entity> getAll() { return List.of(); }
            @Override public <U extends Entity> void get(EntityTypeTest<Entity, U> test, AbortableIterationConsumer<U> seen) {}
            @Override public void get(AABB box, Consumer<Entity> seen) {}
            @Override public <U extends Entity> void get(EntityTypeTest<Entity, U> test, AABB box, AbortableIterationConsumer<U> seen) {}
        };
    }
    @Override public LevelTickAccess<Block> getBlockTicks() { return BlackholeTickAccess.emptyLevelList(); }
    @Override public LevelTickAccess<Fluid> getFluidTicks() { return BlackholeTickAccess.emptyLevelList(); }
    @Override public ChunkSource getChunkSource() { return server.getChunkSource(); }
    @Override public void levelEvent(@Nullable Entity except, int type, BlockPos pos, int data) {}
    @Override public void gameEvent(Holder<GameEvent> event, Vec3 at, GameEvent.Context context) {}
    @Override public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) { return server.getUncachedNoiseBiome(x, y, z); }
    @Override public int getSeaLevel() { return server.getSeaLevel(); }
    @Override public String gatherChunkSourceStats() { return ""; }
    @Override public PotionBrewing potionBrewing() { return server.potionBrewing(); }
    @Override public FuelValues fuelValues() { return server.fuelValues(); }
    @Override public FeatureFlagSet enabledFeatures() { return server.enabledFeatures(); }
    @Override public List<? extends Player> players() { return List.of(); }
}

package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.common.util.ITeleporter;
import org.jspecify.annotations.Nullable;

/** What newer versions can do with an entity. */
public final class Entities {
    private Entities() {}
    public static RegistryAccess registryAccess(Entity e) { return RegistryAccess.GAME; }
    public static BlockPos blockPosition(Entity e) { return new BlockPos(MathHelper.floor(e.posX), MathHelper.floor(e.posY), MathHelper.floor(e.posZ)); }
    public static Vec3d position(Entity e) { return new Vec3d(e.posX, e.posY, e.posZ); }
    public static Vec3d getEyePosition(Entity e) { return e.getPositionEyes(1); }
    public static Vec3d getDeltaMovement(Entity e) { return new Vec3d(e.motionX, e.motionY, e.motionZ); }
    public static double distanceToSqr(Entity e, Vec3d v) { return e.getDistanceSq(v.x, v.y, v.z); }
    public static void setYRot(Entity e, float yaw) { e.rotationYaw = yaw; }
    public static void resetFallDistance(Entity e) { e.fallDistance = 0; }
    public static @Nullable ScorePlayerTeam getTeam(Entity e) { return e.getTeam() instanceof ScorePlayerTeam t ? t : null; }
    public static Collection<Entity> getIndirectPassengers(Entity e) { return e.getRecursivePassengers(); }
    public static Stream<Entity> getSelfAndPassengers(Entity e) { return Stream.concat(Stream.of(e), e.getPassengers().stream().flatMap(Entities::getSelfAndPassengers)); }
    public static @Nullable EntityType<?> getType(Entity e) { ResourceLocation id = EntityList.getKey(e); return id == null ? null : new EntityType<>(id); }
    public static CommandSourceStack createCommandSourceStack(Entity e) { return new CommandSourceStack(e, e instanceof EntityPlayerMP p ? CommandSourceStack.level(p) : 0, false); }

    /**
     * Moves an entity with all that ride on it. On 1.12.2 another world gives a copy of everything but players, so whoever asked must go
     * on with what comes back. Null when something forbade it.
     */
    public static @Nullable Entity changeDimension(Entity e, DimensionTransition to) {
        List<Entity> riders = new ArrayList<>(e.getPassengers());
        for (Entity r : riders) r.dismountRidingEntity();
        Entity out = alone(e, to);
        if (out == null) { for (Entity r : riders) r.startRiding(e, true); return null; }
        for (Entity r : riders) {
            Entity there = changeDimension(r, to);
            if (there != null) there.startRiding(out, true);
        }
        return out;
    }
    private static @Nullable Entity alone(Entity e, DimensionTransition to) {
        Vec3d at = to.pos();
        Entity out = e;
        if (e.isRiding()) e.dismountRidingEntity();
        if (e.world == to.level()) {
            if (e instanceof EntityPlayerMP p) p.connection.setPlayerLocation(at.x, at.y, at.z, to.yaw(), to.pitch());
            else { e.setLocationAndAngles(at.x, at.y, at.z, to.yaw(), to.pitch()); e.world.updateEntityWithOptionalForce(e, false); }
        } else {
            ITeleporter put = (world, who, yaw) -> {
                if (who instanceof EntityPlayerMP p) p.connection.setPlayerLocation(at.x, at.y, at.z, to.yaw(), to.pitch());
                else who.setLocationAndAngles(at.x, at.y, at.z, to.yaw(), to.pitch());
            };
            int number = to.level().provider.getDimension();
            if (e instanceof EntityPlayerMP p) {
                if (!net.minecraftforge.common.ForgeHooks.onTravelToDimension(p, number)) return null;
                p.server.getPlayerList().transferPlayerToDimension(p, number, put);
            } else {
                e.setPortal(blockPosition(e));
                e.timeUntilPortal = 0;
                out = e.changeDimension(number, put);
            }
        }
        if (out == null) return null;
        out.motionX = to.speed().x;
        out.motionY = to.speed().y;
        out.motionZ = to.speed().z;
        to.after().onTransition(out);
        return out;
    }
}

package com.createastronautics.space;

import com.createastronautics.CreateAstronautics;
import com.createastronautics.ModDimensions;
import com.createastronautics.config.Config;
import com.createastronautics.network.SeamlessTransitionPayload;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.platform.SableEventPlatform;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * How things travel between worlds - Sable ships with everyone aboard, and anyone flying on their own.
 *
 * <ul>
 *   <li>Climb past a world's {@link CelestialBody#exitHeight} (the Overworld's is
 *       {@link Config#SPACE_TRANSITION_HEIGHT}) and you come out in Deep Space just off that world, over the
 *       matching spot.</li>
 *   <li>Out in Deep Space, every world but the Earth pulls on what's near it, so ships and people can fall
 *       into orbit around it; drop inside one (the Earth included) and you're taken down into its
 *       dimension.</li>
 * </ul>
 *
 * A ship carries everything connected to it and everyone aboard, via {@link SubLevelWarper}, and arrives at
 * rest, so anyone standing on deck rather than seated isn't left behind by it. Someone on their own arrives
 * in the sky a couple of hundred blocks over the ground, with Slow Falling to come down on, rather than as
 * high up as a ship comes in.
 *
 * Follows Create-Cosmonautics' SpaceTransitionHandler (dev.devce.rocketnautics.content.physics), minus its
 * orbital simulation - https://github.com/CosmonauticsTeam/Create-Cosmonautics - GPLv3-licensed; see LICENSE.
 */
@EventBusSubscriber(modid = CreateAstronautics.MODID)
public final class SpaceTransitionHandler {
    // Players this close to a ship's bounds count as aboard it - generous, since a fast-moving ship's deck
    // can be a few blocks away from where someone standing on it was last ticked.
    private static final double PLAYER_CAPTURE_MARGIN = 10.0;
    private static final Vector3dc NO_SPIN = new Vector3d();
    // Someone arriving on their own comes in high over the ground - up in the sky, but not so high the trip
    // down takes all day - and floats down on Slow Falling.
    private static final int SOLO_LANDING_HEIGHT = 200;
    private static final int SOLO_LANDING_SLOW_FALL_TICKS = 60 * 20;
    // A player falls 0.08 blocks per tick per tick at the Overworld's gravity; Sable's ships fall at
    // CelestialBody's 11 blocks per second per second.
    private static final double PLAYER_GRAVITY_PER_SABLE_GRAVITY = 0.08 / 11.0;

    private SpaceTransitionHandler() {}

    public static void init() {
        SableEventPlatform.INSTANCE.onPhysicsTick(SpaceTransitionHandler::onPhysicsTick);
    }

    /** Where to go from somewhere, and where to come out there. */
    private record Route(ResourceKey<Level> to, Vec3 arrival) {}

    /** Where something at {@code pos} in {@code from} has to be moved to now, or null if nowhere. */
    @Nullable
    private static Route route(Level level, Vec3 pos) {
        SkyTime time = SkyTime.of(level, 0.0F);
        if (level.dimension() == ModDimensions.DEEP_SPACE) {
            for (CelestialBody body : CelestialBody.ALL) {
                if (body.contains(pos, time)) {
                    return new Route(body.dimension(), body.arrivalFor(pos, time));
                }
            }
            return null;
        }
        CelestialBody body = CelestialBody.byDimension(level.dimension());
        if (body != null && pos.y > body.exitHeight()) {
            return new Route(ModDimensions.DEEP_SPACE, body.departureFor(pos, Config.TRANSITION_SAFE_OFFSET.get(), time));
        }
        return null;
    }

    private static void onPhysicsTick(SubLevelPhysicsSystem physicsSystem, double timeStep) {
        ServerLevel level = physicsSystem.getLevel();
        ServerSubLevelContainer container = ServerSubLevelContainer.getContainer(level);
        if (container == null) {
            return;
        }
        boolean inDeepSpace = level.dimension() == ModDimensions.DEEP_SPACE;
        if (!inDeepSpace && CelestialBody.byDimension(level.dimension()) == null) {
            return;
        }

        // Snapshotted by id rather than iterated directly - warping removes the ship (and everything
        // connected to it) from this container mid-loop.
        List<UUID> shipIds = container.getAllSubLevels().stream().map(SubLevel::getUniqueId).toList();
        for (UUID id : shipIds) {
            if (!(container.getSubLevel(id) instanceof ServerSubLevel ship) || ship.isRemoved()) {
                continue;
            }
            RigidBodyHandle handle = physicsSystem.getPhysicsHandle(ship);
            if (handle == null || !handle.isValid()) {
                continue;
            }

            Vector3dc p = ship.logicalPose().position();
            Vec3 pos = new Vec3(p.x(), p.y(), p.z());
            Route route = route(level, pos);
            if (route == null) {
                if (inDeepSpace) {
                    pull(handle, pos, timeStep);
                }
                continue;
            }
            ServerLevel destination = level.getServer().getLevel(route.to());
            if (destination == null) {
                continue;
            }
            try {
                transfer(ship, level, destination, new Vector3d(route.arrival().x, route.arrival().y, route.arrival().z));
            } catch (Exception e) {
                CreateAstronautics.LOGGER.error("Failed to move ship {} from {} to {}", id,
                        level.dimension().location(), destination.dimension().location(), e);
            }
        }
    }

    /**
     * Every world's gravity, near enough to feel it - added straight to the ship's velocity rather than as a
     * force, so every part of a ship falls together however heavy, the way things really fall.
     */
    private static void pull(RigidBodyHandle handle, Vec3 pos, double timeStep) {
        Vec3 gravity = CelestialBody.totalGravityAt(pos);
        if (gravity.lengthSqr() > 0.0) {
            handle.addLinearAndAngularVelocity(new Vector3d(gravity.x * timeStep, gravity.y * timeStep, gravity.z * timeStep), NO_SPIN);
        }
    }

    /**
     * Someone flying on their own - not aboard a ship, which takes everyone on it along by itself - gets
     * pulled by the worlds they're near and taken down into one they fly into, the same as a ship would.
     */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)
                || player.isPassenger()) {
            return;
        }
        boolean inDeepSpace = level.dimension() == ModDimensions.DEEP_SPACE;
        if (!inDeepSpace && CelestialBody.byDimension(level.dimension()) == null) {
            return;
        }
        Vec3 pos = Sable.HELPER.projectOutOfSubLevel(level, player.position());
        if (isNearShip(level, pos)) {
            return;
        }

        Route route = route(level, pos);
        if (route != null) {
            ServerLevel destination = level.getServer().getLevel(route.to());
            if (destination != null) {
                travelAlone(player, destination, route.arrival());
            }
            return;
        }

        if (inDeepSpace && !player.isSpectator() && !player.getAbilities().flying && !player.onGround()) {
            Vec3 gravity = CelestialBody.totalGravityAt(pos);
            if (gravity.lengthSqr() > 0.0) {
                player.setDeltaMovement(player.getDeltaMovement().add(gravity.scale(PLAYER_GRAVITY_PER_SABLE_GRAVITY)));
                player.hurtMarked = true;
            }
        }
    }

    private static boolean isNearShip(ServerLevel level, Vec3 pos) {
        ServerSubLevelContainer container = ServerSubLevelContainer.getContainer(level);
        if (container == null) {
            return false;
        }
        for (SubLevel subLevel : container.getAllSubLevels()) {
            if (subLevel instanceof ServerSubLevel ship && !ship.isRemoved()
                    && ship.boundingBox().toMojang().inflate(PLAYER_CAPTURE_MARGIN).contains(pos)) {
                return true;
            }
        }
        return false;
    }

    private static void travelAlone(ServerPlayer player, ServerLevel destination, Vec3 arrival) {
        double y = arrival.y;
        boolean landing = destination.dimension() != ModDimensions.DEEP_SPACE;
        if (landing) {
            // The ground's height is only known once the chunk there is loaded - unloaded, it reads as the very
            // bottom of the world - so it's loaded (generating it if need be) first.
            int x = Mth.floor(arrival.x);
            int z = Mth.floor(arrival.z);
            destination.getChunk(x >> 4, z >> 4);
            int ground = destination.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            y = Math.min(y, ground + SOLO_LANDING_HEIGHT);
        }
        PacketDistributor.sendToPlayer(player, new SeamlessTransitionPayload(true));
        player.teleportTo(destination, arrival.x, y, arrival.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        player.resetFallDistance();
        if (landing && !player.getAbilities().flying) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, SOLO_LANDING_SLOW_FALL_TICKS, 0, false, false, true));
        }
    }

    private static void transfer(ServerSubLevel ship, ServerLevel source, ServerLevel destination, Vector3d arrival) {
        Vector3d shipPos = new Vector3d(ship.logicalPose().position());
        // Players go first and are re-seated afterwards, rather than being left to the generic entity pass
        // in SubLevelWarper - that way the seamless-transition packet reaches them before the dimension
        // change does, and whatever seat they were in is remembered across it.
        AABB captureBox = ship.boundingBox().toMojang().inflate(PLAYER_CAPTURE_MARGIN);
        Map<ServerPlayer, UUID> riding = new HashMap<>();
        for (ServerPlayer player : source.getPlayers(candidate -> captureBox.contains(candidate.position()))) {
            PacketDistributor.sendToPlayer(player, new SeamlessTransitionPayload(true));
            Entity vehicle = player.getVehicle();
            if (vehicle != null) {
                riding.put(player, vehicle.getUUID());
            }

            Vec3 worldPos = Sable.HELPER.projectOutOfSubLevel(source, player.position());
            player.teleportTo(destination,
                    arrival.x + (worldPos.x - shipPos.x),
                    arrival.y + (worldPos.y - shipPos.y),
                    arrival.z + (worldPos.z - shipPos.z),
                    player.getYRot(), player.getXRot());
            player.resetFallDistance();
        }

        SubLevelWarper.warpSubLevel(ship, destination, arrival);

        riding.forEach((player, vehicleId) -> {
            Entity vehicle = destination.getEntity(vehicleId);
            if (vehicle != null) {
                player.startRiding(vehicle, true);
            }
        });
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new SeamlessTransitionPayload(false));
        }
    }
}

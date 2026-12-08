package com.createastronautics.space;

import com.createastronautics.CreateAstronautics;
import com.createastronautics.ModDimensions;
import com.createastronautics.config.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * A world in the solar system Deep Space is: a giant block at a fixed place in it, turning on its tilted
 * axis, with its own dimension for its surface. The Sun is off to one side ({@link #SUN}); the Earth, the Moon
 * and the planets are around it, in their real order outwards, all about Deep Space Y 0 (Deep Space has no
 * bottom to fall out of - see DeepSpaceVoidMixin). Their sizes are the real ones at one block to the kilometre -
 * {@link #halfSize} is the real radius; the distances are squeezed a long way down (the Sun is 150,000 blocks
 * from the Earth), or the trip would take days.
 *
 * <p>A world's dimension is its whole surface, unrolled like a map: X is how far round it is (longitude), Z
 * how far north or south (latitude), each block of either worth {@link #surfaceScale} blocks across it - so
 * where you fly into it is where you come down, and the same spot on it always lands you in the same place.
 * Since it turns, that spot comes round past you once a day. The middle of the map faces the Sun at that
 * dimension's noon - its day and night follow its turning, sunrise to sunrise once a {@link Spin#dayLength}.
 * The Earth's map is the Overworld, and its day the Overworld's own.
 *
 * <p>Every world but the Earth (unless {@link Config#EARTH_GRAVITY}) pulls on what's near it with its own
 * real surface gravity, weaker with distance, so a ship can fall into low orbit round it and stay there
 * going sideways fast enough ({@link #orbitSpeed}). See {@link SpaceTransitionHandler}.
 */
public record CelestialBody(String name, ResourceKey<Level> dimension, Vec3 centre, double halfSize, double surfaceScale,
                            DoubleSupplier arrivalHeightSupplier, DoubleSupplier exitHeightSupplier, Spin spin) {
    /** Sable's Overworld gravity, in blocks per second squared - each world's is its share of this. */
    private static final double EARTH_GRAVITY = 11.0;
    private static final double SURFACE_ARRIVAL_HEIGHT = 700.0;
    private static final double SURFACE_EXIT_HEIGHT = 1000.0;
    // Latitude stops just short of the poles, where longitude stops meaning anything.
    private static final double MAX_LATITUDE = Math.PI / 2.0 - 1.0e-4;

    /** Where the Sun is - a light in the sky, not somewhere you can go. */
    public static final Vec3 SUN = new Vec3(0.0, 0.0, -150000.0);
    public static final double SUN_HALF_SIZE = 8000.0;

    public static final CelestialBody EARTH = new CelestialBody("earth", Level.OVERWORLD, new Vec3(0.0, 0.0, 0.0), 6371.0, 4.0,
            () -> Config.SPACE_TRANSITION_HEIGHT.get() - Config.TRANSITION_SAFE_OFFSET.get(), Config.SPACE_TRANSITION_HEIGHT::get,
            Spin.EARTH);
    public static final CelestialBody MOON = surface("moon", ModDimensions.MOON, new Vec3(28010.0, 3576.0, 10131.0), 1737.0, Spin.MOON);
    public static final CelestialBody MERCURY = surface("mercury", ModDimensions.MERCURY, new Vec3(33296.0, 0.0, -102448.0), 2440.0, Spin.MERCURY);
    public static final CelestialBody VENUS = surface("venus", ModDimensions.VENUS, new Vec3(-37092.0, 0.0, -48090.0), 6052.0, Spin.VENUS);
    public static final CelestialBody MARS = surface("mars", ModDimensions.MARS, new Vec3(59166.0, 0.0, 70811.0), 3390.0, Spin.MARS);

    public static final List<CelestialBody> ALL = List.of(EARTH, MOON, MERCURY, VENUS, MARS);

    private static CelestialBody surface(String name, ResourceKey<Level> dimension, Vec3 centre, double halfSize, Spin spin) {
        return new CelestialBody(name, dimension, centre, halfSize, 2.0, () -> SURFACE_ARRIVAL_HEIGHT, () -> SURFACE_EXIT_HEIGHT, spin);
    }

    // ---- Identity ----

    public Component displayName() {
        return Component.translatable(CreateAstronautics.MODID + ".body." + name);
    }

    public ResourceLocation texture() {
        return CreateAstronautics.id("textures/environment/" + name + ".png");
    }

    public double exitHeight() {
        return exitHeightSupplier.getAsDouble();
    }

    // ---- Turning, and the day it makes ----

    /** The tilted axis it turns about, in Deep Space - its north pole's direction. */
    public Vector3d axis() {
        return tilt().transform(new Vector3d(0.0, 1.0, 0.0));
    }

    private Quaterniond tilt() {
        return new Quaterniond().rotateZ(Math.toRadians(spin.axialTilt()));
    }

    /**
     * How far through its day it is: 0 at noon at the middle of its map, a half at midnight there. Every
     * world runs off the Overworld's day clock - so /time, sleeping and the doDaylightCycle rule work
     * everywhere - with its own day stretched to its own length (see {@link #localDayTime}).
     */
    public double timeOfDay(SkyTime time) {
        return SkyTime.overworldTimeOfDay(localDayTime(time.dayTime() + time.partialTick()));
    }

    /**
     * The day clock read as this world's time of day, on the Overworld's 0-24000 scale (0 sunrise, 6000 noon,
     * 12000 sunset, 18000 midnight): the Earth's is the Overworld's own, every other world's goes round once
     * per its own day.
     */
    public double localDayTime(double dayTime) {
        if (this == EARTH) {
            return dayTime;
        }
        long length = spin.dayLength();
        double intoDay = dayTime % length;
        if (intoDay < 0) {
            intoDay += length;
        }
        return intoDay * 24000.0 / length;
    }

    /** The day clock for this world's {@code localTime} (0-24000) on the {@code day}th of its days. */
    public long dayTimeFor(long day, long localTime) {
        return day * spin.dayLength() + Math.round(localTime * (double) spin.dayLength() / 24000.0);
    }

    /** Which of its own days the day clock is on. */
    public long dayNumber(long dayTime) {
        return Math.floorDiv(dayTime, spin.dayLength());
    }

    public long dayLength() {
        return spin.dayLength();
    }

    /**
     * How it's turned at this moment, from its own frame (north pole up, the middle of its map facing +Z) into
     * Deep Space's. It's turned so the middle of its map faces the Sun exactly at noon there, and round from
     * there by however far through the day it is.
     */
    public Quaterniond orientation(SkyTime time) {
        return new Quaterniond(tilt()).rotateY(Math.PI * 2.0 * timeOfDay(time) - noonOffset());
    }

    /** How far round the middle of its map is from facing the Sun, about its axis, before it's turned at all. */
    private double noonOffset() {
        Vector3d axis = axis();
        Vector3d sun = new Vector3d(SUN.x - centre.x, SUN.y - centre.y, SUN.z - centre.z);
        Vector3d middle = tilt().transform(new Vector3d(0.0, 0.0, 1.0));
        sun.fma(-sun.dot(axis), axis).normalize();
        middle.fma(-middle.dot(axis), axis).normalize();
        return Math.atan2(axis.dot(new Vector3d(sun).cross(middle)), sun.dot(middle));
    }

    // ---- Where things are on it ----

    /** A point in Deep Space in its own turned frame, relative to its centre. */
    private Vector3d toLocal(Vec3 deepSpacePos, SkyTime time) {
        return orientation(time).transformInverse(new Vector3d(deepSpacePos.x - centre.x, deepSpacePos.y - centre.y, deepSpacePos.z - centre.z));
    }

    /** Whether a point in Deep Space is inside it - where a ship gets taken down to it. */
    public boolean contains(Vec3 deepSpacePos, SkyTime time) {
        Vector3d local = toLocal(deepSpacePos, time);
        return Math.max(Math.abs(local.x), Math.max(Math.abs(local.y), Math.abs(local.z))) < halfSize;
    }

    /** Whether it's in the way, looking from {@code from} at {@code to} (both in Deep Space). */
    public boolean blocks(Vec3 from, Vec3 to, SkyTime time) {
        Vector3d start = toLocal(from, time);
        Vector3d along = toLocal(to, time).sub(start);
        double near = 0.0;
        double far = 1.0;
        for (int axis = 0; axis < 3; axis++) {
            double o = start.get(axis);
            double d = along.get(axis);
            if (Math.abs(d) < 1.0e-9) {
                if (Math.abs(o) > halfSize) {
                    return false;
                }
                continue;
            }
            double t1 = (-halfSize - o) / d;
            double t2 = (halfSize - o) / d;
            near = Math.max(near, Math.min(t1, t2));
            far = Math.min(far, Math.max(t1, t2));
            if (near > far) {
                return false;
            }
        }
        return true;
    }

    /** How far a point in Deep Space is from its nearest side - zero or less inside it. */
    public double altitude(Vec3 deepSpacePos, SkyTime time) {
        Vector3d local = toLocal(deepSpacePos, time);
        double x = Math.max(0.0, Math.abs(local.x) - halfSize);
        double y = Math.max(0.0, Math.abs(local.y) - halfSize);
        double z = Math.max(0.0, Math.abs(local.z) - halfSize);
        double outside = Math.sqrt(x * x + y * y + z * z);
        return outside > 0.0 ? outside : Math.max(Math.abs(local.x), Math.max(Math.abs(local.y), Math.abs(local.z))) - halfSize;
    }

    /** Whether a point in Deep Space is low enough over it to count as being in low orbit of it. */
    public boolean inLowOrbit(Vec3 deepSpacePos, SkyTime time) {
        double altitude = altitude(deepSpacePos, time);
        return altitude >= 0.0 && altitude <= halfSize * Config.LOW_ORBIT_ALTITUDE.get();
    }

    /** Where in its dimension something that flew into it at {@code deepSpacePos} comes down. */
    public Vec3 arrivalFor(Vec3 deepSpacePos, SkyTime time) {
        Vector3d direction = toLocal(deepSpacePos, time).normalize();
        double longitude = Math.atan2(direction.x, direction.z);
        double latitude = Math.asin(Math.max(-1.0, Math.min(1.0, direction.y)));
        double unit = halfSize * surfaceScale;
        return new Vec3(longitude * unit, arrivalHeightSupplier.getAsDouble(), -latitude * unit);
    }

    /** The direction, in Deep Space, from its centre to the spot on its map at {@code x}, {@code z}. */
    private Vector3d surfaceDirection(double x, double z, SkyTime time) {
        double unit = halfSize * surfaceScale;
        double longitude = x / unit;
        double latitude = Math.max(-MAX_LATITUDE, Math.min(MAX_LATITUDE, -z / unit));
        Vector3d local = new Vector3d(Math.sin(longitude) * Math.cos(latitude), Math.sin(latitude), Math.cos(longitude) * Math.cos(latitude));
        return orientation(time).transform(local);
    }

    /** How far out from its centre its surface is, going in {@code direction} (in its own frame) - it's a block. */
    private double surfaceDistance(Vector3d localDirection) {
        return halfSize / Math.max(Math.abs(localDirection.x), Math.max(Math.abs(localDirection.y), Math.abs(localDirection.z)));
    }

    /**
     * Where in Deep Space something leaving it from {@code surfacePos} in its dimension comes out: straight out
     * from the matching spot on it, {@code clearance} blocks off its surface, so it can't fall straight back in.
     */
    public Vec3 departureFor(Vec3 surfacePos, double clearance, SkyTime time) {
        Vector3d direction = surfaceDirection(surfacePos.x, surfacePos.z, time);
        double out = surfaceDistance(orientation(time).transformInverse(new Vector3d(direction))) + clearance;
        return centre.add(direction.x * out, direction.y * out, direction.z * out);
    }

    /**
     * How the sky looks from the spot on its map at {@code x}, {@code z}: the turn from that spot's own east,
     * up and south (a dimension's X, Y and Z) into Deep Space's - up straight out from its centre, north
     * towards its north pole.
     */
    public Quaterniond skyFrame(double x, double z, SkyTime time) {
        Vector3d up = surfaceDirection(x, z, time);
        Vector3d north = axis().fma(-axis().dot(up), up);
        if (north.lengthSquared() < 1.0e-8) {
            north = new Vector3d(1.0, 0.0, 0.0).fma(-up.x, up);
        }
        north.normalize();
        Vector3d south = new Vector3d(north).negate();
        Vector3d east = new Vector3d(north).cross(up);
        return new Quaterniond().setFromNormalized(new Matrix3d(east, up, south));
    }

    // ---- Gravity ----

    /** How hard it pulls at its surface, in blocks per second squared. */
    public double surfaceGravity() {
        return ModDimensions.gravityScale(dimension) * EARTH_GRAVITY;
    }

    public boolean pulls() {
        return this != EARTH || Config.EARTH_GRAVITY.get();
    }

    /**
     * Its pull on anything at {@code deepSpacePos}, in blocks per second squared: its surface gravity, falling
     * off with the square of the distance from its centre, and nothing past the edge of its well.
     */
    public Vec3 gravityAt(Vec3 deepSpacePos) {
        if (!pulls()) {
            return Vec3.ZERO;
        }
        Vec3 toCentre = centre.subtract(deepSpacePos);
        double distance = toCentre.length();
        if (distance < halfSize || distance > halfSize * Config.GRAVITY_WELL_RADII.get()) {
            return Vec3.ZERO;
        }
        double strength = surfaceGravity() * (halfSize / distance) * (halfSize / distance);
        return toCentre.scale(strength / distance);
    }

    /** How fast, sideways, something at {@code deepSpacePos} has to go to circle it instead of falling in. */
    public double orbitSpeed(Vec3 deepSpacePos) {
        return Math.sqrt(surfaceGravity() * halfSize * halfSize / Math.max(halfSize, deepSpacePos.distanceTo(centre)));
    }

    // ---- Lookups ----

    @Nullable
    public static CelestialBody byDimension(ResourceKey<Level> dimension) {
        for (CelestialBody body : ALL) {
            if (body.dimension == dimension) {
                return body;
            }
        }
        return null;
    }

    /** The combined pull of every world on a point in Deep Space. */
    public static Vec3 totalGravityAt(Vec3 deepSpacePos) {
        Vec3 total = Vec3.ZERO;
        for (CelestialBody body : ALL) {
            total = total.add(body.gravityAt(deepSpacePos));
        }
        return total;
    }
}

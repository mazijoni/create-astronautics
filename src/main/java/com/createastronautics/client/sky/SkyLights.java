package com.createastronautics.client.sky;

import com.createastronautics.ModDimensions;
import com.createastronautics.space.CelestialBody;
import com.createastronautics.space.SkyTime;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Where the light in the sky is really coming from, as drawn by {@link SolarSystemRenderer}: the direction of
 * the Sun, and of whatever lights the night - the Moon over the Earth, the Earth over the Moon - in the
 * world's own axes (x east, y up, z south). Shaders light and shadow the world from these (see
 * {@code compat.iris}), so the light on the ground comes from the Sun and Moon you can see.
 *
 * @param sun   towards the Sun
 * @param night towards what lights the night - straight away from the Sun where there's nothing up there to
 *              do it (as vanilla's moon always is), or where it's set
 * @param day   whether the Sun's the light to go by: it's up, or there's no ground to hide it (Deep Space)
 */
public record SkyLights(Vector3f sun, Vector3f night, boolean day) {
    // The Sun counts as up a touch before it clears the horizon, as vanilla's daylight does.
    private static final float SUNRISE_HEIGHT = -0.02F;

    /** The skies this mod draws (the Earth's, every other world's and Deep Space's), or null for any other. */
    public static @Nullable SkyLights now(float partialTick) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        SkyTime time = SkyTime.of(level, partialTick);
        if (level.dimension() == ModDimensions.DEEP_SPACE) {
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Vec3 here = Sable.HELPER.projectOutOfSubLevel(level, camera);
            Vector3f sun = direction(CelestialBody.SUN.subtract(here), null);
            return new SkyLights(sun, new Vector3f(sun).negate(), true);
        }
        CelestialBody body = CelestialBody.byDimension(level.dimension());
        if (body == null) {
            return null;
        }
        // The same viewpoint and turn as that world's sky is drawn from.
        Vec3 viewpoint = body.departureFor(Vec3.ZERO, 0.0, time);
        Quaterniond toSky = body.skyFrame(0.0, 0.0, time).conjugate();
        Vector3f sun = direction(CelestialBody.SUN.subtract(viewpoint), toSky);
        CelestialBody nightLight = body == CelestialBody.EARTH ? CelestialBody.MOON
                : body == CelestialBody.MOON ? CelestialBody.EARTH : null;
        Vector3f night = nightLight == null ? null : direction(nightLight.centre().subtract(viewpoint), toSky);
        if (night == null || night.y < 0.0F) {
            night = new Vector3f(sun).negate();
        }
        return new SkyLights(sun, night, sun.y > SUNRISE_HEIGHT);
    }

    /** Whichever of the two is lighting things now - what casts the shadows. */
    public Vector3f light() {
        return day ? sun : night;
    }

    private static Vector3f direction(Vec3 offset, @Nullable Quaterniond toSky) {
        Vector3d d = new Vector3d(offset.x, offset.y, offset.z).normalize();
        if (toSky != null) {
            toSky.transform(d);
        }
        return new Vector3f((float) d.x, (float) d.y, (float) d.z);
    }
}

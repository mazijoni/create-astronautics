package com.createastronautics.client.compat.iris;

import com.createastronautics.CreateAstronautics;
import com.createastronautics.ModDimensions;
import com.createastronautics.client.sky.SpaceFadeFogHandler;
import com.createastronautics.space.CelestialBody;
import com.createastronautics.space.SkyTime;
import com.createastronautics.client.sky.SkyLights;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.util.function.DoubleSupplier;

/**
 * Shaders (Iris) light and shadow the world from a sun and moon of their own, worked out from the time of day
 * alone: the sun on a fixed east-west arc, the moon always straight opposite. Over any world this mod draws
 * the sky of, the mixins in {@code mixin} swap those for {@link SkyLights} - the Sun and Moon (or Earth) you
 * can see - so the light on the ground, its colour through the day and the shadows all come from them.
 *
 * <p>Nothing here needs Iris to build or run: the mixins only apply if Iris is there, and the one thing of
 * Iris's this needs to call - the camera's turn, to put the light in view space - is looked up by name.
 */
public final class IrisSkyLights {
    // Iris puts the sun and moon this far off, in its uniforms.
    private static final float CELESTIAL_DISTANCE = 100.0F;
    private static MethodHandle gbufferModelView;
    private static boolean lookedUp;
    private static MethodHandle shaderPackInUse;
    private static boolean apiLookedUp;
    private static MethodHandle pipelineGetter, getPhase, setPhase;
    private static Class<?> phaseClass;
    private static boolean phaseLookedUp;
    private static boolean uniformsFailed;
    // The shader pack's, as Iris last loaded one - 0 (no lean) is Iris's own default.
    private static volatile float sunPathRotation;
    private static final float DEEP_SPACE_LOWEST_SUN = 0.2F;
    private static final float OTHER_WORLDS_NIGHT_TINT = 0.2F;

    private IrisSkyLights() {}

    /** Whether a shader pack is drawing the world right now - false without Iris, or with shaders switched off. */
    public static boolean shadersOn() {
        if (!apiLookedUp) {
            apiLookedUp = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                Object instance = lookup.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
                shaderPackInUse = lookup.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(instance);
            } catch (ClassNotFoundException e) {
                // No Iris - no shaders.
            } catch (Throwable e) {
                CreateAstronautics.LOGGER.warn("Couldn't ask Iris whether shaders are on", e);
            }
        }
        if (shaderPackInUse == null) {
            return false;
        }
        try {
            return (boolean) shaderPackInUse.invoke();
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * Iris's {@code sunAngle} - how far round its day the sun is, 0 at sunrise, 0.25 at noon - put where the
     * mod's Sun really is, or NaN to leave it be. Plenty of packs (BSL among them) don't go by the sun
     * position Iris hands them, but work out their own from this angle: always on the same arc, east to
     * west through the sky, leant over by the pack's own {@code sunPathRotation}. So this is the point on
     * that arc as high up (or down) as the real Sun, on the same side of the sky, so a pack's day and night
     * and light colour go with it. By night it's the moon's turn, so then it's the light of the night that's
     * put where it really is. (BSL and its kind are also told to draw and light by the real Sun itself: see
     * {@link ShaderSunPatch}.)
     *
     * <p>Out in Deep Space it's always day; a pack can't light a world from below its horizon (it calls that
     * night), so there the Sun is never put lower than a little above it.
     */
    public static float sunAngle() {
        SkyLights lights = now();
        if (lights == null) {
            return Float.NaN;
        }
        // By night a pack puts the moon - and its glow - straight opposite its sun: so then its sun goes
        // straight opposite whatever's really lighting the night, the Moon over the Earth say.
        Vector3f sun = lights.day() ? new Vector3f(lights.sun()) : new Vector3f(lights.night()).negate();
        if (inDeepSpace() && sun.y < DEEP_SPACE_LOWEST_SUN) {
            float across = (float) Math.sqrt(1.0 - DEEP_SPACE_LOWEST_SUN * DEEP_SPACE_LOWEST_SUN);
            float horizontal = (float) Math.sqrt(sun.x * sun.x + sun.z * sun.z);
            sun = horizontal < 1.0E-4F ? new Vector3f(0.0F, 1.0F, 0.0F)
                    : new Vector3f(sun.x / horizontal * across, DEEP_SPACE_LOWEST_SUN, sun.z / horizontal * across);
        }
        // The pack's sun, at an angle a round the sky from midday, is (-sin a, cos a cos r, -cos a sin r) for a
        // path leant over by r. Nearest the real Sun, that's where a points straight at it...
        // As high up (or down) as the real one, on the same side of the sky - so however bright the pack makes
        // the day goes with the real Sun's height. (Where it draws its sun, those that are patched take from
        // the real one: see ShaderSunPatch.)
        double cosR = Math.cos(Math.toRadians(sunPathRotation));
        double a = Math.copySign(Math.acos(Math.clamp(sun.y / cosR, -1.0, 1.0)), -sun.x);
        // a is what vanilla calls the sky angle (times a full turn); Iris's sunAngle runs a quarter-day ahead.
        double skyAngle = a / (Math.PI * 2.0);
        return (float) (skyAngle + 0.25 - Math.floor(skyAngle + 0.25));
    }

    /**
     * How much air there is between the camera and space, for shader packs (see {@link ShaderSunPatch}): 1 for
     * a world with air - and anywhere this mod doesn't draw the sky of - thinning to 0 on the way up out of
     * it, and 0 out in Deep Space or on an airless world. Without air there's nothing to glow round the Sun,
     * catch its light in shafts or brighten the horizon.
     */
    public static float air() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return 1.0F;
        }
        if (level.dimension() == ModDimensions.DEEP_SPACE) {
            return 0.0F;
        }
        CelestialBody body = CelestialBody.byDimension(level.dimension());
        if (body == null) {
            return 1.0F;
        }
        if (body == CelestialBody.MOON || body == CelestialBody.MERCURY) {
            return 0.0F;
        }
        return 1.0F - SpaceFadeFogHandler.climbed(body, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y);
    }

    /**
     * How much of its own colour a shader pack's night light keeps (see {@link ShaderSunPatch}). BSL's is a
     * strong teal - moonlight, the way films do it - which turns a world of red sand olive. That's the Earth's
     * moonlight, so it stays there (and anywhere else this mod doesn't draw the sky of); over every other
     * world, and out in Deep Space, it's mostly grey.
     */
    public static float nightTint() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return 1.0F;
        }
        if (level.dimension() == ModDimensions.DEEP_SPACE) {
            return OTHER_WORLDS_NIGHT_TINT;
        }
        CelestialBody body = CelestialBody.byDimension(level.dimension());
        return body == null || body == CelestialBody.EARTH ? 1.0F : OTHER_WORLDS_NIGHT_TINT;
    }

    /**
     * 0 when a world's between the camera and the Sun, 1 otherwise - for a shader pack's lens flare, which
     * only checks whether anything solid hides the Sun and so shone straight through a world in front of it.
     * Only out in Deep Space can you get near enough to one for that to happen.
     */
    public static float sunShows() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level.dimension() != ModDimensions.DEEP_SPACE) {
            return 1.0F;
        }
        Vec3 here = Sable.HELPER.projectOutOfSubLevel(level, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        SkyTime time = SkyTime.of(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        for (CelestialBody body : CelestialBody.ALL) {
            if (body.blocks(here, CelestialBody.SUN, time)) {
                return 0.0F;
            }
        }
        return 1.0F;
    }

    /**
     * How many blocks lower than it is a shader pack should take the bottom of the world to be: as good as
     * infinitely, out in Deep Space, which has no bottom (its worlds reach thousands of blocks below the lowest
     * block), and not at all anywhere else.
     */
    public static float noFloor() {
        return inDeepSpace() ? 1.0e7F : 0.0F;
    }

    /**
     * Hands a shader pack the mod's own uniforms, as Iris sets up a program's - called with Iris's
     * {@code UniformHolder}, which is only got at by name, so nothing here needs Iris to build.
     */
    public static void addUniforms(Object holder) {
        try {
            Class<?> frequency = Class.forName("net.irisshaders.iris.gl.uniform.UniformUpdateFrequency");
            Class<?> holderType = Class.forName("net.irisshaders.iris.gl.uniform.UniformHolder");
            Object perFrame = frequency.getField("PER_FRAME").get(null);
            var uniform1f = holderType.getMethod("uniform1f", frequency, String.class, DoubleSupplier.class);
            uniform1f.invoke(holder, perFrame, ShaderSunPatch.AIR_UNIFORM, (DoubleSupplier) IrisSkyLights::air);
            uniform1f.invoke(holder, perFrame, ShaderSunPatch.NIGHT_TINT_UNIFORM, (DoubleSupplier) IrisSkyLights::nightTint);
            uniform1f.invoke(holder, perFrame, ShaderSunPatch.SUN_SHOWS_UNIFORM, (DoubleSupplier) IrisSkyLights::sunShows);
            uniform1f.invoke(holder, perFrame, ShaderSunPatch.NO_FLOOR_UNIFORM, (DoubleSupplier) IrisSkyLights::noFloor);
        } catch (Throwable e) {
            if (!uniformsFailed) {
                uniformsFailed = true;
                CreateAstronautics.LOGGER.warn("Couldn't give shaders how much air there is - they'll draw an atmosphere everywhere", e);
            }
        }
    }

    /** Iris hands this over when a shader pack loads. */
    public static void setSunPathRotation(float degrees) {
        sunPathRotation = degrees;
    }

    /**
     * How a shader pack treats what's drawn into the sky - each part of the sky Iris tells it is being drawn
     * (the sun, the moon, a resource pack's sky...) it handles its own way, and most of them would lose or
     * spoil the Sun, worlds and stars drawn here. So each of those goes as whichever part the pack draws as it
     * is: what's drawn as the Sun itself, and what's drawn as everything else.
     *
     * @param sun          the part the Sun goes as
     * @param rest         the part the worlds and stars go as
     * @param dimRest      whether the pack brightens that part, so the worlds are dimmed to make up for it
     */
    public enum SkyStyle {
        /** Draws what it's given as it is - or nothing to go on. */
        UNKNOWN(null, null, false),
        /**
         * BSL and its kind: greys out everything in the sky by night but the sun, and draws anything else
         * (a resource pack's sky, it takes it for) half see-through - stars and all showing through the worlds.
         */
        BSL("SUN", "SUN", true);

        private final @Nullable String sun;
        private final @Nullable String rest;
        private final boolean dimRest;

        SkyStyle(@Nullable String sun, @Nullable String rest, boolean dimRest) {
            this.sun = sun;
            this.rest = rest;
            this.dimRest = dimRest;
        }
    }

    private static volatile SkyStyle skyStyle = SkyStyle.UNKNOWN;
    private static @Nullable FileSystem lastPack;

    /**
     * Each file of a shader pack as Iris reads it in - telling what sort of pack it is from how it draws its
     * sky (see {@link SkyStyle}).
     */
    public static void noteShaderFile(Path path, @Nullable String source) {
        if (path.getFileSystem() != lastPack) {
            lastPack = path.getFileSystem();
            skyStyle = SkyStyle.UNKNOWN;
        }
        if (source == null) {
            return;
        }
        if (source.contains("MOON_INTENSITY * MOON_INTENSITY")) {
            skyStyle = SkyStyle.BSL;
        }
    }

    /**
     * Starts drawing the Sun ({@code sun}) or the rest of the sky, as whatever part of the sky the shader pack
     * draws as it is (see {@link SkyStyle}) - or returns null if there's no pack, or nothing to change. Hand
     * what this returns to {@link #endSky}.
     */
    public static @Nullable Object beginSky(boolean sun) {
        SkyStyle style = skyStyle;
        String phaseName = sun ? style.sun : style.rest;
        if (phaseName == null || !shadersOn() || Minecraft.getInstance().level == null) {
            return null;
        }
        Object pipeline = pipeline();
        if (pipeline == null) {
            return null;
        }
        try {
            Object previous = getPhase.invoke(pipeline);
            setPhase.invoke(pipeline, phaseClass.getField(phaseName).get(null));
            return new Object[]{pipeline, previous};
        } catch (Throwable e) {
            return null;
        }
    }

    /** Whether the worlds and stars, drawn as begun, want dimming to come out as bright as they should. */
    public static boolean dimsRest(@Nullable Object begun) {
        return begun != null && skyStyle.dimRest;
    }

    public static void endSky(@Nullable Object begun) {
        if (begun instanceof Object[] state) {
            try {
                setPhase.invoke(state[0], state[1]);
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean inDeepSpace() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.dimension() == ModDimensions.DEEP_SPACE;
    }

    private static @Nullable Object pipeline() {
        if (!phaseLookedUp) {
            phaseLookedUp = true;
            try {
                Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
                Class<?> manager = Class.forName("net.irisshaders.iris.pipeline.PipelineManager");
                Class<?> pipeline = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline");
                Class<?> phase = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPhase");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                MethodHandle getManager = lookup.findStatic(iris, "getPipelineManager", MethodType.methodType(manager));
                MethodHandle getPipeline = lookup.findVirtual(manager, "getPipelineNullable", MethodType.methodType(pipeline));
                pipelineGetter = MethodHandles.filterReturnValue(getManager, getPipeline);
                getPhase = lookup.findVirtual(pipeline, "getPhase", MethodType.methodType(phase));
                setPhase = lookup.findVirtual(pipeline, "setPhase", MethodType.methodType(void.class, phase));
                phaseClass = phase;
            } catch (Throwable e) {
                CreateAstronautics.LOGGER.warn("Couldn't find Iris's rendering phases - shaders may grey out the Sun and worlds", e);
                pipelineGetter = null;
            }
        }
        if (pipelineGetter == null) {
            return null;
        }
        try {
            return pipelineGetter.invoke();
        } catch (Throwable e) {
            return null;
        }
    }

    public static @Nullable SkyLights now() {
        return SkyLights.now(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
    }

    /** Where Iris would put the sun ({@code y > 0}) or moon ({@code y < 0}), in world space - or null to leave it be. */
    public static @Nullable Vector4f worldPosition(float y) {
        SkyLights lights = now();
        if (lights == null) {
            return null;
        }
        Vector3f d = y > 0.0F ? lights.sun() : lights.night();
        return new Vector4f(d.x * CELESTIAL_DISTANCE, d.y * CELESTIAL_DISTANCE, d.z * CELESTIAL_DISTANCE, 0.0F);
    }

    /** The same, turned into view space with the camera, as Iris's own is - or null to leave it be. */
    public static @Nullable Vector4f viewPosition(float y) {
        Vector4f world = worldPosition(y);
        Matrix4fc modelView = world == null ? null : gbufferModelView();
        return modelView == null ? null : new Matrix4f(modelView).transform(world);
    }

    private static @Nullable Matrix4fc gbufferModelView() {
        if (!lookedUp) {
            lookedUp = true;
            try {
                Class<?> state = Class.forName("net.irisshaders.iris.uniforms.CapturedRenderingState");
                MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                Object instance = lookup.findStaticGetter(state, "INSTANCE", state).invoke();
                gbufferModelView = lookup.findVirtual(state, "getGbufferModelView", MethodType.methodType(Matrix4fc.class)).bindTo(instance);
            } catch (Throwable e) {
                CreateAstronautics.LOGGER.warn("Couldn't find Iris's camera matrix - shaders will use their own sun and moon", e);
            }
        }
        if (gbufferModelView == null) {
            return null;
        }
        try {
            return (Matrix4fc) gbufferModelView.invoke();
        } catch (Throwable e) {
            return null;
        }
    }
}

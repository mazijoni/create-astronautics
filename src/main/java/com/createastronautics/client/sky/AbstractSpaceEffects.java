package com.createastronautics.client.sky;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Shared "outer space" sky for Deep Space, the Moon and the planets: no blue gradient, no sunrise colours,
 * no clouds and no vanilla sun or moon - just stars, with the solar system drawn over them by each subclass
 * (see {@link SolarSystemRenderer}). Where a world turns, its whole sky - stars and all - turns with it
 * ({@link #skyRotation}).
 *
 * The vanilla sky dome is fully replaced (skyType NONE + {@link #renderSky} always returns true), because
 * vanilla has no data-driven way to keep the starfield visible at all times while suppressing the sun/moon.
 */
public abstract class AbstractSpaceEffects extends DimensionSpecialEffects {
    /**
     * @param constantAmbientLight whether every face of every block is lit the same, as in the Nether -
     *                             right out in Deep Space, where light comes from nowhere in particular, but
     *                             not on a world's surface, where it comes down from the sky
     */
    protected AbstractSpaceEffects(boolean hasGround, boolean constantAmbientLight) {
        super(Float.NaN, hasGround, SkyType.NONE, false, constantAmbientLight);
    }

    @Override
    public @NotNull Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        return Vec3.ZERO;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Override
    @Nullable
    public float[] getSunriseColor(float timeOfDay, float partialTicks) {
        return null;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, double camX, double camY, double camZ, Matrix4f modelViewMatrix, Matrix4f projectionMatrix) {
        return true;
    }

    // Above every world's build limit, rain and snow - which vanilla draws round the camera at any height - stop.
    private static final double WEATHER_TOP = 320.0;

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture, double camX, double camY, double camZ) {
        return camY > WEATHER_TOP;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix, Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(modelViewMatrix);
        Quaternionf rotation = skyRotation(level, partialTick);
        if (rotation != null) {
            poseStack.mulPose(rotation);
        }

        RealisticStarField.render(poseStack, projectionMatrix, setupFog, starBrightness(level, partialTick),
                SpaceFadeFogHandler.starCover(camera, partialTick, rotation));
        renderCelestialBodies(poseStack, camera, level, partialTick);

        return true;
    }

    /** How the sky is turned from Deep Space's own directions - null for not at all. */
    @Nullable
    protected Quaternionf skyRotation(ClientLevel level, float partialTick) {
        return null;
    }

    /** How bright the stars are - all the way, unless there's air or daylight in the way. */
    protected float starBrightness(ClientLevel level, float partialTick) {
        return 1.0F;
    }

    /** Anything drawn in front of the starfield, in the already-turned sky - nothing by default. */
    protected void renderCelestialBodies(PoseStack poseStack, Camera camera, ClientLevel level, float partialTick) {
    }
}

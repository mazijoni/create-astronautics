package com.createastronautics.client.sky;

import com.createastronautics.CreateAstronautics;
import com.createastronautics.config.Config;
import com.createastronautics.space.CelestialBody;
import com.createastronautics.space.SkyTime;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.minecraft.client.Camera;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Climbing up off a world - the Earth or any other - towards space:
 * <ul>
 *     <li>Darkens the fog colour as the air thins out (in step with
 *     {@link RealisticOverworldEffects#spaceFade} over the Overworld) - the fog colour is also what the screen
 *     is cleared to, so it's what shows everywhere below the sky, and darkening the sky alone would leave the
 *     lower half of the view daytime-coloured.</li>
 *     <li>Fades the world you're leaving in beneath the camera, as seen from that high over it in Deep
 *     Space, once you're far above anything the game still draws - so the ground doesn't just dissolve into
 *     fog on the way up, and the world you're climbing off is there below you, turning, when you reach
 *     space.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CreateAstronautics.MODID, value = Dist.CLIENT)
public final class SpaceFadeFogHandler {
    // Fractions of the Overworld's transition height between which the Earth fades in - Y=400 (just above the
    // build limit) to Y=1000 by default.
    private static final double EARTH_FADE_START = 0.02;
    private static final double EARTH_FADE_END = 0.05;
    // Roughly where every world's ground is.
    private static final int SEA_LEVEL = 63;
    // Every other world's top is at Y 320; its air thins out between these.
    private static final double AIR_THINS_FROM = 330.0;
    private static final double AIR_GONE_AT = 650.0;
    private static final double SURFACE_FADE_LENGTH = 150.0;

    private SpaceFadeFogHandler() {}

    /** How far up out of a world's air the camera is: 0 down in it, 1 out in space. */
    public static float climbed(CelestialBody body, double cameraY) {
        if (body == CelestialBody.EARTH) {
            return RealisticOverworldEffects.spaceFade(cameraY);
        }
        return (float) Mth.clamp((cameraY - AIR_THINS_FROM) / (AIR_GONE_AT - AIR_THINS_FROM), 0.0, 1.0);
    }

    @SubscribeEvent
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        CelestialBody body = CelestialBody.byDimension(event.getCamera().getEntity().level().dimension());
        if (body == null) {
            return;
        }
        float remaining = 1.0F - climbed(body, event.getCamera().getPosition().y);
        if (remaining < 1.0F) {
            event.setRed(event.getRed() * remaining);
            event.setGreen(event.getGreen() * remaining);
            event.setBlue(event.getBlue() * remaining);
        }
    }

    // Drawn right after the sky rather than from the sky effects themselves, so it doesn't depend on those
    // having taken over from vanilla's sky - terrain and clouds still draw over it afterwards.
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || Minecraft.getInstance().level == null) {
            return;
        }
        Below below = below(event.getCamera(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (below == null) {
            return;
        }
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(event.getModelViewMatrix());
        poseStack.mulPose(below.frame());
        SolarSystemRenderer.renderBody(poseStack, below.viewpoint(), below.body(), below.time(), below.alpha());
    }

    /**
     * The world below, as the stars ({@code starFrame} turns them on from the camera's own frame, or null for
     * not at all) see it - so those it's in front of fade out as it fades in, rather than shine through it.
     * Null when there isn't one.
     */
    public static RealisticStarField.@Nullable Cover starCover(Camera camera, float partialTick, @Nullable Quaternionf starFrame) {
        Below below = below(camera, partialTick);
        if (below == null) {
            return null;
        }
        Vec3 toCentre = below.body().centre().subtract(below.viewpoint());
        double distance = toCentre.length();
        if (distance < 1.0) {
            return null;
        }
        // From the world's frame to the stars': back out of the stars' turn, into the world's.
        Quaternionf toStars = starFrame == null ? new Quaternionf() : new Quaternionf(starFrame).conjugate();
        toStars.mul(below.frame());
        Vector3f centre = toStars.transform(new Vector3f((float) (toCentre.x / distance), (float) (toCentre.y / distance), (float) (toCentre.z / distance)));
        Quaternionf turn = new Quaternionf(toStars).mul(new Quaternionf(below.body().orientation(below.time())));
        return new RealisticStarField.Cover(centre, (float) (below.body().halfSize() / distance), turn, below.alpha());
    }

    /**
     * The world you're climbing off, fading in beneath you: seen from as high above it in Deep Space as this
     * climb has got towards where it comes out there, over the matching spot - so it's the same world, the
     * same size, as the moment after - in the frame {@code frame} turns it on from the camera's.
     */
    private record Below(CelestialBody body, Vec3 viewpoint, SkyTime time, Quaternionf frame, float alpha) {}

    private static @Nullable Below below(Camera cameraState, float partialTick) {
        if (Minecraft.getInstance().level == null || cameraState.getEntity() == null) {
            return null;
        }
        CelestialBody body = CelestialBody.byDimension(cameraState.getEntity().level().dimension());
        if (body == null) {
            return null;
        }

        Vec3 camera = cameraState.getPosition();
        float alpha;
        if (body == CelestialBody.EARTH) {
            double top = Config.SPACE_TRANSITION_HEIGHT.get();
            alpha = (float) Mth.clamp((camera.y - top * EARTH_FADE_START) / (top * (EARTH_FADE_END - EARTH_FADE_START)), 0.0, 1.0);
        } else {
            alpha = (float) Mth.clamp((camera.y - AIR_THINS_FROM) / SURFACE_FADE_LENGTH, 0.0, 1.0);
        }
        if (alpha <= 0.0F) {
            return null;
        }

        SkyTime time = SkyTime.of(Minecraft.getInstance().level, partialTick);
        double climbed = Mth.clamp((camera.y - SEA_LEVEL) / (body.exitHeight() - SEA_LEVEL), 0.0, 1.0);
        Vec3 viewpoint = body.departureFor(camera, climbed * Config.TRANSITION_SAFE_OFFSET.get(), time);
        Quaternionf frame = new Quaternionf(body.skyFrame(camera.x, camera.z, time)).conjugate();
        return new Below(body, viewpoint, time, frame, alpha);
    }
}

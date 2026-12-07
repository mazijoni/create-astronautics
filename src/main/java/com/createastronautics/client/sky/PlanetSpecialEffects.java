package com.createastronautics.client.sky;

import com.createastronautics.space.CelestialBody;
import com.createastronautics.space.SkyTime;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;

/**
 * The sky over the Moon or a planet: the solar system as seen from the middle of that world's map (see
 * {@link CelestialBody}), turning overhead as the world turns - so the Sun rises in the east, crosses the
 * sky and sets, the stars wheel round at night, and the other worlds rise and set among them, each lit by
 * the Sun from where it really is. Day and night down here follow the same turning (see
 * {@code LevelTimeMixin}), so the light on the ground goes with the Sun in the sky. Blocks are lit by
 * direction, the way they are in the Overworld, rather than evenly from every side.
 *
 * <p>What changes from one world to the next is how much air there is in the way ({@link Atmosphere}).
 * The sky's colour itself comes from the world's biome (its sky and fog colours), which the sky is cleared
 * to; climbing up out of it, it fades to the black of space (see {@link SpaceFadeFogHandler}).
 */
public class PlanetSpecialEffects extends AbstractSpaceEffects {
    public enum Atmosphere {
        /** The Moon and Mercury: a black sky with every star, the Sun and the other worlds, day or night. */
        NONE,
        /** Mars: a thin, dusty sky that's butterscotch by day - the Sun shows through it, the stars and the
         *  other worlds mostly come out at night. */
        THIN,
        /** Venus: a crushing murk of cloud, glowing orange by day - nothing of space shows through it. */
        THICK
    }

    private final CelestialBody body;
    private final Atmosphere atmosphere;

    public PlanetSpecialEffects(CelestialBody body, Atmosphere atmosphere) {
        super(true, false);
        this.body = body;
        this.atmosphere = atmosphere;
    }

    @Override
    public @NotNull Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        // The air glows with its biome's fog colour by day and darkens at night - black all the time where
        // there's no air at all.
        return fogColor.multiply(brightness * 0.94F + 0.06F, brightness * 0.94F + 0.06F, brightness * 0.91F + 0.09F);
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return atmosphere == Atmosphere.THICK && SpaceFadeFogHandler.climbed(body, cameraY()) < 0.5F;
    }

    @Override
    protected Quaternionf skyRotation(ClientLevel level, float partialTick) {
        return new Quaternionf(body.skyFrame(0.0, 0.0, SkyTime.of(level, partialTick))).conjugate();
    }

    @Override
    protected float starBrightness(ClientLevel level, float partialTick) {
        float climbed = SpaceFadeFogHandler.climbed(body, cameraY());
        return switch (atmosphere) {
            case NONE -> 1.0F;
            case THIN -> Math.max(climbed, Math.min(1.0F, level.getStarBrightness(partialTick) * 2.0F));
            case THICK -> climbed;
        };
    }

    @Override
    protected void renderCelestialBodies(PoseStack poseStack, Camera camera, ClientLevel level, float partialTick) {
        float climbed = SpaceFadeFogHandler.climbed(body, camera.getPosition().y);
        float worlds = switch (atmosphere) {
            case NONE -> 1.0F;
            case THIN -> Math.max(climbed, 0.2F + 0.8F * Math.min(1.0F, level.getStarBrightness(partialTick) * 2.0F));
            case THICK -> climbed;
        };
        float sun = atmosphere == Atmosphere.THICK ? climbed : 1.0F;
        if (worlds <= 0.0F && sun <= 0.0F) {
            return;
        }
        SkyTime time = SkyTime.of(level, partialTick);
        Vec3 viewpoint = body.departureFor(Vec3.ZERO, 0.0, time);
        SolarSystemRenderer.render(poseStack, viewpoint, body, time, sun, other -> worlds);
    }

    private static double cameraY() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().y;
    }
}

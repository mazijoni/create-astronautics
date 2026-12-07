package com.createastronautics.client.sky;

import com.createastronautics.space.SkyTime;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/** Deep Space sky: the plain starfield, with the Sun, the Earth, the Moon and the planets where they really are. */
public class DeepSpaceSpecialEffects extends AbstractSpaceEffects {
    public DeepSpaceSpecialEffects() {
        super(false, true);
    }

    @Override
    protected void renderCelestialBodies(PoseStack poseStack, Camera camera, ClientLevel level, float partialTick) {
        // Aboard a ship the camera can be in the ship's own frame - where it really is is where that puts it.
        Vec3 viewpoint = Sable.HELPER.projectOutOfSubLevel(level, camera.getPosition());
        SolarSystemRenderer.render(poseStack, viewpoint, null, SkyTime.of(level, partialTick), 1.0F, body -> 1.0);
    }
}

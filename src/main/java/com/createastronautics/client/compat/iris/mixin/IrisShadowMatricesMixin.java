package com.createastronautics.client.compat.iris.mixin;

import com.createastronautics.client.compat.iris.IrisSkyLights;
import com.createastronautics.client.sky.SkyLights;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Points Iris's shadow map from the mod's own Sun (or Moon) - see IrisSkyLights - rather than along Iris's
// fixed arc, so shadows fall away from the light you can see. This is only the turn; Iris still snaps it to
// its grid and so on afterwards.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowMatrices", remap = false)
public abstract class IrisShadowMatricesMixin {
    @Inject(method = "createBaselineModelViewMatrix(Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void createastronautics$baseline(PoseStack target, float shadowAngle, float sunPathRotation, float a, float b, CallbackInfo ci) {
        SkyLights lights = IrisSkyLights.now();
        if (lights == null) {
            return;
        }
        Vector3f light = lights.light();
        // Looking from the light down onto the world, with north at the top of the shadow map - the same as
        // Iris's own at noon, and steady as the light moves.
        Vector3f up = Math.abs(light.z) > 0.99F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 0.0F, -1.0F);
        target.last().pose().identity();
        target.last().normal().identity();
        target.mulPose(new Matrix4f().setLookAlong(-light.x, -light.y, -light.z, up.x, up.y, up.z));
        ci.cancel();
    }
}

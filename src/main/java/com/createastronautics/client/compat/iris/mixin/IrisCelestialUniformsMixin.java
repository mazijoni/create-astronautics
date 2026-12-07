package com.createastronautics.client.compat.iris.mixin;

import com.createastronautics.client.compat.iris.IrisSkyLights;
import com.createastronautics.client.sky.SkyLights;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Iris's sunPosition, moonPosition and shadowLightPosition uniforms (and whether it's day, which picks between
// them) - from the mod's own Sun and Moon. See IrisSkyLights.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CelestialUniforms", remap = false)
public abstract class IrisCelestialUniformsMixin {
    @Inject(method = "getCelestialPosition(F)Lorg/joml/Vector4f;", at = @At("HEAD"), cancellable = true, remap = false)
    private void createastronautics$celestialPosition(float y, CallbackInfoReturnable<Vector4f> cir) {
        Vector4f position = IrisSkyLights.viewPosition(y);
        if (position != null) {
            cir.setReturnValue(position);
        }
    }

    @Inject(method = "getCelestialPositionInWorldSpace(F)Lorg/joml/Vector4f;", at = @At("HEAD"), cancellable = true, remap = false)
    private void createastronautics$celestialPositionInWorldSpace(float y, CallbackInfoReturnable<Vector4f> cir) {
        Vector4f position = IrisSkyLights.worldPosition(y);
        if (position != null) {
            cir.setReturnValue(position);
        }
    }

    // Packs that work out their own sun from the time of day (BSL does) - see IrisSkyLights#sunAngle.
    @Inject(method = "getSunAngle()F", at = @At("HEAD"), cancellable = true, remap = false)
    private static void createastronautics$sunAngle(CallbackInfoReturnable<Float> cir) {
        float angle = IrisSkyLights.sunAngle();
        if (!Float.isNaN(angle)) {
            cir.setReturnValue(angle);
        }
    }

    @Inject(method = "<init>(F)V", at = @At("RETURN"), remap = false)
    private void createastronautics$sunPathRotation(float sunPathRotation, CallbackInfo ci) {
        IrisSkyLights.setSunPathRotation(sunPathRotation);
    }

    @Inject(method = "isDay()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void createastronautics$isDay(CallbackInfoReturnable<Boolean> cir) {
        SkyLights lights = IrisSkyLights.now();
        if (lights != null) {
            cir.setReturnValue(lights.day());
        }
    }
}

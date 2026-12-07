package com.createastronautics.client.compat.iris.mixin;

import com.createastronautics.client.compat.iris.IrisSkyLights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The mod's own uniforms, alongside the ones Iris gives every program - see IrisSkyLights#addUniforms.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public abstract class IrisUniformsMixin {
    @Inject(method = "generalCommonUniforms", at = @At("TAIL"), remap = false)
    private static void createastronautics$addUniforms(@Coerce Object holder, @Coerce Object updateNotifier, @Coerce Object directives,
                                                      CallbackInfo ci) {
        IrisSkyLights.addUniforms(holder);
    }
}

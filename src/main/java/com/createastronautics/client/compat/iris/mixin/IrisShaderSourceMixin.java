package com.createastronautics.client.compat.iris.mixin;

import com.createastronautics.client.compat.iris.ShaderSunPatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Every shader-pack program's source, as Iris reads it in - see ShaderSunPatch.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor", remap = false)
public abstract class IrisShaderSourceMixin {
    @Inject(method = "glslPreprocessSource", at = @At("RETURN"), cancellable = true, remap = false)
    private static void createastronautics$realSun(String source, Iterable<?> defines, CallbackInfoReturnable<String> cir) {
        String patched = ShaderSunPatch.patch(source, cir.getReturnValue());
        if (patched != null) {
            cir.setReturnValue(patched);
        }
    }
}

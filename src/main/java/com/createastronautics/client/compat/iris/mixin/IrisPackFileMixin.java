package com.createastronautics.client.compat.iris.mixin;

import com.createastronautics.client.compat.iris.IrisSkyLights;
import com.createastronautics.client.compat.iris.ShaderDefaults;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

// Each file of a shader pack, as Iris reads it in - see ShaderDefaults.
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.include.IncludeGraph", remap = false)
public abstract class IrisPackFileMixin {
    @Inject(method = "readFile", at = @At("RETURN"), cancellable = true, remap = false)
    private static void createastronautics$defaults(Path path, CallbackInfoReturnable<String> cir) {
        IrisSkyLights.noteShaderFile(path, cir.getReturnValue());
        String patched = ShaderDefaults.patch(path, cir.getReturnValue());
        if (patched != null) {
            cir.setReturnValue(patched);
        }
    }
}

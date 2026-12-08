package com.createastronautics.space.mixin;

import com.createastronautics.ModDimensions;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Deep Space has no bottom: the worlds in it sit about Y 0 and reach thousands of blocks below the lowest
 * block you can place, so anything there - players, ships' passengers, dropped items - would otherwise be
 * killed by the void just for flying under the Earth.
 */
@Mixin(Entity.class)
public abstract class DeepSpaceVoidMixin {
    @Inject(method = "checkBelowWorld", at = @At("HEAD"), cancellable = true)
    private void createastronautics$noVoidInDeepSpace(CallbackInfo ci) {
        if (((Entity) (Object) this).level().dimension() == ModDimensions.DEEP_SPACE) {
            ci.cancel();
        }
    }
}

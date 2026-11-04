package com.createastronautics.space.mixin.gravity;

import com.createastronautics.ModDimensions;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Makes mobs, dropped items, arrows, falling blocks and every other entity but players fall at the local
// gravity (see ModDimensions#gravityScale). Same hook as Northstar-Redux's EntityGravityMixin
// (com.lightning.northstar.mixin.gravity) - https://github.com/Astronauts-of-Create/Northstar-Redux -
// MIT-licensed.
@Mixin(Entity.class)
public abstract class EntityGravityMixin {
    @ModifyReturnValue(method = "getGravity", at = @At("RETURN"))
    private double createastronautics$scaleGravity(double original) {
        Entity self = (Entity) (Object) this;
        // Players' is set through their gravity attribute instead, which also handles the magnetic boots
        // (see PlayerEnvironmentHandler#appliedGravityFactor).
        if (self instanceof Player) {
            return original;
        }
        return original * ModDimensions.gravityScale(self.level().dimension());
    }
}

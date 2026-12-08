package com.createastronautics.space.mixin.logistics;

import com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A frogport unloads packages addressed to itself into whatever is below it. Sat on a docking connector
 * (where the Docking Packager hands it packages), that's the connector's one-slot buffer, which passes the
 * package back across the dock where nothing takes it out again - so it just sits there stuck. Here a
 * frogport on a docking connector keeps those packages instead, to be taken out by hand or funnel like any
 * frogport with nothing below it. Pulling packages up out of the connector to send on is left alone.
 */
@Mixin(value = FrogportBlockEntity.class, remap = false)
public abstract class FrogportBlockEntityMixin {

    @Shadow
    private boolean failedLastExport;

    @Inject(method = "tryPushingToAdjacentInventories", at = @At("HEAD"), cancellable = true)
    private void createastronautics$keepPackagesOffDockingConnectors(CallbackInfo ci) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (self.getLevel() != null
                && self.getLevel().getBlockEntity(self.getBlockPos().relative(Direction.DOWN)) instanceof DockingConnectorBlockEntity) {
            failedLastExport = false;
            ci.cancel();
        }
    }
}

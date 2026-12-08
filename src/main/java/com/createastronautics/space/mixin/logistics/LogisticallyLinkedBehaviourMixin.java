package com.createastronautics.space.mixin.logistics;

import com.createastronautics.block.DockingPackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createmod.catnip.data.Pair;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Create's logistics network only knows how to read stock from, and send orders to, its own stock link
 * block entity - any other block entity carrying a link behaviour counts as an empty inventory. This lets
 * the Docking Packager answer both itself, so it can gate them on its dock (see DockingPackagerBlockEntity).
 */
@Mixin(value = LogisticallyLinkedBehaviour.class, remap = false)
public abstract class LogisticallyLinkedBehaviourMixin {

    @Inject(method = "getSummary", at = @At("HEAD"), cancellable = true)
    private void createastronautics$dockingPackagerSummary(@Nullable IdentifiedInventory ignoredHandler,
                                                           CallbackInfoReturnable<InventorySummary> cir) {
        if (((BlockEntityBehaviour) (Object) this).blockEntity instanceof DockingPackagerBlockEntity packager)
            cir.setReturnValue(packager.getDockedSummary(ignoredHandler));
    }

    @Inject(method = "processRequest", at = @At("HEAD"), cancellable = true)
    private void createastronautics$dockingPackagerRequest(ItemStack stack, int amount, String address, int linkIndex,
                                                           MutableBoolean finalLink, int orderId,
                                                           @Nullable PackageOrderWithCrafts context,
                                                           @Nullable IdentifiedInventory ignoredHandler,
                                                           CallbackInfoReturnable<Pair<PackagerBlockEntity, PackagingRequest>> cir) {
        if (((BlockEntityBehaviour) (Object) this).blockEntity instanceof DockingPackagerBlockEntity packager)
            cir.setReturnValue(packager.processDockedRequest(stack, amount, address, linkIndex, finalLink, orderId, context, ignoredHandler));
    }
}

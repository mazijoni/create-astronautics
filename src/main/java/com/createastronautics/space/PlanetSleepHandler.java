package com.createastronautics.space;

import com.createastronautics.CreateAstronautics;
import com.createastronautics.ModDimensions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.BedBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;

/**
 * Beds away from the Earth.
 * <ul>
 *     <li>On the Moon or a planet they work as in the Overworld - they set your spawn, and you can sleep
 *     through that world's night (its dimension type is "natural" and lets beds work). Vanilla wakes everyone
 *     at the Overworld's next sunrise, and only by moving the Overworld's own clock - from any other
 *     dimension, that does nothing. Here it's that world's next sunrise instead, set on the day clock every
 *     world runs off (see {@link CelestialBody#localDayTime}), the same way sleeping in the Overworld moves
 *     the time everywhere.</li>
 *     <li>In Deep Space there's nowhere to sleep (or respawn), but a bed on a ship there just says so,
 *     instead of blowing up the way it does in the Nether or the End.</li>
 * </ul>
 */
@EventBusSubscriber(modid = CreateAstronautics.MODID)
public final class PlanetSleepHandler {
    private PlanetSleepHandler() {}

    @SubscribeEvent
    public static void onSleepFinished(SleepFinishedTimeEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        CelestialBody body = CelestialBody.byDimension(level.dimension());
        if (body == null || body == CelestialBody.EARTH) {
            return;
        }
        long sunrise = body.dayTimeFor(body.dayNumber(level.getDayTime()) + 1, 0);
        event.setTimeAddition(sunrise);
        level.getServer().overworld().setDayTime(sunrise);
    }

    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().dimension() != ModDimensions.DEEP_SPACE
                || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof BedBlock)
                // Sneaking with something in hand uses that instead (placing a block against the bed, say).
                || event.getEntity().isSecondaryUseActive()
                && !(event.getEntity().getMainHandItem().isEmpty() && event.getEntity().getOffhandItem().isEmpty())) {
            return;
        }
        if (!event.getLevel().isClientSide) {
            event.getEntity().displayClientMessage(Component.translatable("createastronautics.sleep.in_space"), true);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}

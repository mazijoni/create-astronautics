package com.createastronautics.space.mixin.time;

import com.createastronautics.space.CelestialBody;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.TimeCommand;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Makes /time mean the time of day where you're standing. Every world's day runs off the Overworld's day
// clock, but the Moon's and the planets' are longer than the Overworld's (see CelestialBody#localDayTime) -
// so on one of them, "/time set night" sets the clock to that world's night, "/time add 12000" moves it on
// half of that world's day, and "/time query daytime" reads that world's time. On the Earth, or run from
// anywhere else, it's vanilla's /time.
@Mixin(TimeCommand.class)
public abstract class TimeCommandMixin {
    private static CelestialBody createastronautics$planet(CommandSourceStack source) {
        CelestialBody body = CelestialBody.byDimension(source.getLevel().dimension());
        return body == null || body == CelestialBody.EARTH ? null : body;
    }

    @Inject(method = "setTime", at = @At("HEAD"), cancellable = true)
    private static void createastronautics$setLocalTime(CommandSourceStack source, int time, CallbackInfoReturnable<Integer> cir) {
        CelestialBody body = createastronautics$planet(source);
        if (body == null) {
            return;
        }
        long dayTime = body.dayTimeFor(Math.floorDiv(time, 24000), Math.floorMod(time, 24000));
        for (ServerLevel level : source.getServer().getAllLevels()) {
            level.setDayTime(dayTime);
        }
        source.sendSuccess(() -> Component.translatable("commands.time.set", time), true);
        cir.setReturnValue((int) body.localDayTime(dayTime));
    }

    @Inject(method = "addTime", at = @At("HEAD"), cancellable = true)
    private static void createastronautics$addLocalTime(CommandSourceStack source, int amount, CallbackInfoReturnable<Integer> cir) {
        CelestialBody body = createastronautics$planet(source);
        if (body == null) {
            return;
        }
        long ticks = Math.round(amount * (double) body.dayLength() / 24000.0);
        for (ServerLevel level : source.getServer().getAllLevels()) {
            level.setDayTime(level.getDayTime() + ticks);
        }
        int now = (int) body.localDayTime(source.getLevel().getDayTime());
        source.sendSuccess(() -> Component.translatable("commands.time.set", now), true);
        cir.setReturnValue(now);
    }

    @Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
    private static void createastronautics$getLocalTime(ServerLevel level, CallbackInfoReturnable<Integer> cir) {
        CelestialBody body = CelestialBody.byDimension(level.dimension());
        if (body != null && body != CelestialBody.EARTH) {
            cir.setReturnValue((int) body.localDayTime(level.getDayTime()));
        }
    }
}

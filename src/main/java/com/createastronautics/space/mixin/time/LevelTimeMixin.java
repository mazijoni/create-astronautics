package com.createastronautics.space.mixin.time;

import com.createastronautics.space.CelestialBody;
import com.createastronautics.space.SkyTime;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

// Gives the Moon and each planet a day and night of their own, as long as it takes that world to turn once
// (see CelestialBody#timeOfDay) - still off the Overworld's day clock, so /time and sleeping move it, but
// stretched to that world's own day length rather than the Overworld's 24000 ticks.
// Everything that goes by time of day (sky light, the sky's colour, the stars coming out, mobs spawning in
// the dark) follows it from there. Level only has vanilla's default version of this, from LevelTimeAccess,
// so this adds an override rather than changing one.
@Mixin(Level.class)
public abstract class LevelTimeMixin {
    public float getTimeOfDay(float partialTick) {
        Level self = (Level) (Object) this;
        CelestialBody body = CelestialBody.byDimension(self.dimension());
        if (body == null || body == CelestialBody.EARTH) {
            return self.dimensionType().timeOfDay(self.getDayTime());
        }
        return (float) body.timeOfDay(SkyTime.of(self, partialTick));
    }
}

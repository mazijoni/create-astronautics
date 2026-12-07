package com.createastronautics.space;

import net.minecraft.world.level.Level;

/**
 * A moment of game time, as far as the solar system cares: how far round every world has turned, and what
 * time of day that makes it on each one. The same on the server, which moves ships between worlds by it, and
 * the client, which draws them by it - so what you see is where you land.
 *
 * @param gameTime    ticks since the world began - what the Sun turns by
 * @param dayTime     the day clock (/time's), which every world turns by, each over its own day length
 * @param partialTick how far into the next tick, for smooth drawing; 0 on the server
 */
public record SkyTime(long gameTime, long dayTime, float partialTick) {
    public static SkyTime of(Level level, float partialTick) {
        return new SkyTime(level.getGameTime(), level.getDayTime(), partialTick);
    }

    /**
     * The Overworld's time of day as Minecraft works it out (0 at noon, a half at midnight) - not quite
     * evenly spread round the day, so the Earth has to follow the same curve for its sun to sit where the
     * Overworld's daylight says it is.
     */
    public static double overworldTimeOfDay(double dayTime) {
        double d = dayTime / 24000.0 - 0.25;
        d -= Math.floor(d);
        double e = 0.5 - Math.cos(d * Math.PI) / 2.0;
        return (d * 2.0 + e) / 3.0;
    }
}

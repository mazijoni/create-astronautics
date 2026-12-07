package com.createastronautics.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // No public reference exists for how Sable force units relate to ship mass, so this is a tuning knob
    // to be adjusted by playtesting rather than a calibrated figure.
    public static final ModConfigSpec.DoubleValue SOLID_ROCKET_BOOSTER_THRUST = BUILDER
            .comment("Thrust applied to a Sable ship by a fully-fueled, unobstructed Solid Rocket Booster.")
            .defineInRange("solidRocketBoosterThrust", 700.0, 0.0, Double.MAX_VALUE);

    public static final ModConfigSpec.IntValue SOLID_ROCKET_BOOSTER_FUEL_BLOCK_BURN_TICKS = BUILDER
            .comment("How long, in ticks, a Solid Rocket Booster burns for on each fuel block it uses up.")
            .defineInRange("solidRocketBoosterFuelBlockBurnTicks", 200, 1, 1_000_000);

    public static final ModConfigSpec.DoubleValue SPACE_TRANSITION_HEIGHT = BUILDER
            .comment("Overworld Y level above which a Sable ship (and everyone on it), or anyone flying on their own, is moved into Deep Space.")
            .defineInRange("spaceTransitionHeight", 20000.0, 400.0, 1.0e7);

    // Keeps a freshly-arrived ship clear of the boundary it just crossed, so it can't immediately bounce
    // straight back the other way.
    public static final ModConfigSpec.DoubleValue TRANSITION_SAFE_OFFSET = BUILDER
            .comment("How far past the boundary a ship arrives after changing dimension, on either side.")
            .defineInRange("transitionSafeOffset", 1000.0, 16.0, 1.0e6);

    // Deep Space near the Earth stays weightless unless this is on, so stations parked just off it don't fall
    // back down - the Earth is still there as a sphere to fly back into.
    public static final ModConfigSpec.BooleanValue EARTH_GRAVITY = BUILDER
            .comment("Whether the Earth pulls on ships in Deep Space the way the Moon and planets do. Off, the space around it is weightless and anything left there stays put.")
            .define("earthGravity", false);

    public static final ModConfigSpec.DoubleValue GRAVITY_WELL_RADII = BUILDER
            .comment("How far out, in radii from a world's centre, its gravity pulls on ships and people in Deep Space - strongest at its surface and weaker with distance, the real way. 0 turns the pull off.")
            .defineInRange("gravityWellRadii", 4.0, 0.0, 100.0);

    public static final ModConfigSpec.DoubleValue LOW_ORBIT_ALTITUDE = BUILDER
            .comment("How high above a world's surface, as a fraction of its radius, counts as low orbit on the navigation display.")
            .defineInRange("lowOrbitAltitude", 0.5, 0.01, 10.0);

    public static final ModConfigSpec SPEC = BUILDER.build();
}

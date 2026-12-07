package com.createastronautics.space;

/**
 * How a world turns: tipped over by its real axial tilt, turning once every {@code dayLength} ticks - which
 * is also how long a day lasts on it, sunrise to sunrise.
 *
 * The tilts are the real ones. The days aren't - they're kept in the same order as the real ones, but
 * squeezed so the slowest still visibly turns: the Earth once per Minecraft day (its day is the Overworld's
 * own), Mars a few minutes slower, and the Moon, Mercury and Venus (27, 59 and 243 real days) over 3, 4 and 6
 * Minecraft days. Venus turns backwards, which its 177 degree tilt - all but upside down - takes care of on
 * its own. The Sun turns too, slowly, on its own 7 degree tilt.
 */
public record Spin(double axialTilt, long dayLength) {
    public static final Spin SUN = new Spin(7.25, 240000L);
    public static final Spin EARTH = new Spin(23.44, 24000L);
    public static final Spin MOON = new Spin(6.68, 72000L);
    public static final Spin MERCURY = new Spin(0.03, 96000L);
    public static final Spin VENUS = new Spin(177.36, 144000L);
    public static final Spin MARS = new Spin(25.19, 24660L);
}

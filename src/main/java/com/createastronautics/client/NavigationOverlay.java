package com.createastronautics.client;

import com.createastronautics.CreateAstronautics;
import com.createastronautics.ModDimensions;
import com.createastronautics.config.Config;
import com.createastronautics.space.CelestialBody;
import com.createastronautics.space.SkyTime;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import dev.ryanhcode.sable.Sable;

import java.util.Comparator;
import java.util.List;

/**
 * Deep Space navigation, top left: for each world you can fly to, the Earth included, nearest first, how far off its surface is and which way to turn to face it - relative to where you're looking, so
 * it reads the same in a pilot's seat as on foot. Down in low orbit over one, it also says how high up you
 * are and how fast you'd need to be going sideways to stay up there: slower, and its gravity brings you down
 * onto it. Hidden on the debug screen and with the HUD off.
 */
public class NavigationOverlay implements LayeredDraw.Layer {
    public static final NavigationOverlay INSTANCE = new NavigationOverlay();

    private static final int MARGIN = 6;
    private static final int TITLE_COLOR = 0x55DFFF;
    private static final int TEXT_COLOR = 0xE0E0E0;
    private static final int ORBIT_COLOR = 0x7CFF9A;
    /** Within this many degrees of dead ahead, it just says "ahead". */
    private static final float AHEAD_DEGREES = 5.0F;

    private NavigationOverlay() {
    }

    @Override
    public void render(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()
                || player.level().dimension() != ModDimensions.DEEP_SPACE) {
            return;
        }

        Font font = minecraft.font;
        // Someone aboard a ship is kept in its own frame - where they are in Deep Space is where that puts them.
        Vec3 eye = Sable.HELPER.projectOutOfSubLevel(player.level(), player.getEyePosition(deltaTracker.getGameTimeDeltaPartialTick(true)));
        int y = MARGIN;

        guiGraphics.drawString(font, Component.translatable(CreateAstronautics.MODID + ".navigation.title"), MARGIN, y, TITLE_COLOR);
        y += font.lineHeight + 2;

        SkyTime time = SkyTime.of(player.level(), deltaTracker.getGameTimeDeltaPartialTick(true));
        List<CelestialBody> bodies = CelestialBody.ALL.stream()
                .sorted(Comparator.comparingDouble(body -> body.altitude(eye, time)))
                .toList();
        for (CelestialBody body : bodies) {
            Vec3 toCentre = body.centre().subtract(eye);
            guiGraphics.drawString(font, Component.translatable(CreateAstronautics.MODID + ".navigation.body",
                    body.displayName(), distance(Math.max(0.0, body.altitude(eye, time))), bearing(player, toCentre)), MARGIN, y, TEXT_COLOR);
            y += font.lineHeight + 1;
        }

        // The Earth turns, so the spot over the Overworld's spawn comes round once a day - this is where to
        // come back down to be over it now.
        Vec3 overSpawn = CelestialBody.EARTH.departureFor(Vec3.ZERO, Config.TRANSITION_SAFE_OFFSET.get(), time);
        guiGraphics.drawString(font, Component.translatable(CreateAstronautics.MODID + ".navigation.spawn",
                distance(overSpawn.distanceTo(eye)), bearing(player, overSpawn.subtract(eye))), MARGIN, y, TEXT_COLOR);
        y += font.lineHeight + 1;

        for (CelestialBody body : bodies) {
            if (body.inLowOrbit(eye, time)) {
                y += 3;
                guiGraphics.drawString(font, Component.translatable(CreateAstronautics.MODID + ".navigation.low_orbit",
                        body.displayName(), distance(body.altitude(eye, time))), MARGIN, y, ORBIT_COLOR);
                y += font.lineHeight + 1;
                guiGraphics.drawString(font, Component.translatable(CreateAstronautics.MODID + ".navigation.orbit_speed",
                        Math.round(body.orbitSpeed(eye))), MARGIN, y, TEXT_COLOR);
                break;
            }
        }
    }

    private static String distance(double blocks) {
        return blocks >= 10000.0 ? String.format("%.1f km", blocks / 1000.0) : String.format("%,d m", Math.round(blocks));
    }

    /** Which way to turn to face {@code direction}, e.g. "35° left, 10° up", relative to the player's view. */
    private static Component bearing(LocalPlayer player, Vec3 direction) {
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        float targetYaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        float targetPitch = (float) -Math.toDegrees(Math.atan2(direction.y, horizontal));
        float yaw = Mth.wrapDegrees(targetYaw - player.getYRot());
        float pitch = targetPitch - player.getXRot();

        String key = CreateAstronautics.MODID + ".navigation.";
        Component turn = Math.abs(yaw) <= AHEAD_DEGREES ? null
                : Component.translatable(key + (yaw < 0 ? "left" : "right"), Math.round(Math.abs(yaw)));
        Component tilt = Math.abs(pitch) <= AHEAD_DEGREES ? null
                : Component.translatable(key + (pitch < 0 ? "up" : "down"), Math.round(Math.abs(pitch)));
        if (turn == null && tilt == null) {
            return Component.translatable(key + "ahead");
        }
        if (turn == null || tilt == null) {
            return turn != null ? turn : tilt;
        }
        return Component.translatable(key + "both", turn, tilt);
    }
}

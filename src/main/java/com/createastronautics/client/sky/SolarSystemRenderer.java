package com.createastronautics.client.sky;

import com.createastronautics.client.compat.iris.IrisSkyLights;
import com.createastronautics.space.CelestialBody;
import com.createastronautics.space.SkyTime;
import com.createastronautics.space.Spin;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Draws the solar system into a sky, as seen from one point in Deep Space: the Sun, and every
 * {@link CelestialBody} - the Earth among them - in its true direction from there, exactly as big as it
 * would look from there, turned the way it's turned at this moment, and lit from where the Sun really is.
 * Whether it's Deep Space, a planet's surface or the Overworld, it's the same solar system, seen from
 * somewhere else.
 *
 * <p>Every world is a giant textured block (its texture a 64x64 cube net, as the Blockbench model the
 * Earth's was painted on), the same block a ship lands on. The face towards the Sun is lit, the one away
 * from it dark; each face is lit a little differently, so its edges and corners always read, and the light
 * still falls off smoothly across the day side rather than switching face by face. The Sun is a white-hot
 * block of its own, slowly turning, in a bright halo and a wide yellow glow.
 *
 * <p>Nothing that far away can be drawn at its true distance (it'd be far outside the far plane), so -
 * the same trick as Create-Cosmonautics' PlanetRenderer - everything is drawn shrunk towards the camera by
 * the same ratio, its middle always {@link #SKY_DISTANCE} away, which leaves how big it looks and where
 * exactly unchanged.
 */
public final class SolarSystemRenderer {
    static final float SKY_DISTANCE = 100.0F;
    private static final float TEXTURE_SIZE = 64.0F;
    // How many strips each face is cut into either way, so the light can fall off smoothly across it.
    private static final int SEGMENTS = 6;
    // The Earth's clouds sit just above its surface, as in the Blockbench model (17 wide against 16).
    private static final float CLOUD_SCALE = 17.0F / 16.0F;
    // The night side stays faintly visible, starlit; the day side brightens quickly past the terminator.
    private static final float NIGHT_LIGHT = 0.06F;
    private static final float TERMINATOR_SHARPNESS = 1.8F;
    // How much each face's own direction, rather than the direction out from the middle, decides its light.
    private static final float FACE_SHADING = 0.55F;
    // The Sun's wide yellow glow, and the tight white-hot halo right round it, as multiples of its size.
    private static final float SUN_GLOW_SCALE = 7.0F;
    private static final float SUN_HALO_SCALE = 2.2F;
    private static final int SUN_GLOW_SEGMENTS = 32;
    // Shader packs brighten whatever they're told is the sun by their own "sun intensity" (BSL: 1.5, squared),
    // and work in linear light (BSL: colour to the power 2.2) - so a world drawn as the sun is dimmed by this
    // to come out as bright as it otherwise would.
    private static final float SUN_STAGE_DIMMING = (float) Math.pow(1.5 * 1.5, -1.0 / 2.2);

    // Whether the worlds being drawn right now want dimming for the shader pack (see IrisSkyLights#dimsRest).
    private static boolean dimming;
    private static @Nullable ResourceLocation white;

    // Per face {u1, v1, u2, v2} in texels, in FACES order - (u1, v1) is the face's top-left corner seen from
    // outside. Taken from the Blockbench model the Earth's texture was painted on (temp/earth.bbmodel); every
    // other world's texture is laid out the same.
    private static final float[][] SURFACE_UVS = {
            {32, 16, 16, 0},  // up
            {48, 0, 32, 16},  // down
            {16, 16, 32, 32}, // north
            {32, 16, 48, 32}, // south
            {48, 16, 64, 32}, // west
            {0, 16, 16, 32},  // east
    };
    private static final float[][] CLOUD_UVS = {
            {32, 64, 16, 48},
            {48, 48, 32, 64},
            {16, 32, 32, 48},
            {32, 32, 48, 48},
            {48, 32, 64, 48},
            {0, 32, 16, 48},
    };

    // Per face, its corners on a unit cube in the order top-left, bottom-left, bottom-right, top-right as
    // seen from outside - counter-clockwise, so the far side culls and nothing needs a depth test.
    private static final float[][][] FACES = {
            {{-1, 1, -1}, {-1, 1, 1}, {1, 1, 1}, {1, 1, -1}},     // up
            {{-1, -1, 1}, {-1, -1, -1}, {1, -1, -1}, {1, -1, 1}}, // down
            {{1, 1, -1}, {1, -1, -1}, {-1, -1, -1}, {-1, 1, -1}}, // north
            {{-1, 1, 1}, {-1, -1, 1}, {1, -1, 1}, {1, 1, 1}},     // south
            {{-1, 1, -1}, {-1, -1, -1}, {-1, -1, 1}, {-1, 1, 1}}, // west
            {{1, 1, 1}, {1, -1, 1}, {1, -1, -1}, {1, 1, -1}},     // east
    };
    private static final float[][] FACE_NORMALS = {{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    private SolarSystemRenderer() {}

    /**
     * The whole solar system as seen from {@code viewpoint}, furthest first so nearer worlds cover further
     * ones (nothing here writes depth).
     *
     * @param standingOn the world the viewpoint is on, which isn't drawn in its own sky, or null out in space
     * @param sunAlpha   how much of the Sun shows - less through clouds or rain
     * @param alpha      how much of each world shows - a daytime sky can hide the fainter ones
     */
    public static void render(PoseStack poseStack, Vec3 viewpoint, @Nullable CelestialBody standingOn, SkyTime time,
                              float sunAlpha, ToDoubleFunction<CelestialBody> alpha) {
        record Drawable(double distance, boolean sun, Runnable draw) {}
        List<Drawable> drawables = new ArrayList<>();
        if (sunAlpha > 0.0F) {
            drawables.add(new Drawable(CelestialBody.SUN.distanceTo(viewpoint), true, () -> renderSun(poseStack, viewpoint, time, sunAlpha)));
        }
        for (CelestialBody body : CelestialBody.ALL) {
            float bodyAlpha = (float) alpha.applyAsDouble(body);
            if (body != standingOn && bodyAlpha > 0.0F) {
                drawables.add(new Drawable(body.centre().distanceTo(viewpoint), false, () -> renderBody(poseStack, viewpoint, body, time, bodyAlpha)));
            }
        }
        drawables.sort(Comparator.comparingDouble(Drawable::distance).reversed());
        // Under a shader pack, each goes as whatever part of the sky the pack draws as it is - it'd otherwise paint
        // it over with its own sky, grey it out by night or throw it away (see IrisSkyLights#beginSky).
        for (Drawable drawable : drawables) {
            Object begun = IrisSkyLights.beginSky(drawable.sun());
            dimming = !drawable.sun() && IrisSkyLights.dimsRest(begun);
            try {
                drawable.draw().run();
            } finally {
                dimming = false;
                IrisSkyLights.endSky(begun);
            }
        }
    }

    /** One world on its own, as seen from {@code viewpoint}, faded to {@code alpha}. */
    public static void renderBody(PoseStack poseStack, Vec3 viewpoint, CelestialBody body, SkyTime time, float alpha) {
        Vec3 toCentre = body.centre().subtract(viewpoint);
        double distance = toCentre.length();
        if (distance < 1.0) {
            return;
        }
        float scale = (float) (SKY_DISTANCE / distance);
        Vector3f centre = new Vector3f((float) toCentre.x, (float) toCentre.y, (float) toCentre.z).mul(scale);
        float halfSize = (float) body.halfSize() * scale;
        Vec3 sun = CelestialBody.SUN.subtract(body.centre()).normalize();
        Vector3f toSun = new Vector3f((float) sun.x, (float) sun.y, (float) sun.z);
        Quaternionf turn = new Quaternionf(body.orientation(time));

        Matrix4f pose = poseStack.last().pose();
        RenderSystem.depthMask(false);
        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float tint = dimming ? SUN_STAGE_DIMMING : 1.0F;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, body.texture());
        if (IrisSkyLights.shadersOn()) {
            // Packs fade the sky by its alpha once more themselves, so faded worlds would all but vanish.
            alpha = (float) Math.sqrt(alpha);
        }
        RenderSystem.setShaderColor(tint, tint, tint, 1.0F);
        drawBlock(pose, centre, halfSize, turn, toSun, SURFACE_UVS, alpha);
        if (body == CelestialBody.EARTH) {
            drawBlock(pose, centre, halfSize * CLOUD_SCALE, turn, toSun, CLOUD_UVS, alpha);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    private static void drawBlock(Matrix4f pose, Vector3f centre, float halfSize, Quaternionf turn, Vector3f toSun, float[][] uvs, float alpha) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int face = 0; face < FACES.length; face++) {
            float[][] c = FACES[face];
            float[] uv = uvs[face];
            float[] faceNormal = FACE_NORMALS[face];
            for (int i = 0; i < SEGMENTS; i++) {
                for (int j = 0; j < SEGMENTS; j++) {
                    float s0 = (float) i / SEGMENTS, s1 = (float) (i + 1) / SEGMENTS;
                    float t0 = (float) j / SEGMENTS, t1 = (float) (j + 1) / SEGMENTS;
                    // Top-left, bottom-left, bottom-right, top-right - the same winding as the face itself.
                    vertex(builder, pose, c, uv, faceNormal, s0, t0, centre, halfSize, turn, toSun, alpha);
                    vertex(builder, pose, c, uv, faceNormal, s0, t1, centre, halfSize, turn, toSun, alpha);
                    vertex(builder, pose, c, uv, faceNormal, s1, t1, centre, halfSize, turn, toSun, alpha);
                    vertex(builder, pose, c, uv, faceNormal, s1, t0, centre, halfSize, turn, toSun, alpha);
                }
            }
        }
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    /** The point {@code s} across and {@code t} down a face, turned with the world and lit by the Sun. */
    private static void vertex(BufferBuilder builder, Matrix4f pose, float[][] c, float[] uv, float[] faceNormal,
                               float s, float t, Vector3f centre, float halfSize, Quaternionf turn, Vector3f toSun, float alpha) {
        // Across the top edge (top-left to top-right) and the bottom edge (bottom-left to bottom-right), then down.
        float x = lerp(t, lerp(s, c[0][0], c[3][0]), lerp(s, c[1][0], c[2][0]));
        float y = lerp(t, lerp(s, c[0][1], c[3][1]), lerp(s, c[1][1], c[2][1]));
        float z = lerp(t, lerp(s, c[0][2], c[3][2]), lerp(s, c[1][2], c[2][2]));
        Vector3f point = turn.transform(new Vector3f(x, y, z));
        Vector3f shading = new Vector3f(x, y, z).normalize().mul(1.0F - FACE_SHADING)
                .add(faceNormal[0] * FACE_SHADING, faceNormal[1] * FACE_SHADING, faceNormal[2] * FACE_SHADING);
        turn.transform(shading.normalize());
        float light = Math.clamp(shading.dot(toSun) * TERMINATOR_SHARPNESS + 0.15F, NIGHT_LIGHT, 1.0F);
        builder.addVertex(pose, centre.x + point.x * halfSize, centre.y + point.y * halfSize, centre.z + point.z * halfSize)
                .setUv(lerp(s, uv[0], uv[2]) / TEXTURE_SIZE, lerp(t, uv[1], uv[3]) / TEXTURE_SIZE)
                .setColor(light, light, light, alpha);
    }

    /** The Sun: a white-hot, slowly turning block in a wide yellow glow. */
    private static void renderSun(PoseStack poseStack, Vec3 viewpoint, SkyTime time, float alpha) {
        Vec3 toSun = CelestialBody.SUN.subtract(viewpoint);
        double distance = toSun.length();
        float scale = (float) (SKY_DISTANCE / distance);
        Vector3f centre = new Vector3f((float) toSun.x, (float) toSun.y, (float) toSun.z).mul(scale);
        Vector3f towardsViewer = new Vector3f(centre).normalize().negate();
        float halfSize = (float) CelestialBody.SUN_HALF_SIZE * scale;
        Matrix4f pose = poseStack.last().pose();

        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Vector3f across = new Vector3f(towardsViewer).cross(Math.abs(towardsViewer.y) < 0.9F ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0)).normalize();
        Vector3f up = new Vector3f(across).cross(towardsViewer).normalize();
        // A shader pack draws its own glare, bloom and lens flare round the Sun (where it is: see compat.iris), and
        // doesn't draw soft-edged glows as soft anyway - they came out as a huge, hard white disc on top of its
        // own. So with shaders on, the Sun is just the block, and the pack does the dazzle.
        boolean shaders = IrisSkyLights.shadersOn();
        if (!shaders) {
            glow(pose, centre, across, up, halfSize * SUN_GLOW_SCALE, 1.0F, 0.82F, 0.5F, 0.8F * alpha);
            glow(pose, centre, across, up, halfSize * SUN_HALO_SCALE, 1.0F, 0.97F, 0.88F, alpha);
        }

        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        double day = (time.gameTime() % Spin.SUN.dayLength() + time.partialTick()) / Spin.SUN.dayLength();
        Quaternionf turn = new Quaternionf().rotateZ((float) Math.toRadians(Spin.SUN.axialTilt())).rotateY((float) (day * Math.PI * 2.0));
        if (shaders) {
            // Packs draw anything untextured in the sky as more of their own sky, so it goes as a plain white texture.
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, white());
        }
        sunBlock(pose, centre, halfSize, turn, towardsViewer, alpha, shaders);
        if (!shaders) {
            // And again on top, added to itself, so the middle burns out to white like something too bright to look at.
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            sunBlock(pose, centre, halfSize, turn, towardsViewer, 0.6F * alpha, false);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    private static void sunBlock(Matrix4f pose, Vector3f centre, float halfSize, Quaternionf turn, Vector3f towardsViewer, float alpha,
                                 boolean textured) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                textured ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);
        for (int face = 0; face < FACES.length; face++) {
            float[] n = FACE_NORMALS[face];
            // Faces turned towards you glow hottest, so it reads as a block rather than a flat square.
            float facing = turn.transform(new Vector3f(n[0], n[1], n[2])).dot(towardsViewer);
            float glow = 0.9F + 0.1F * Math.max(0.0F, facing);
            for (float[] corner : FACES[face]) {
                Vector3f point = turn.transform(new Vector3f(corner[0], corner[1], corner[2])).mul(halfSize).add(centre);
                VertexConsumer vertex = builder.addVertex(pose, point.x, point.y, point.z);
                if (textured) {
                    vertex.setUv(0.5F, 0.5F);
                }
                vertex.setColor(glow, glow * 0.97F, glow * 0.86F, alpha);
            }
        }
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    /** A plain white texture, for drawing things that are just a colour as if they had a texture. */
    static ResourceLocation white() {
        if (white == null) {
            NativeImage image = new NativeImage(1, 1, false);
            image.setPixelRGBA(0, 0, 0xFFFFFFFF);
            white = Minecraft.getInstance().getTextureManager().register("createastronautics_white", new DynamicTexture(image));
        }
        return white;
    }

    /** A soft disc of light, {@code (r, g, b)} at {@code alpha} in the middle, fading out to nothing at its edge. */
    private static void glow(Matrix4f pose, Vector3f centre, Vector3f across, Vector3f up, float radius,
                             float r, float g, float b, float alpha) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < SUN_GLOW_SEGMENTS; i++) {
            double a0 = Math.PI * 2.0 * i / SUN_GLOW_SEGMENTS;
            double a1 = Math.PI * 2.0 * (i + 1) / SUN_GLOW_SEGMENTS;
            builder.addVertex(pose, centre.x, centre.y, centre.z).setColor(r, g, b, alpha);
            rim(builder, pose, centre, across, up, radius, a0, r, g * 0.85F, b * 0.6F);
            rim(builder, pose, centre, across, up, radius, a1, r, g * 0.85F, b * 0.6F);
        }
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    private static void rim(BufferBuilder builder, Matrix4f pose, Vector3f centre, Vector3f across, Vector3f up, float radius, double angle,
                            float r, float g, float b) {
        float cos = (float) Math.cos(angle) * radius;
        float sin = (float) Math.sin(angle) * radius;
        builder.addVertex(pose, centre.x + across.x * cos + up.x * sin, centre.y + across.y * cos + up.y * sin,
                centre.z + across.z * cos + up.z * sin).setColor(r, g, b, 0.0F);
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }
}

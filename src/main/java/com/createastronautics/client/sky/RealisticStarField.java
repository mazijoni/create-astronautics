package com.createastronautics.client.sky;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.createastronautics.client.compat.iris.IrisSkyLights;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A three-layer parallax star field - a near-dense, mid, and sparse-bright layer drawn at decreasing
 * opacity - rather than one flat field of uniform dots. Built once as persistent GPU buffers (not rebuilt
 * every frame), following the same technique as Northstar-Redux's {@code SpaceEffects}
 * (github.com/Astronauts-of-Create/Northstar-Redux, MIT licensed). Shared between the space dimensions'
 * sky and the Overworld's night sky so they all show the same field of stars.
 */
public final class RealisticStarField {
    private static final int[] COUNTS = {1500, 1800, 2500};
    private static final long[] SEEDS = {10842L, 64094L, 92410L};
    private static final Stars[] STARS = place();
    private static final VertexBuffer[] LAYERS = build(false);
    // The same stars with a texture to them, for shader packs - which draw anything untextured in the sky as
    // more of their own sky, stars and all. Built the first time they're wanted.
    private static VertexBuffer[] texturedLayers;
    // The stars a world in front of them leaves showing, and the ones it covers - rebuilt each frame there is one,
    // each half built in a memory of its own, as they're built side by side.
    private static VertexBuffer[] uncovered, covered;
    private static boolean[] anyUncovered, anyCovered;
    private static ByteBufferBuilder showingMemory, behindMemory;

    private RealisticStarField() {
    }

    /**
     * A world in front of the stars, seen as it fades in - the one you're climbing off (see
     * {@link SpaceFadeFogHandler#starCover}). The stars it covers fade out as it fades in, rather than showing
     * through it.
     *
     * @param centre   where it is, in the stars' own frame
     * @param halfSize how far its faces are from its centre
     * @param turn     how it's turned, in the stars' own frame
     * @param alpha    how far it's faded in
     */
    public record Cover(Vector3f centre, float halfSize, Quaternionf turn, float alpha) {
        /** Whether it's in front of the star that way. */
        boolean covers(Vector3f direction, Quaternionf inverse, Vector3f origin) {
            // Into the block's own frame, where it's the cube from -1 to 1 - where the camera is (origin) and
            // which way it's looking - and whether that line goes through the cube, ahead of the camera.
            inverse.transform(direction);
            float near = 0.0F;
            float far = Float.MAX_VALUE;
            for (int axis = 0; axis < 3; axis++) {
                float o = origin.get(axis);
                float d = direction.get(axis);
                if (Math.abs(d) < 1.0e-9F) {
                    if (Math.abs(o) > 1.0F) {
                        return false;
                    }
                    continue;
                }
                float t1 = (-1.0F - o) / d;
                float t2 = (1.0F - o) / d;
                near = Math.max(near, Math.min(t1, t2));
                far = Math.min(far, Math.max(t1, t2));
                if (near > far) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * @param intensity Overall brightness (time of day, rain) applied uniformly across all three layers.
     * @param cover     a world in front of the stars, fading in - or null
     */
    public static void render(PoseStack poseStack, Matrix4f projectionMatrix, Runnable setupFog, float intensity, @Nullable Cover cover) {
        if (intensity <= 0.0F) {
            return;
        }

        poseStack.pushPose();

        FogRenderer.setupNoFog();
        RenderSystem.enableBlend();
        // Additive, matching vanilla's own star blend function exactly (LevelRenderer#renderSky) - a plain
        // alpha blend (ONE_MINUS_SRC_ALPHA) instead darkens whatever's behind each star's semi-transparent
        // edge pixels, which is what a shader pack's sky compositing was picking up as a darker/flickering
        // sky, since it composites against that destination factor rather than just adding light to it.
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderSystem.depthMask(false);

        Matrix4f pose = poseStack.last().pose();
        boolean shaders = IrisSkyLights.shadersOn();
        VertexBuffer[] layers = LAYERS;
        // Under a shader pack, as whatever part of the sky it draws as it is (see IrisSkyLights#beginSky).
        Object asSky = shaders ? IrisSkyLights.beginSky(false) : null;
        if (shaders) {
            if (texturedLayers == null) {
                texturedLayers = build(true);
            }
            layers = texturedLayers;
            RenderSystem.setShaderTexture(0, SolarSystemRenderer.white());
        }
        ShaderInstance shader = shaders ? GameRenderer.getPositionTexShader() : GameRenderer.getPositionShader();
        try {
            if (cover != null && cover.alpha() > 0.0F) {
                split(cover, shaders);
            }
            for (int layer = 0; layer < layers.length; layer++) {
                float alpha = intensity * (layers.length - layer) / layers.length;
                if (cover != null && cover.alpha() > 0.0F) {
                    draw(anyUncovered[layer] ? uncovered[layer] : null, pose, projectionMatrix, shader, alpha);
                    draw(anyCovered[layer] ? covered[layer] : null, pose, projectionMatrix, shader, alpha * (1.0F - cover.alpha()));
                } else {
                    draw(layers[layer], pose, projectionMatrix, shader, alpha);
                }
            }
        } finally {
            IrisSkyLights.endSky(asSky);
        }

        VertexBuffer.unbind();
        poseStack.popPose();

        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        setupFog.run();
    }

    private static void draw(@Nullable VertexBuffer buffer, Matrix4f pose, Matrix4f projection, ShaderInstance shader, float alpha) {
        if (buffer == null || alpha <= 0.0F) {
            return;
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        buffer.bind();
        buffer.drawWithShader(pose, projection, shader);
    }

    /** Sorts each layer's stars into the ones {@code cover} leaves showing and the ones behind it. */
    private static void split(Cover cover, boolean textured) {
        if (uncovered == null) {
            uncovered = new VertexBuffer[STARS.length];
            covered = new VertexBuffer[STARS.length];
            anyUncovered = new boolean[STARS.length];
            anyCovered = new boolean[STARS.length];
            for (int layer = 0; layer < STARS.length; layer++) {
                uncovered[layer] = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
                covered[layer] = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            }
            showingMemory = new ByteBufferBuilder(COUNTS[COUNTS.length - 1] * 4 * DefaultVertexFormat.POSITION_TEX.getVertexSize());
            behindMemory = new ByteBufferBuilder(COUNTS[COUNTS.length - 1] * 4 * DefaultVertexFormat.POSITION_TEX.getVertexSize());
        }
        Quaternionf inverse = new Quaternionf(cover.turn()).conjugate();
        Vector3f origin = inverse.transform(new Vector3f(cover.centre()).negate()).div(cover.halfSize());
        Vector3f direction = new Vector3f();
        VertexFormat format = textured ? DefaultVertexFormat.POSITION_TEX : DefaultVertexFormat.POSITION;
        for (int layer = 0; layer < STARS.length; layer++) {
            Stars stars = STARS[layer];
            BufferBuilder showing = new BufferBuilder(showingMemory, VertexFormat.Mode.QUADS, format);
            BufferBuilder behind = new BufferBuilder(behindMemory, VertexFormat.Mode.QUADS, format);
            for (int star = 0; star < stars.count(); star++) {
                direction.set(stars.centres()[star * 3], stars.centres()[star * 3 + 1], stars.centres()[star * 3 + 2]);
                stars.add(cover.covers(direction, inverse, origin) ? behind : showing, star, textured);
            }
            anyUncovered[layer] = upload(uncovered[layer], showing.build());
            anyCovered[layer] = upload(covered[layer], behind.build());
        }
    }

    /** {@code mesh} into {@code buffer} - false if there's nothing in it. */
    private static boolean upload(VertexBuffer buffer, @Nullable MeshData mesh) {
        if (mesh == null) {
            return false;
        }
        buffer.bind();
        buffer.upload(mesh);
        VertexBuffer.unbind();
        return true;
    }

    private static BufferBuilder begin(boolean textured) {
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, textured ? DefaultVertexFormat.POSITION_TEX : DefaultVertexFormat.POSITION);
    }

    private static VertexBuffer[] build(boolean textured) {
        VertexBuffer[] layers = new VertexBuffer[STARS.length];
        for (int layer = 0; layer < layers.length; layer++) {
            BufferBuilder builder = begin(textured);
            for (int star = 0; star < STARS[layer].count(); star++) {
                STARS[layer].add(builder, star, textured);
            }
            VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            buffer.upload(builder.buildOrThrow());
            VertexBuffer.unbind();
            layers[layer] = buffer;
        }
        return layers;
    }

    /**
     * One layer's stars: where each is (a direction) and the corners of the little square it's drawn as.
     */
    private record Stars(int count, float[] centres, float[] corners) {
        void add(VertexConsumer builder, int star, boolean textured) {
            for (int corner = 0; corner < 4; corner++) {
                int at = (star * 4 + corner) * 3;
                VertexConsumer vertex = builder.addVertex(corners[at], corners[at + 1], corners[at + 2]);
                if (textured) {
                    vertex.setUv(0.5F, 0.5F);
                }
            }
        }
    }

    private static Stars[] place() {
        Stars[] layers = new Stars[COUNTS.length];
        for (int layer = 0; layer < layers.length; layer++) {
            layers[layer] = place(COUNTS[layer], SEEDS[layer]);
        }
        return layers;
    }

    private static Stars place(int count, long seed) {
        RandomSource random = RandomSource.create(seed);
        float[] centres = new float[count * 3];
        float[] corners = new float[count * 12];

        int placed = 0;
        while (placed < count) {
            double dx = random.nextFloat() * 2.0F - 1.0F;
            double dy = random.nextFloat() * 2.0F - 1.0F;
            double dz = random.nextFloat() * 2.0F - 1.0F;
            double lengthSq = dx * dx + dy * dy + dz * dz;
            if (lengthSq >= 1.0 || lengthSq <= 0.01) {
                continue;
            }

            double length = 1.0 / Math.sqrt(lengthSq);
            dx *= length;
            dy *= length;
            dz *= length;
            centres[placed * 3] = (float) dx;
            centres[placed * 3 + 1] = (float) dy;
            centres[placed * 3 + 2] = (float) dz;

            double x = dx * 100.0;
            double y = dy * 100.0;
            double z = dz * 100.0;

            double yaw = Math.atan2(dx, dz);
            double sinYaw = Math.sin(yaw);
            double cosYaw = Math.cos(yaw);
            double pitch = Math.atan2(Math.sqrt(dx * dx + dz * dz), dy);
            double sinPitch = Math.sin(pitch);
            double cosPitch = Math.cos(pitch);
            double rotation = random.nextDouble() * Math.PI * 2.0;
            double sinRot = Math.sin(rotation);
            double cosRot = Math.cos(rotation);
            double size = 0.15 + random.nextFloat() * 0.1;

            for (int corner = 0; corner < 4; corner++) {
                double rawX = ((corner & 2) - 1) * size;
                double rawY = (((corner + 1) & 2) - 1) * size;
                double rotatedU = rawX * cosRot - rawY * sinRot;
                double rotatedV = rawY * cosRot + rawX * sinRot;
                double vy = rotatedU * sinPitch;
                double depth = -rotatedU * cosPitch;
                double vx = depth * sinYaw - rotatedV * cosYaw;
                double vz = rotatedV * sinYaw + depth * cosYaw;
                int at = (placed * 4 + corner) * 3;
                corners[at] = (float) (x + vx);
                corners[at + 1] = (float) (y + vy);
                corners[at + 2] = (float) (z + vz);
            }
            placed++;
        }
        return new Stars(count, centres, corners);
    }
}

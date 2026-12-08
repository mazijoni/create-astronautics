package com.createastronautics.client.compat.iris;

import com.createastronautics.CreateAstronautics;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BSL (the shader pack this mod is made to look right with - and the many packs built on it) doesn't take the
 * sun's position from Iris at all, but works out its own, in every program, from the time of day: always
 * somewhere on the same east-west arc. The Sun this mod draws isn't on that arc (worlds are tilted, and out in
 * Deep Space it's wherever it is), so the pack lit the ground, put its glare and judged day and night by a sun
 * of its own, tens of degrees from the one in the sky.
 *
 * <p>So as Iris reads the pack in, the line that works out that sun is swapped for Iris's own
 * {@code sunPosition} (which {@link IrisSkyLights} puts where the mod's Sun is), and the one that picks
 * between that sun and the moon opposite it for {@code shadowLightPosition} (whichever of the Sun and the
 * Moon is lighting things - the same light the shadows are cast from).
 *
 * <p>The pack also draws air everywhere: a blue sky, a glow round the sun, shafts of light through the air,
 * and the Earth's sky lighting the ground. Each of those is scaled by how much air there really is
 * ({@link IrisSkyLights#air}), so out in space, or on the Moon, the sky is black right up to the Sun, and the
 * ground is lit by the Sun alone.
 *
 * <p>Nothing changes on disk, and any pack that doesn't do things exactly this way is left as it is. Over
 * every world but this mod's, Iris's positions are its own, on the same arc as the pack's, and there's all
 * the air there ever was - so it looks as it always did - except in the End, which the pack lights from a
 * fixed sun of its own, and which is left alone.
 */
public final class ShaderSunPatch {
    /** How much air there is, 0 to 1 - see IrisSkyLights#air. */
    public static final String AIR_UNIFORM = "createastronautics_air";
    /** How much of its own colour the pack's night light keeps, 0 to 1 - see IrisSkyLights#nightTint. */
    public static final String NIGHT_TINT_UNIFORM = "createastronautics_nightTint";
    /** 0 when a world hides the Sun - see IrisSkyLights#sunShows. */
    public static final String SUN_SHOWS_UNIFORM = "createastronautics_sunShows";
    /** How far the bottom of the world is taken down - see IrisSkyLights#noFloor. */
    public static final String NO_FLOOR_UNIFORM = "createastronautics_noFloor";
    private static final String AIR = "float " + AIR_UNIFORM;
    private static final String NIGHT_LIGHT = "createastronautics_nightLight";
    // How much of the daytime light in the shade is left without a sky to give it - what the ground throws back -
    // and how bright the sunlight on bare rock is, next to on the Earth's ground. (BSL squares its light colours,
    // so these leave a fifth of the one and a quarter of the other.)
    private static final String VACUUM_AMBIENT = "0.45";
    private static final String VACUUM_SUNLIGHT = "0.5";
    // A light colour without air: no tint, and dimmed by k.
    private static final String VACUUM_LIGHT = "createastronautics_vacuumLight";
    private static final String VACUUM_LIGHT_HELPER = "vec3 " + VACUUM_LIGHT + "(vec3 c, float k) { return mix(vec3(dot(c, vec3(0.299, 0.587, 0.114))) * k, c, "
            + AIR_UNIFORM + "); }";

    /** @param helper a function the replacement calls, or null */
    private record Swap(Pattern pattern, String replacement, @Nullable String helper, String... uniforms) {}

    private static final List<Swap> SWAPS = List.of(
            // sunVec = normalize((gbufferModelView * vec4(vec3(-sin(ang), cos(ang) * sunRotationData) * 2000.0, 1.0)).xyz);
            // - whatever the angle's called, and with the turn of the path as a variable or written out.
            new Swap(Pattern.compile("\\(\\s*gbufferModelView\\s*\\*\\s*vec4\\s*\\(\\s*vec3\\s*\\(\\s*-\\s*sin\\s*\\(\\s*(\\w+)\\s*\\)\\s*,"
                    + "\\s*cos\\s*\\(\\s*\\1\\s*\\)\\s*\\*\\s*(?:\\w+|vec2\\s*\\(\\s*cos\\s*\\(\\s*sunPathRotation\\s*\\*\\s*[0-9.]+f?\\s*\\)\\s*,"
                    + "\\s*-\\s*sin\\s*\\(\\s*sunPathRotation\\s*\\*\\s*[0-9.]+f?\\s*\\)\\s*\\))\\s*\\)\\s*\\*\\s*([0-9.]+)f?\\s*,\\s*1\\.0f?\\s*\\)\\s*\\)\\s*\\.xyz"),
                    "(normalize(sunPosition) * $2)", null, "vec3 sunPosition"),
            // lightVec = sunVec * ((timeAngle < 0.5325 || timeAngle > 0.9675) ? 1.0 : -1.0);
            new Swap(Pattern.compile("sunVec\\s*\\*\\s*\\(\\s*\\(\\s*timeAngle\\s*<\\s*[0-9.]+\\s*\\|\\|\\s*timeAngle\\s*>\\s*[0-9.]+\\s*\\)"
                    + "\\s*\\?\\s*1\\.0\\s*:\\s*-\\s*1\\.0\\s*\\)"),
                    "normalize(shadowLightPosition)", null, "vec3 shadowLightPosition"),
            // lightVec = sunVec * (1.0 - 2.0 * float(timeAngle > 0.5325 && timeAngle < 0.9675));
            new Swap(Pattern.compile("sunVec\\s*\\*\\s*\\(\\s*1\\.0\\s*-\\s*2\\.0\\s*\\*\\s*float\\s*\\(\\s*timeAngle\\s*>\\s*[0-9.]+\\s*&&\\s*timeAngle\\s*<\\s*[0-9.]+\\s*\\)\\s*\\)"),
                    "normalize(shadowLightPosition)", null, "vec3 shadowLightPosition"),
            // The glow round the sun: visibility *= shadowFade * LIGHT_SHAFT_STRENGTH;
            new Swap(Pattern.compile("(visibility\\s*\\*=\\s*shadowFade\\s*\\*[^;]*);"),
                    "$1 * " + AIR_UNIFORM + ";", null, AIR),
            // Light shafts: totalShadow *= LIGHT_SHAFT_STRENGTH * (1.0 - rainStrength * eBS * 0.875) * shadowFade;
            new Swap(Pattern.compile("(totalShadow\\s*\\*=[^;]*\\*\\s*shadowFade)\\s*;"),
                    "$1 * " + AIR_UNIFORM + ";", null, AIR),
            // The lens flare, which shows wherever nothing solid is in front of the Sun - and the worlds drawn in
            // the sky aren't solid to it, so it shone straight through one in front of the Sun:
            // visibleSun *= max(1.0 - isEyeInWater, eBS) * (1.0 - max(blindFactor, darknessFactor)) * (1.0 - rainStrength);
            new Swap(Pattern.compile("(visibleSun\\s*\\*=[^;]*);"),
                    "$1 * " + SUN_SHOWS_UNIFORM + ";", null, "float " + SUN_SHOWS_UNIFORM),
            // Below the bottom of the world the pack fades the sky, sun, clouds and fog to black - but Deep Space has
            // no bottom, and its worlds reach far below the lowest block:
            // sky *= clamp((cameraPosition.y - bedrockLevel + 6.0) / 8.0, 0.0, 1.0);
            new Swap(Pattern.compile("cameraPosition\\.y\\s*-\\s*bedrockLevel\\b"),
                    "cameraPosition.y - bedrockLevel + " + NO_FLOOR_UNIFORM, null, "float " + NO_FLOOR_UNIFORM),
            // The light in the shade by day, which is a blue sky's - and without air there isn't one, only what the
            // ground throws back: vec3 ambientDay = vec3(AMBIENT_DR, AMBIENT_DG, AMBIENT_DB) * AMBIENT_DI / 255.0;
            new Swap(Pattern.compile("(vec3\\s+(?:ambientMorning|ambientDay|ambientEvening)\\s*=\\s*)([^;]+);"),
                    "$1" + VACUUM_LIGHT + "($2, " + VACUUM_AMBIENT + ");", VACUUM_LIGHT_HELPER, AIR),
            // ...and the sunlight - tinted blue by the Earth's sky, orange at sunrise and sunset through its air, and
            // made bright enough for green and brown ground: on the bare grey of an airless world it bleached
            // everything bluish-white. vec3 lightDay = vec3(LIGHT_DR, LIGHT_DG, LIGHT_DB) * LIGHT_DI / 255.0;
            new Swap(Pattern.compile("(vec3\\s+(?:lightMorning|lightDay|lightEvening)\\s*=\\s*)([^;]+);"),
                    "$1" + VACUUM_LIGHT + "($2, " + VACUUM_SUNLIGHT + ");", VACUUM_LIGHT_HELPER, AIR),
            // The night's light and shade - a strong teal, which turns red sand olive, so over the other worlds it's
            // mostly taken back to grey, just as bright:
            // vec3 lightNight = vec3(LIGHT_NR, LIGHT_NG, LIGHT_NB) * LIGHT_NI * 0.3 / 255.0;
            new Swap(Pattern.compile("(vec3\\s+(?:lightNight|ambientNight)\\s*=\\s*)([^;]+);"),
                    "$1" + NIGHT_LIGHT + "($2);",
                    "vec3 " + NIGHT_LIGHT + "(vec3 c) { return mix(vec3(dot(c, vec3(0.299, 0.587, 0.114))), c, " + NIGHT_TINT_UNIFORM + "); }",
                    "float " + NIGHT_TINT_UNIFORM));

    // The sky itself, at the end of GetSkyColor: return sky;
    private static final Pattern SKY_FUNCTION = Pattern.compile("vec3\\s+GetSkyColor\\s*\\([^)]*\\)\\s*\\{");
    private static final Pattern SKY_RETURN = Pattern.compile("return\\s+sky\\s*;");
    private static final Pattern END = Pattern.compile("#define\\s+END\\b");
    private static final Pattern DIRECTIVE = Pattern.compile("(?m)^\\s*#\\s*(version|extension)\\b.*$");
    private static boolean logged;

    private ShaderSunPatch() {}

    /**
     * @param original  the program as the pack has it, before the preprocessor
     * @param processed what the preprocessor made of it
     * @return the program with the real Sun (and the real air) in it, or null if it's not one to change
     */
    public static @Nullable String patch(String original, @Nullable String processed) {
        if (processed == null || END.matcher(original).find()) {
            return null;
        }
        String patched = processed;
        Set<String> uniforms = new LinkedHashSet<>();
        Set<String> helpers = new LinkedHashSet<>();
        for (Swap swap : SWAPS) {
            Matcher matcher = swap.pattern().matcher(patched);
            if (matcher.find()) {
                patched = matcher.replaceAll(swap.replacement());
                uniforms.addAll(List.of(swap.uniforms()));
                if (swap.helper() != null) {
                    helpers.add(swap.helper());
                }
            }
        }
        Matcher sky = SKY_FUNCTION.matcher(patched);
        if (sky.find()) {
            Matcher skyReturn = SKY_RETURN.matcher(patched);
            if (skyReturn.find(sky.end())) {
                patched = patched.substring(0, skyReturn.start()) + "return sky * " + AIR_UNIFORM + ";" + patched.substring(skyReturn.end());
                uniforms.add(AIR);
            }
        }
        if (uniforms.isEmpty()) {
            return null;
        }
        // The uniforms themselves, unless the program has them already (declaring one twice won't compile).
        StringBuilder declarations = new StringBuilder();
        for (String uniform : uniforms) {
            String[] typeAndName = uniform.split(" ");
            if (!Pattern.compile("uniform\\s+" + typeAndName[0] + "\\s+" + typeAndName[1] + "\\b").matcher(patched).find()) {
                declarations.append("uniform ").append(uniform).append(";\n");
            }
        }
        for (String helper : helpers) {
            declarations.append(helper).append('\n');
        }
        // After #version and any #extension lines - nothing else may come before those.
        int at = 0;
        Matcher directive = DIRECTIVE.matcher(patched);
        while (directive.find()) {
            at = directive.end();
        }
        String result = patched.substring(0, at) + (at > 0 ? "\n" : "") + declarations + patched.substring(at);
        if (!logged) {
            logged = true;
            CreateAstronautics.LOGGER.info("Shader pack works out its own sun from the time of day - pointing it at the real Sun and the real air");
        }
        return result;
    }
}

package com.createastronautics.client.compat.iris;

import com.createastronautics.CreateAstronautics;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Better starting settings for shader packs, out where this mod goes - set as each pack is read in, so
 * nothing on disk changes. They're only the defaults: the pack's own settings menu shows them as such, and
 * anything you've picked there yourself still wins.
 *
 * <p>BSL (and the packs built on it):
 * <ul>
 *     <li><b>Desaturation</b> off - by night it drains the colour out of everything the sky lights, which
 *     turns a world of red sand grey.</li>
 *     <li><b>Vanilla Sky</b> and <b>Use Fog Colour</b> on - so the sky is each world's own (butterscotch over
 *     Mars, black over the Moon) rather than the pack's blue one.</li>
 *     <li><b>Stars</b> off - this mod draws the real ones, over every world it draws the sky of (the
 *     Overworld too); the pack's own went on top of them, and on top of the planets in front of them.</li>
 *     <li><b>Sun &amp; Moon Ground</b> off - it fades out everything in the sky below the horizon, which leaves
 *     a starless black band between the stars and the ground - and in space there's no horizon to hide it.</li>
 * </ul>
 */
public final class ShaderDefaults {
    /** @param on whether the option's on */
    private record Default(String option, boolean on) {}

    private static final List<Default> DEFAULTS = List.of(
            new Default("DESATURATION", false),
            new Default("SKY_VANILLA", true),
            new Default("USE_FOG_COLOR", true),
            new Default("STARS", false),
            new Default("SUN_MOON_GROUND", false));
    private static boolean logged;

    private ShaderDefaults() {}

    /** The file as the pack has it, with this mod's defaults in it - or null to leave it be. */
    public static @Nullable String patch(Path path, @Nullable String source) {
        if (source == null || path.getFileName() == null || !path.getFileName().toString().equals("settings.glsl")) {
            return null;
        }
        String patched = source;
        for (Default option : DEFAULTS) {
            // An on/off option is a line of its own: "#define NAME", or "//#define NAME" when it's off.
            Matcher line = Pattern.compile("(?m)^([ \\t]*)(?://[ \\t]*)?#define[ \\t]+" + option.option() + "(?=[ \\t]*(?://.*)?$)")
                    .matcher(patched);
            if (line.find()) {
                String prefix = option.on() ? "" : "//";
                patched = line.replaceFirst(Matcher.quoteReplacement(line.group(1) + prefix + "#define " + option.option()));
            }
        }
        if (patched.equals(source)) {
            return null;
        }
        if (!logged) {
            logged = true;
            CreateAstronautics.LOGGER.info("Starting the shader pack with settings that suit space (see ShaderDefaults)");
        }
        return patched;
    }
}

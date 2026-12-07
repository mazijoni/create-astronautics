package com.createastronautics;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public class ModDimensions {
    // Shorter namespace than the mod id, purely for nicer "/execute in astronautics:moon run ..." commands -
    // every other registry these dimensions refer to (biome, noise settings, dimension type) stays under the
    // mod's own namespace.
    private static final String NAMESPACE = "astronautics";

    public static final ResourceKey<Level> MOON = key("moon");
    public static final ResourceKey<Level> DEEP_SPACE = key("deep_space");
    public static final ResourceKey<Level> MERCURY = key("mercury");
    public static final ResourceKey<Level> VENUS = key("venus");
    public static final ResourceKey<Level> MARS = key("mars");

    /**
     * Whether a dimension has no air anyone can breathe - Deep Space and every world out there. (Mars and
     * Venus do have atmospheres, but of carbon dioxide: as far as lungs, torches and grass go, the same as
     * none.)
     */
    public static boolean isAirless(ResourceKey<Level> dimension) {
        return dimension == DEEP_SPACE || dimension == MOON || dimension == MERCURY || dimension == VENUS || dimension == MARS;
    }

    /**
     * How strong gravity is in a dimension relative to the Overworld's: 0 in Deep Space, the real figure on
     * each world (1/6 on the Moon, about 3/8 on Mercury and Mars, 9/10 on Venus), 1 everywhere else. Applies
     * to everything that isn't a living creature - dropped items, arrows, falling blocks, particles. Players
     * get theirs through an attribute modifier instead (see {@link PlayerEnvironmentHandler}), since magnetic
     * boots have to be able to switch it back on.
     */
    public static float gravityScale(ResourceKey<Level> dimension) {
        if (dimension == DEEP_SPACE) {
            return 0.0F;
        }
        if (dimension == MOON) {
            return 1.0F / 6.0F;
        }
        if (dimension == MERCURY) {
            return 0.378F;
        }
        if (dimension == VENUS) {
            return 0.904F;
        }
        if (dimension == MARS) {
            return 0.379F;
        }
        return 1.0F;
    }

    private static ResourceKey<Level> key(String path) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(NAMESPACE, path));
    }
}

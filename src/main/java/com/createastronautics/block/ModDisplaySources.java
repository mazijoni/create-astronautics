package com.createastronautics.block;

import com.createastronautics.CreateAstronautics;
import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** What a Create Display Link can read off this mod's blocks. */
public class ModDisplaySources {
    public static final DeferredRegister<DisplaySource> DISPLAY_SOURCES = DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, CreateAstronautics.MODID);

    public static final DeferredHolder<DisplaySource, OxygenDetectorDisplaySource> OXYGEN_STATUS = DISPLAY_SOURCES.register("oxygen_status",
            OxygenDetectorDisplaySource::new);

    public static final DeferredHolder<DisplaySource, SmartVentDisplaySource> VENT_STATUS = DISPLAY_SOURCES.register("vent_status",
            SmartVentDisplaySource::new);

    /** Attaches each source to its block - called once blocks exist (common setup). */
    public static void attach() {
        DisplaySource.BY_BLOCK.add(ModBlocks.OXYGEN_DETECTOR.get(), OXYGEN_STATUS.get());
        DisplaySource.BY_BLOCK.add(ModBlocks.SMART_TITANIUM_VENT.get(), VENT_STATUS.get());
    }
}

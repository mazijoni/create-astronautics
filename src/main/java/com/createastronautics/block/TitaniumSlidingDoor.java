package com.createastronautics.block;

import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.behaviour.DoorMovingInteraction;
import com.simibubi.create.content.decoration.slidingDoor.SlidingDoorMovementBehaviour;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;

/**
 * Hooks the Titanium Door (see {@link ModBlocks#TITANIUM_DOOR}) into Create the way its own Registrate setup
 * does for the train/andesite/brass/copper sliding doors: it joins Create's own sliding door block entity type,
 * which animates and renders the slide, and gets the same behaviours on a moving contraption - opening and
 * closing as it passes through, and clickable while it moves.
 *
 * Create's block entity type is looked up by id rather than through {@code AllBlockEntityTypes} - that's a
 * Registrate type, which isn't on our compile classpath (same as {@link TitaniumEncasing}).
 */
public final class TitaniumSlidingDoor {
    private TitaniumSlidingDoor() {
    }

    /** Must run after block registration has finished - called from common setup. */
    public static void registerBehaviours() {
        MovementBehaviour.REGISTRY.register(ModBlocks.TITANIUM_DOOR.get(), new SlidingDoorMovementBehaviour());
        MovingInteractionBehaviour.REGISTRY.register(ModBlocks.TITANIUM_DOOR.get(), new DoorMovingInteraction());
    }

    public static void addToBlockEntityType(BlockEntityTypeAddBlocksEvent event) {
        event.modify(ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("create", "sliding_door")),
                ModBlocks.TITANIUM_DOOR.get());
    }
}

package com.createastronautics.block;

import com.createastronautics.CreateAstronautics;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateAstronautics.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolidRocketBoosterBlockEntity>> SOLID_ROCKET_BOOSTER = BLOCK_ENTITIES.register("solid_rocket_booster",
            () -> BlockEntityType.Builder.of(SolidRocketBoosterBlockEntity::new, ModBlocks.SOLID_ROCKET_BOOSTER.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OxygenFanBlockEntity>> OXYGEN_FAN = BLOCK_ENTITIES.register("oxygen_fan",
            ModBlockEntities::createOxygenFanType);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RedstoneRegulatorBlockEntity>> REDSTONE_REGULATOR = BLOCK_ENTITIES.register("redstone_regulator",
            ModBlockEntities::createRedstoneRegulatorType);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SmartVentBlockEntity>> SMART_VENT = BLOCK_ENTITIES.register("smart_vent",
            ModBlockEntities::createSmartVentType);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DockingPackagerBlockEntity>> DOCKING_PACKAGER = BLOCK_ENTITIES.register("docking_packager",
            ModBlockEntities::createDockingPackagerType);

    private static BlockEntityType<DockingPackagerBlockEntity> createDockingPackagerType() {
        return BlockEntityType.Builder.of((pos, state) -> new DockingPackagerBlockEntity(DOCKING_PACKAGER.get(), pos, state), ModBlocks.DOCKING_PACKAGER.get()).build(null);
    }

    private static BlockEntityType<RedstoneRegulatorBlockEntity> createRedstoneRegulatorType() {
        return BlockEntityType.Builder.of((pos, state) -> new RedstoneRegulatorBlockEntity(REDSTONE_REGULATOR.get(), pos, state), ModBlocks.REDSTONE_REGULATOR.get()).build(null);
    }

    private static BlockEntityType<SmartVentBlockEntity> createSmartVentType() {
        return BlockEntityType.Builder.of((pos, state) -> new SmartVentBlockEntity(SMART_VENT.get(), pos, state), ModBlocks.SMART_TITANIUM_VENT.get()).build(null);
    }

    private static BlockEntityType<OxygenFanBlockEntity> createOxygenFanType() {
        return BlockEntityType.Builder.of((pos, state) -> new OxygenFanBlockEntity(OXYGEN_FAN.get(), pos, state), ModBlocks.OXYGEN_FAN.get()).build(null);
    }
}

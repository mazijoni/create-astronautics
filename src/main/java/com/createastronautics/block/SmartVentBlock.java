package com.createastronautics.block;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

/**
 * A titanium vent that decides for itself whether to let air through. Set between a room an oxygen fan is
 * supplying and the rooms around it, it opens only when the fan(s) can fill all of them together without
 * running over capacity, and shuts again if any of them turns out too big or open to the vacuum - so the
 * supplied room keeps its air either way. The check itself lives in
 * {@link SmartVentBlockEntity}; while {@link #OPEN}, air passes in and out through every face (see
 * {@link OxygenSealer#isFaceOccluded}), and while closed through none.
 *
 * Like the {@link OxygenDetectorBlock} it's made from, it watches the block in front of its face for
 * breathable air and puts out a full-strength redstone signal on every side but the front while there's some
 * ({@link #POWERED}), a Display Link reading it says whether it's open (see {@link SmartVentDisplaySource}),
 * and it's placed and wrenched the same way.
 */
public class SmartVentBlock extends DirectionalBlock implements IBE<SmartVentBlockEntity>, IWrenchable {
    public static final MapCodec<SmartVentBlock> CODEC = simpleCodec(SmartVentBlock::new);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public SmartVentBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, POWERED);
    }

    // Same rule as the Oxygen Detector: the face points back at whoever placed it, sneaking flips it.
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction looking = context.getNearestLookingDirection();
        boolean sneaking = context.getPlayer() != null && context.getPlayer().isShiftKeyDown();
        return defaultBlockState().setValue(FACING, sneaking ? looking : looking.getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    // `direction` points from the neighbour asking towards this block, so the neighbour sitting in front of
    // the face is the one asking from FACING's opposite.
    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) && direction != state.getValue(FACING).getOpposite() ? 15 : 0;
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != state.getValue(FACING).getOpposite();
    }

    @Override
    public Class<SmartVentBlockEntity> getBlockEntityClass() {
        return SmartVentBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends SmartVentBlockEntity> getBlockEntityType() {
        return ModBlockEntities.SMART_VENT.get();
    }
}

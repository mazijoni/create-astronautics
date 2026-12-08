package com.createastronautics.block;

import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBlockItem;
import dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * See {@link DockingPackagerBlockEntity}. Reuses Create's packager block for its placement, wrenching,
 * manual box handling and the "linked" blockstate (which here lights up while docked).
 */
public class DockingPackagerBlock extends PackagerBlock {

    public DockingPackagerBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null)
            return null;
        // A docking connector also counts as an inventory, so Create's own placement could just as well face
        // away from it. Face it instead when one is already there - the vault then goes behind.
        for (Direction direction : context.getNearestLookingDirections()) {
            if (context.getLevel().getBlockEntity(context.getClickedPos().relative(direction)) instanceof DockingConnectorBlockEntity)
                return state.setValue(FACING, direction);
        }
        return state;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hitResult) {
        // Let stock tickers / stock links / other Docking Packagers be tuned to this block's network by
        // clicking it, like a stock link - the packager's own handler would swallow that click.
        if (stack.getItem() instanceof LogisticallyLinkedBlockItem)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        // Create's packager swallows the click for any held item, so placing a block against it needs
        // sneaking. Only an empty hand (take out the held box) and a package (unpack it into the vault) do
        // anything here - everything else, blocks included, gets used normally. The wrench is let through
        // by the packager's own handler.
        if (!stack.isEmpty() && !PackageItem.isPackage(stack))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        // Same as Create's stock link: whoever places the first link of a network owns it.
        if (placer instanceof Player player && level.getBlockEntity(pos) instanceof DockingPackagerBlockEntity packager) {
            packager.placedBy = player.getUUID();
            packager.notifyUpdate();
        }
    }

    @Override
    public BlockEntityType<? extends PackagerBlockEntity> getBlockEntityType() {
        return ModBlockEntities.DOCKING_PACKAGER.get();
    }
}

package com.createastronautics.block;

import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lets a Create Display Link read a {@link SmartVentBlock}: one line, "Vent Open" or "Vent Closed" -
 * labelable like Create's own single-line sources (e.g. "Hangar: Vent Open").
 */
public class SmartVentDisplaySource extends SingleLineDisplaySource {
    @Override
    protected MutableComponent provideLine(DisplayLinkContext context, DisplayTargetStats stats) {
        BlockState state = context.level().getBlockState(context.getSourcePos());
        if (!state.is(ModBlocks.SMART_TITANIUM_VENT.get())) {
            return EMPTY_LINE;
        }
        return state.getValue(SmartVentBlock.OPEN)
                ? Component.translatable("createastronautics.display_source.vent_status.open").withStyle(ChatFormatting.GREEN)
                : Component.translatable("createastronautics.display_source.vent_status.closed").withStyle(ChatFormatting.RED);
    }

    @Override
    protected boolean allowsLabeling(DisplayLinkContext context) {
        return true;
    }

    // Same as the Oxygen Detector's - Create's default 100 ticks is too slow for a status readout.
    @Override
    public int getPassiveRefreshTicks() {
        return 20;
    }
}

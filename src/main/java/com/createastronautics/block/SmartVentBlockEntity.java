package com.createastronautics.block;

import com.createastronautics.PlayerEnvironmentHandler;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.utility.CreateLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Decides whether a {@link SmartVentBlock} is open. It runs its own {@link OxygenSealer} flood starting from
 * the vent and going out through every face, whichever state it's in - so the flood measures every room
 * around it as if they were already joined, exactly what an oxygen fan would find if the vent were open.
 * Every running oxygen fan whose nozzle the
 * flood reaches adds its capacity, and the vent opens only if the result is a sealed space those fans can
 * fill; a leak, a space too big for them, or no fan at all shuts it. Since the vent counts in its own flood
 * and in a fan's once open, both see the same room size and it doesn't flip back and forth.
 *
 * The flood runs on the server only; the result is synced for the goggle readout.
 */
public class SmartVentBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private static final int OXYGEN_CHECK_TICKS = 10;

    private final OxygenSealer sealer = new OxygenSealer() {
        @Override
        protected int extensionCapacity(Level level, BlockPos pos) {
            return OxygenFanBlockEntity.capacityAtNozzle(level, pos, null);
        }

        @Override
        protected boolean isBlocked(Level level, BlockPos from, BlockPos to, Direction direction) {
            if (from.equals(worldPosition)) {
                return isFaceOccluded(level, to, direction.getOpposite(), false);
            }
            return super.isBlocked(level, from, to, direction);
        }
    };

    // The last completed check - server-side, synced for the goggle readout.
    private boolean checked;
    private boolean leak;
    private int roomSize;
    private int capacity;

    public SmartVentBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        setLazyTickRate(OXYGEN_CHECK_TICKS);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) {
            return;
        }

        if (sealer.processSeal(level, worldPosition, 0)) {
            onCheckComplete();
        }
    }

    private void onCheckComplete() {
        BlockState state = getBlockState();
        boolean open = sealer.isSealed();
        if (state.getValue(SmartVentBlock.OPEN) != open) {
            level.setBlock(worldPosition, state.setValue(SmartVentBlock.OPEN, open), Block.UPDATE_ALL);
        }

        boolean nowLeak = sealer.hasLeak();
        int nowRoomSize = sealer.getEnclosedBlockCount();
        int nowCapacity = sealer.getExtraVolume();
        if (!checked || leak != nowLeak || roomSize != nowRoomSize || capacity != nowCapacity) {
            checked = true;
            leak = nowLeak;
            roomSize = nowRoomSize;
            capacity = nowCapacity;
            sendData();
        }
    }

    // The redstone signal: whether there's air in front of the face, same as the Oxygen Detector.
    @Override
    public void lazyTick() {
        super.lazyTick();
        if (level == null || level.isClientSide) {
            return;
        }

        BlockState state = getBlockState();
        boolean powered = PlayerEnvironmentHandler.hasOxygen(level, worldPosition.relative(state.getValue(SmartVentBlock.FACING)));
        if (state.getValue(SmartVentBlock.POWERED) != powered) {
            level.setBlock(worldPosition, state.setValue(SmartVentBlock.POWERED, powered), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (clientPacket) {
            tag.putBoolean("VentChecked", checked);
            tag.putBoolean("VentLeak", leak);
            tag.putInt("VentRoomSize", roomSize);
            tag.putInt("VentCapacity", capacity);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (clientPacket) {
            checked = tag.getBoolean("VentChecked");
            leak = tag.getBoolean("VentLeak");
            roomSize = tag.getInt("VentRoomSize");
            capacity = tag.getInt("VentCapacity");
        }
    }

    // --- Engineer's goggles overlay ---

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        CreateLang.builder()
                .add(Component.translatable("gui.goggles.smart_vent.title"))
                .style(ChatFormatting.WHITE)
                .forGoggles(tooltip);

        CreateLang.builder()
                .add(Component.translatable("gui.goggles.smart_vent.status"))
                .text(": ")
                .add(goggleStatus())
                .forGoggles(tooltip);

        // With a leak there's no room to measure; otherwise the combined size is worth showing against the
        // capacity whether or not it fits.
        if (checked && !leak) {
            CreateLang.builder()
                    .add(Component.translatable("gui.goggles.smart_vent.room_size"))
                    .style(ChatFormatting.GRAY)
                    .forGoggles(tooltip);
            CreateLang.builder()
                    .add(Component.literal(String.valueOf(roomSize)).withStyle(roomSize > capacity ? ChatFormatting.RED : ChatFormatting.AQUA))
                    .add(Component.literal(" / " + capacity).withStyle(ChatFormatting.DARK_GRAY))
                    .add(Component.translatable("gui.goggles.oxygen_fan.blocks").withStyle(ChatFormatting.GRAY))
                    .forGoggles(tooltip, 1);
        }

        return true;
    }

    private Component goggleStatus() {
        if (getBlockState().getValue(SmartVentBlock.OPEN)) {
            return Component.translatable("gui.goggles.smart_vent.status.open").withStyle(ChatFormatting.GREEN);
        }
        if (!checked) {
            return Component.translatable("gui.goggles.smart_vent.status.checking").withStyle(ChatFormatting.GRAY);
        }
        if (leak) {
            return Component.translatable("gui.goggles.smart_vent.status.leak").withStyle(ChatFormatting.RED);
        }
        if (capacity == 0) {
            return Component.translatable("gui.goggles.smart_vent.status.no_source").withStyle(ChatFormatting.GOLD);
        }
        return Component.translatable("gui.goggles.smart_vent.status.too_big").withStyle(ChatFormatting.RED);
    }
}

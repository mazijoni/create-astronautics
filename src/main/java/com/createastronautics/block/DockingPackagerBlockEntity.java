package com.createastronautics.block;

import com.simibubi.create.Create;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.logistics.packagePort.PackagePortBlockEntity;
import com.simibubi.create.content.logistics.packager.IdentifiedInventory;
import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlock;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.stockTicker.PackageOrderWithCrafts;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.utility.CreateLang;
import dev.simulated_team.simulated.content.blocks.docking_connector.DockingConnectorBlockEntity;
import net.createmod.catnip.data.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * A Create packager with a stock link built in, meant to sit between a vault and a Simulated docking
 * connector - typically on a ship (a Sable sub-level), so a stock ticker elsewhere can order out of the
 * ship's vault while it's docked.
 *
 * The vault goes behind it (same as a normal packager), the docking connector in front of it. Finished
 * packages skip the connector's one-slot buffer and are handed straight to a package port (frogport or
 * postbox) touching the connector this one is docked to. From there Create's own routing takes over: a
 * frogport keeps a package addressed to itself and sends any other one off down its chain.
 *
 * It only takes part in its logistics network while that whole path exists - its connector is locked to
 * another one, and that other connector has a package port next to it. Otherwise it reports an empty
 * inventory and turns down every request, so stock tickers act as if the vault isn't there and nothing
 * gets packaged with nowhere to go. That gating is wired in through LogisticallyLinkedBehaviourMixin, since
 * Create only asks its own stock link block entity for a summary/request.
 *
 * Unlike a normal packager it ignores redstone: packaging the whole vault on a redstone pulse would just
 * fill the frogport with unaddressed packages.
 */
public class DockingPackagerBlockEntity extends PackagerBlockEntity implements IHaveGoggleInformation {

    public enum DockStatus {
        NO_CONNECTOR("no_connector", ChatFormatting.RED),
        NOT_DOCKED("not_docked", ChatFormatting.GOLD),
        NO_PORT("no_port", ChatFormatting.GOLD),
        READY("ready", ChatFormatting.GREEN);

        private final String key;
        private final ChatFormatting color;

        DockStatus(String key, ChatFormatting color) {
            this.key = key;
            this.color = color;
        }
    }

    public LogisticallyLinkedBehaviour link;
    @Nullable
    public UUID placedBy;
    // Create's own stock link records itself in the saved network list (which backs the stock keeper's
    // "links unloaded" count and network ownership) only for its own block entity class, so this does the
    // same bookkeeping itself, once, the same way.
    private boolean addedToNetwork;
    private DockStatus status = DockStatus.NO_CONNECTOR;

    public DockingPackagerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        behaviours.add(link = new LogisticallyLinkedBehaviour(this, true));
    }

    @Override
    public void initialize() {
        super.initialize();
        if (!level.isClientSide && !addedToNetwork) {
            addedToNetwork = true;
            Create.LOGISTICS.linkAdded(link.freqId, GlobalPos.of(level.dimension(), worldPosition), placedBy);
            setChanged();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide)
            return;
        // Same moment a funnel could pull it: the box has fully slid out of the hatch.
        if (heldBox.isEmpty() || animationTicks != 0)
            return;
        PackagePortBlockEntity port = findReceivingPort();
        if (port == null)
            return;
        // Straight into the port's own storage rather than through its automation side, which turns away
        // packages addressed to the port itself - those should land there, same as one arriving by chain.
        ItemStack box = heldBox.copy();
        if (!ItemHandlerHelper.insertItemStacked(port.inventory, box, true).isEmpty())
            return;
        ItemHandlerHelper.insertItemStacked(port.inventory, box, false);
        heldBox = ItemStack.EMPTY;
        notifyUpdate();
    }

    @Override
    public void lazyTick() {
        // Never package on redstone (see class javadoc) - the packager's own lazyTick would otherwise keep
        // packaging everything while it's powered.
        redstonePowered = false;
        super.lazyTick();
    }

    @Override
    public void activate() {
        // Redstone pulses do nothing here, see lazyTick.
    }

    /**
     * The packager calls this on load and every lazy tick to light up its "linked" texture when a stock link
     * is attached. Here "linked" means "docked and ready", so the same texture shows whether the vault is
     * currently reachable.
     */
    @Override
    public void recheckIfLinksPresent() {
        if (level == null || level.isClientSide)
            return;
        DockStatus newStatus = computeStatus();
        BlockState state = getBlockState();
        boolean ready = newStatus == DockStatus.READY;
        if (state.hasProperty(PackagerBlock.LINKED) && state.getValue(PackagerBlock.LINKED) != ready)
            level.setBlockAndUpdate(worldPosition, state.setValue(PackagerBlock.LINKED, ready));
        if (newStatus != status) {
            status = newStatus;
            sendData();
        }
    }

    // --- Logistics network hooks, called from LogisticallyLinkedBehaviourMixin ---

    public InventorySummary getDockedSummary(@Nullable IdentifiedInventory ignoredHandler) {
        if (findReceivingPort() == null || isTargetingSameInventory(ignoredHandler))
            return InventorySummary.EMPTY;
        return getAvailableItems();
    }

    @Nullable
    public Pair<PackagerBlockEntity, PackagingRequest> processDockedRequest(ItemStack stack, int amount, String address,
                                                                            int linkIndex, MutableBoolean finalLink, int orderId,
                                                                            @Nullable PackageOrderWithCrafts context,
                                                                            @Nullable IdentifiedInventory ignoredHandler) {
        // Same as Create's PackagerLinkBlockEntity#processRequest, plus the dock check.
        if (findReceivingPort() == null || isTargetingSameInventory(ignoredHandler))
            return null;
        int available = getAvailableItems().getCountOf(stack);
        if (available == 0)
            return null;
        return Pair.of(this, PackagingRequest.create(stack, Math.min(amount, available), address, linkIndex, finalLink, 0, orderId, context));
    }

    // --- Dock lookup ---

    /** The docking connector this faces, which may or may not be docked. */
    @Nullable
    private DockingConnectorBlockEntity getOwnConnector() {
        Direction facing = getBlockState().getOptionalValue(PackagerBlock.FACING).orElse(null);
        if (facing == null)
            return null;
        BlockPos pos = worldPosition.relative(facing);
        if (!level.isLoaded(pos))
            return null;
        return level.getBlockEntity(pos) instanceof DockingConnectorBlockEntity connector ? connector : null;
    }

    /** The connector at the other end of the dock, only while the two are locked together. */
    @Nullable
    private DockingConnectorBlockEntity getDockedPartner(DockingConnectorBlockEntity own) {
        if (!own.isLocked() || own.otherConnectorPosition == null || !level.isLoaded(own.otherConnectorPosition))
            return null;
        return own.getOtherConnector();
    }

    /** A frogport/postbox touching the far connector - any side but the one facing back at us. */
    @Nullable
    private PackagePortBlockEntity findPortAround(DockingConnectorBlockEntity partner, BlockPos ownConnectorPos) {
        for (Direction side : Direction.values()) {
            BlockPos pos = partner.getBlockPos().relative(side);
            if (pos.equals(ownConnectorPos) || !level.isLoaded(pos))
                continue;
            if (level.getBlockEntity(pos) instanceof PackagePortBlockEntity port && !port.isRemoved())
                return port;
        }
        return null;
    }

    /** Where packages go right now, or null when the vault should be ignored by the network. */
    @Nullable
    public PackagePortBlockEntity findReceivingPort() {
        if (level == null)
            return null;
        DockingConnectorBlockEntity own = getOwnConnector();
        if (own == null)
            return null;
        DockingConnectorBlockEntity partner = getDockedPartner(own);
        if (partner == null)
            return null;
        return findPortAround(partner, own.getBlockPos());
    }

    private DockStatus computeStatus() {
        DockingConnectorBlockEntity own = getOwnConnector();
        if (own == null)
            return DockStatus.NO_CONNECTOR;
        DockingConnectorBlockEntity partner = getDockedPartner(own);
        if (partner == null)
            return DockStatus.NOT_DOCKED;
        return findPortAround(partner, own.getBlockPos()) == null ? DockStatus.NO_PORT : DockStatus.READY;
    }

    // --- Lifecycle / sync ---

    @Override
    public void destroy() {
        super.destroy();
        if (addedToNetwork && level != null && !level.isClientSide)
            Create.LOGISTICS.linkRemoved(link.freqId, GlobalPos.of(level.dimension(), worldPosition));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (placedBy != null)
            tag.putUUID("PlacedBy", placedBy);
        tag.putBoolean("AddedToNetwork", addedToNetwork);
        if (clientPacket)
            tag.putInt("DockStatus", status.ordinal());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        placedBy = tag.hasUUID("PlacedBy") ? tag.getUUID("PlacedBy") : null;
        addedToNetwork = tag.getBoolean("AddedToNetwork");
        if (clientPacket) {
            int ordinal = tag.getInt("DockStatus");
            DockStatus[] values = DockStatus.values();
            status = ordinal >= 0 && ordinal < values.length ? values[ordinal] : DockStatus.NO_CONNECTOR;
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        CreateLang.builder()
                .add(Component.translatable("gui.goggles.docking_packager.title"))
                .forGoggles(tooltip);
        CreateLang.builder()
                .add(Component.translatable("gui.goggles.docking_packager.status." + status.key).withStyle(status.color))
                .forGoggles(tooltip, 1);
        return true;
    }
}
